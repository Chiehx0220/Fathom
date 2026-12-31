package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SponsorBlockAction
import io.github.aedev.flow.localserver.phone.phoneDeArrow
import io.github.aedev.flow.localserver.phone.phoneSponsorAction
import io.github.aedev.flow.localserver.phone.webStartSpeed
import io.github.aedev.flow.ui.components.shared.card.DeArrowThumbnailMode
import io.github.aedev.flow.ui.screens.player.PlaybackPreparer
import io.github.aedev.flow.ui.screens.player.PlaybackSpeedContext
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
        }

    private suspend fun startSpeed(category: String? = null) =
        PlaybackPreparer(mockk(), mockk(), preferences, cachedCategory = { category }).webStartSpeed(PlaybackSpeedContext("v", "c"))

    @Test
    fun `a video starts at 1x unless the phone remembers the speed`() =
        runTest {
            assertThat(startSpeed()).isEqualTo(1f)

            every { preferences.rememberPlaybackSpeed } returns flowOf(true)
            assertThat(startSpeed()).isNull()
        }

    @Test
    fun `a channel speed and music at normal speed win over the remembered one`() =
        runTest {
            every { preferences.rememberPlaybackSpeed } returns flowOf(true)
            every { preferences.musicAtNormalSpeed } returns flowOf(true)
            assertThat(startSpeed("Music")).isEqualTo(1f)

            every { preferences.speedPerChannel } returns flowOf(true)
            io.mockk.coEvery { preferences.channelPlaybackSpeed("c") } returns 1.25f
            assertThat(startSpeed("Music")).isEqualTo(1.25f)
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
}
