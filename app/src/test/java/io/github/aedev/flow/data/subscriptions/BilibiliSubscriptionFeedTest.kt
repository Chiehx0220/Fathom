package io.github.aedev.flow.data.subscriptions

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliChannelVideo
import io.github.aedev.flow.bilibili.BilibiliChannelVideosPage
import io.github.aedev.flow.data.local.ChannelSubscription
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.testing.DefaultLocaleRule
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class BilibiliSubscriptionFeedTest {
    @get:Rule
    val locale = DefaultLocaleRule()

    private val api: BilibiliApi = mockk()
    private val subscriptions: SubscriptionRepository = mockk { every { getSubscription(any()) } returns flowOf(null) }
    private val feed = BilibiliSubscriptionFeed(api, subscriptions)
    private val now = 1_700_000_000L

    private fun page(vararg bvidsWithAge: Pair<String, Long>) =
        BilibiliChannelVideosPage(
            videos =
                bvidsWithAge.map { (bvid, ageSec) ->
                    BilibiliChannelVideo(bvid, 1L, "title $bvid", "", 60, 10L, now - ageSec, "")
                },
            hasMore = false,
            lastAid = 0L,
        )

    private suspend fun readAll(
        ids: List<String>,
        minimumDateMillis: Long = 0L,
    ): List<BilibiliFeedChunk> {
        val chunks = mutableListOf<BilibiliFeedChunk>()
        feed.readInChunks(ids, minimumDateMillis) { chunks += it }
        return chunks
    }

    @Test
    fun `an id that is not a number reads nothing and asks nobody`() =
        runTest {
            assertThat(feed.latestVideos("UCabc")).isEmpty()
        }

    @Test
    fun `only numeric channel ids are its own`() {
        assertThat(listOf("UCabc", "12345", "@handle").filter(feed::owns)).containsExactly("12345")
    }

    @Test
    fun `uploaders are read three at a time and each group is handed over as soon as it is read`() =
        runTest {
            coEvery { api.channelVideos(any(), any()) } returns page("BV1" to 10L)

            val chunks = readAll(listOf("1", "2", "3", "4"))

            assertThat(chunks.map { it.videos.size }).containsExactly(3, 1).inOrder()
        }

    @Test
    fun `one uploader failing is reported with its reason and the others are still read`() =
        runTest {
            coEvery { api.channelVideos(1L, any()) } returns page("BV1" to 10L)
            coEvery { api.channelVideos(2L, any()) } throws IOException("risk control")

            val chunk = readAll(listOf("1", "2")).single()

            assertThat(chunk.videos.map { it.id }).containsExactly("BV1?p=1")
            assertThat(chunk.failureReasons.keys).containsExactly("2")
            assertThat(chunk.failureReasons.getValue("2")).isEqualTo("IOException: risk control")
        }

    @Test
    fun `uploads read before the timeout are kept`() =
        runBlocking {
            coEvery { api.channelVideos(any(), any()) } returns page("BV1" to 20L, "BV2" to 30L)
            coEvery { api.channelVideos(3L, any()) } returns page("BV3" to 10L)
            coEvery { api.channelVideos(4L, any()) } coAnswers { awaitCancellation() }

            val videos = feed.latestWithin(timeoutMs = 1_500L, channelIds = listOf("1", "2", "3", "4"), perChannel = 1)

            assertThat(videos.map { it.id }).containsExactly("BV3?p=1", "BV1?p=1", "BV1?p=1").inOrder()
        }

    @Test
    fun `uploads older than the cutoff are dropped`() =
        runTest {
            coEvery { api.channelVideos(1L, any()) } returns page("BVnew" to 10L, "BVold" to 100_000L)

            val chunk = readAll(listOf("1"), minimumDateMillis = (now - 1_000L) * 1000).single()

            assertThat(chunk.videos.map { it.id }).containsExactly("BVnew?p=1")
        }

    @Test
    fun `the subscribed name and avatar stand in for what the video list leaves out`() =
        runTest {
            coEvery { api.channelVideos(1L, any()) } returns page("BV1" to 10L)

            every { subscriptions.getSubscription("1") } returns flowOf(ChannelSubscription("1", "Uploader", "https://avatar"))

            val video = feed.latestVideos("1").single()

            assertThat(video.channelName).isEqualTo("Uploader")
            assertThat(video.channelThumbnailUrl).isEqualTo("https://avatar")
        }
}
