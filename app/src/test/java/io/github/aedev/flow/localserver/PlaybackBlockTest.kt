package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.bilibili.BilibiliBlockedException
import io.github.aedev.flow.bilibili.BilibiliContentNotAvailableException
import io.github.aedev.flow.content.StreamInfo
import io.github.aedev.flow.localserver.phone.BlockDto
import io.github.aedev.flow.localserver.phone.bilibiliBlockOf
import io.github.aedev.flow.localserver.phone.blockDtoOf
import io.github.aedev.flow.localserver.source.ContentSource
import io.github.aedev.flow.localserver.source.ServiceSource
import io.github.aedev.flow.localserver.web.ARTWORK_PATHS
import io.github.aedev.flow.player.stream.PlaybackBlock
import io.github.aedev.flow.player.stream.RefusalKind
import io.github.aedev.flow.player.stream.YouTubeRefusal
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

private const val WATCH = "/api/v1/video?serviceId=0&id=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3DjNQXAC9IVRw"

private class WalledSource : ContentSource by NoNetwork {
    var retries = 0
    var resets = 0

    override fun of(serviceId: Int): ServiceSource =
        object : ServiceSource by FakeService(serviceId, mutableListOf()) {
            override suspend fun watchInfo(mediaUrl: String): StreamInfo = error("YouTube video unavailable")

            override fun playbackBlock(
                mediaUrl: String,
                failure: Throwable?,
            ) = BlockDto("network_wall", reset = true, retry = true, net = "wifi")

            override fun forgetFailedPlayback(mediaUrl: String) {
                retries++
            }
        }

    override suspend fun resetPlaybackSession() {
        resets++
    }
}

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
class PlaybackBlockTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private fun dto(
        block: PlaybackBlock? = null,
        refusal: YouTubeRefusal? = null,
        gone: Boolean = false,
    ) = blockDtoOf(block, refusal, gone) { "mobile" }

    @Test
    fun `only the two walls offer a session reset`() {
        val offering = PlaybackBlock.entries.filter { dto(it)?.reset == true }
        assertThat(offering).containsExactly(PlaybackBlock.BOT_WALL, PlaybackBlock.NETWORK_WALL)
        assertThat(dto(PlaybackBlock.NETWORK_WALL)?.net).isEqualTo("mobile")
        assertThat(dto(PlaybackBlock.BOT_WALL)?.net).isNull()
    }

    @Test
    fun `a named refusal outranks the viewer block`() {
        val answer = dto(PlaybackBlock.BOT_WALL, YouTubeRefusal(RefusalKind.COPYRIGHT_REMOVED, "Studio"))
        assertThat(answer?.kind).isEqualTo("copyright_removed")
        assertThat(answer?.claimant).isEqualTo("Studio")
        assertThat(answer?.reset).isFalse()
        assertThat(dto(PlaybackBlock.REGION, YouTubeRefusal(RefusalKind.UNAVAILABLE))?.kind).isEqualTo("region")
    }

    @Test
    fun `an unexplained failure stays unexplained`() {
        assertThat(dto()).isNull()
        assertThat(dto(gone = true)?.kind).isEqualTo("unavailable")
    }

    @Test
    fun `a Bilibili refusal reads as a network wall without a session reset`() {
        val answer = bilibiliBlockOf(BilibiliBlockedException("412")) { "vpn" }
        assertThat(answer).isEqualTo(BlockDto("network_wall", retry = true, net = "vpn"))
        assertThat(bilibiliBlockOf(BilibiliContentNotAvailableException("gone")) { "vpn" }).isNull()
    }

    @Test
    fun `a walled watch page answers with its block, and retry drops the cached failure`() {
        val source = WalledSource()
        serverScenario(source) {
            val response = client.get(WATCH)
            assertThat(response.status.value).isEqualTo(503)
            val block = JSONObject(response.bodyAsText()).getJSONObject("block")
            assertThat(block.getString("kind")).isEqualTo("network_wall")
            assertThat(block.getString("net")).isEqualTo("wifi")
            assertThat(block.getBoolean("reset")).isTrue()
            assertThat(source.retries).isEqualTo(0)
            client.get("$WATCH&retry=true")
            assertThat(source.retries).isEqualTo(1)
        }
    }

    @Test
    fun `session reset answers the server's own page only`() {
        val source = WalledSource()
        serverScenario(source) {
            val refused = client.get("/api/v1/session/reset") { header("Sec-Fetch-Site", "cross-site") }
            assertThat(refused.status.value).isEqualTo(403)
            assertThat(source.resets).isEqualTo(0)
            assertThat(client.get("/api/v1/session/reset").status.value).isEqualTo(200)
            assertThat(source.resets).isEqualTo(1)
        }
    }

    @Test
    fun `the illustrations are served as svg`() {
        serverScenario {
            for (path in ARTWORK_PATHS) {
                val response = client.get(path)
                assertThat(response.status.value).isEqualTo(200)
                assertThat(response.headers["Content-Type"]).startsWith("image/svg+xml")
            }
        }
    }
}
