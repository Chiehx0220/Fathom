package io.github.aedev.flow.ui.screens.player

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.BilibiliPlayback
import io.github.aedev.flow.bilibili.BilibiliUploader
import io.github.aedev.flow.bilibili.BilibiliVideoInfo
import io.github.aedev.flow.data.local.VideoQuality
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.player.stream.StreamPreferences
import io.github.aedev.flow.player.stream.VodFromBilibili
import io.github.aedev.flow.ui.screens.player.state.VideoPlayerUiState
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** Bilibili load: click signal, resume position and speed context as on a YouTube load. */
@OptIn(ExperimentalCoroutinesApi::class)
class BilibiliPlaybackApplierTest {
    private val testDispatcher = StandardTestDispatcher()
    private val playbackPreparer: PlaybackPreparer = mockk(relaxed = true)
    private val clicks = mutableListOf<Video>()
    private val speed = slot<PlaybackSpeedContext>()

    @Before
    fun setUp() {
        kotlinx.coroutines.Dispatchers.setMain(testDispatcher)
        coEvery { playbackPreparer.applyAutoplayCandidates(any(), any()) } returns true
        coEvery {
            playbackPreparer.prepareVodStreams(
                videoId = VIDEO_ID,
                videoStream = any(),
                audioStream = any(),
                videoStreams = any(),
                audioStreams = any(),
                subtitles = any(),
                durationSeconds = any(),
                savedPositionMs = RESUME_MS,
                resumeOverrideRequested = false,
                isAdaptiveMode = any(),
                sabrInfo = any(),
                itVideoFormats = any(),
                itAudioFormats = any(),
                preferredVideoCodec = any(),
                preferredLiveQualityHeight = any(),
                isCurrent = any(),
                speedContext = capture(speed),
            )
        } returns Unit
    }

    @After
    fun tearDown() {
        kotlinx.coroutines.Dispatchers.resetMain()
    }

    private fun CoroutineScope.applier() =
        BilibiliPlaybackApplier(
            context = mockk(relaxed = true),
            uiState = MutableStateFlow(VideoPlayerUiState()),
            isLoadCurrent = { true },
            playbackPreparer = playbackPreparer,
            streamPreparer = PlaybackStreamPreparer(),
            secondaryMetadata = mockk(relaxed = true),
            resumeFrom = { RESUME_MS },
            playerManager = mockk(relaxed = true),
            scope = this,
            networkDispatcher = testDispatcher,
            recordWatchClick = { clicks += it },
            liveChat = mockk(relaxed = true),
        )

    @Test
    fun `a video the viewer picked teaches a click`() =
        runTest(testDispatcher) {
            applier().apply(vod(), LoadContext(VIDEO_ID, TOKEN))
            advanceUntilIdle()

            assertThat(clicks.map { it.id }).containsExactly(VIDEO_ID)
        }

    @Test
    fun `a video the player started by itself teaches none`() =
        runTest(testDispatcher) {
            applier().apply(vod(), LoadContext(VIDEO_ID, TOKEN, viewerChose = false))
            advanceUntilIdle()

            assertThat(clicks).isEmpty()
        }

    @Test
    fun `position and remembered speed are this video's and channel's`() =
        runTest(testDispatcher) {
            applier().apply(vod(), LoadContext(VIDEO_ID, TOKEN))
            advanceUntilIdle()

            assertThat(speed.captured.videoId).isEqualTo(VIDEO_ID)
            assertThat(speed.captured.channelId).contains(UPLOADER_ID.toString())
        }

    private fun vod() =
        VodFromBilibili(
            playback =
                BilibiliPlayback(
                    info =
                        BilibiliVideoInfo(
                            bvid = "BV1xx411c7mD",
                            aid = 1,
                            cid = 2,
                            title = "Title",
                            description = "",
                            thumbnailUrl = "",
                            durationSec = 300,
                            uploader = BilibiliUploader(UPLOADER_ID, "Uploader", ""),
                            viewCount = 1,
                            likeCount = 1,
                            uploadTimeSec = 1,
                            pages = emptyList(),
                            isPaid = false,
                        ),
                    videoFormats = emptyList(),
                    audioFormats = emptyList(),
                    requestHeaders = emptyMap(),
                ),
            relatedVideos = emptyList(),
            preferences = StreamPreferences(VideoQuality.Q_1080P, "original", "auto", "none"),
            resumePositionOverrideMs = null,
        )

    private companion object {
        const val VIDEO_ID = "bili_vid"
        const val TOKEN = 7L
        const val RESUME_MS = 42_000L
        const val UPLOADER_ID = 123L
    }
}
