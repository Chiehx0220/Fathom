package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.data.local.dao.SubscriptionGroupDao
import io.github.aedev.flow.data.model.PlaylistInfo
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.playlist.PlaylistListOrder
import io.github.aedev.flow.localserver.phone.inPhoneFeedOrder
import io.github.aedev.flow.localserver.phone.inPhoneListOrder
import io.github.aedev.flow.localserver.phone.phoneChannelGroups
import io.github.aedev.flow.localserver.phone.phoneDeArrow
import io.github.aedev.flow.localserver.phone.phoneSponsorAction
import io.github.aedev.flow.localserver.phone.phoneStartSpeed
import io.github.aedev.flow.localserver.source.streams
import io.github.aedev.flow.ui.components.shared.card.DeArrowThumbnailMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PhoneRulesTest {
    private val preferences =
        mockk<PlayerPreferences> {
            every { sponsorBlockEnabled } returns flowOf(true)
            every { sbStartOff } returns flowOf(false)
            every { sbActionForCategory("sponsor") } returns flowOf(SponsorBlockAction.SKIP)
            every { speedPerChannel } returns flowOf(false)
            every { musicAtNormalSpeed } returns flowOf(false)
            every { rememberPlaybackSpeed } returns flowOf(false)
            every { playbackSpeed } returns flowOf(1.5f)
            every { deArrowTitlesOnly } returns flowOf(false)
            every { deArrowThumbnailsOnly } returns flowOf(false)
            every { deArrowRandomFrame } returns flowOf(true)
            every { playlistListOrder } returns flowOf(PlaylistListOrder.OLDEST)
            every { subscriptionGroupsEnabled } returns flowOf(false)
        }

    private fun video(
        id: String,
        at: Long,
        live: Boolean = false,
    ) = Video(id, id, "c", "c", "", duration = 0, viewCount = 0, uploadDate = "", timestamp = at, isLive = live)

    @Test
    fun `streams on air stay above newer uploads`() {
        val videos = listOf(video("old", 1_000), video("live", 2_000, live = true), video("new", 3_000))

        assertThat(inPhoneFeedOrder(videos, now = 10_000).map { it.id }).containsExactly("live", "new", "old").inOrder()
    }

    @Test
    fun `a video starts at 1x unless the phone remembers the speed`() =
        runTest {
            assertThat(phoneStartSpeed(preferences, "c", null)).isEqualTo(1f)

            every { preferences.rememberPlaybackSpeed } returns flowOf(true)
            assertThat(phoneStartSpeed(preferences, "c", null)).isNull()
        }

    @Test
    fun `a channel speed and music at normal speed win over the remembered one`() =
        runTest {
            every { preferences.rememberPlaybackSpeed } returns flowOf(true)
            every { preferences.musicAtNormalSpeed } returns flowOf(true)
            assertThat(phoneStartSpeed(preferences, "c", "Music")).isEqualTo(1f)

            every { preferences.speedPerChannel } returns flowOf(true)
            io.mockk.coEvery { preferences.channelPlaybackSpeed("c") } returns 1.25f
            assertThat(phoneStartSpeed(preferences, "c", "Music")).isEqualTo(1.25f)
        }

    @Test
    fun `starting with SponsorBlock off draws segments only`() =
        runTest {
            assertThat(phoneSponsorAction(preferences, "sponsor")).isEqualTo(SponsorBlockAction.SKIP)

            every { preferences.sbStartOff } returns flowOf(true)
            assertThat(phoneSponsorAction(preferences, "sponsor")).isEqualTo(SponsorBlockAction.IGNORE)
        }

    @Test
    fun `titles only keeps the uploader's thumbnail`() =
        runTest {
            assertThat(phoneDeArrow(preferences)).isEqualTo(DeArrowThumbnailMode.Default to true)

            every { preferences.deArrowTitlesOnly } returns flowOf(true)
            assertThat(phoneDeArrow(preferences)).isEqualTo(DeArrowThumbnailMode.UploaderOnly to false)
        }

    @Test
    fun `playlists follow the Library order`() =
        runTest {
            val playlists =
                listOf(PlaylistInfo("b", "b", "", 0, "", false, createdAt = 2), PlaylistInfo("a", "a", "", 0, "", false, createdAt = 1))

            assertThat(inPhoneListOrder(preferences, playlists).map { it.id }).containsExactly("a", "b").inOrder()
        }

    @Test
    fun `channel groups switched off leave none`() =
        runTest {
            assertThat(phoneChannelGroups(preferences, mockk<SubscriptionGroupDao>())).isEmpty()
        }
}
