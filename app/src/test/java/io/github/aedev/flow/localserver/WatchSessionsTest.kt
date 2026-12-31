package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.ViewHistory
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.data.stats.VideoStatsRecorder
import io.github.aedev.flow.data.stats.ViewEvent
import io.github.aedev.flow.localserver.phone.WatchReport
import io.github.aedev.flow.localserver.phone.WatchSessions
import io.github.aedev.flow.localserver.phone.WatchSource
import io.github.aedev.flow.ui.screens.player.WatchSessionTracker
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val DURATION = 600_000L

/** Page reports over the native tracker. */
@OptIn(ExperimentalCoroutinesApi::class)
class WatchSessionsTest {
    private class Lesson(
        val title: String,
        val type: InteractionType,
        val viewerChose: Boolean,
    )

    private val lessons = mutableListOf<Lesson>()
    private val views = mutableListOf<ViewEvent>()
    private val history = mockk<ViewHistory>(relaxed = true)
    private val stats = mockk<VideoStatsRecorder>(relaxed = true) { every { onView(capture(views), any()) } returns Unit }

    @Before
    fun setUp() {
        mockkObject(FlowNeuroEngine.Companion)
        every { FlowNeuroEngine.onVideoInteractionAsync(any(), any(), any(), any(), any()) } answers {
            lessons += Lesson(secondArg<Video>().title, thirdArg(), arg(4))
        }
    }

    @After
    fun tearDown() = unmockkAll()

    private fun video(title: String) = Video("v", title, "c", "c", "", duration = (DURATION / 1000).toInt(), viewCount = 0, uploadDate = "")

    private fun TestScope.sessions() = WatchSessions(backgroundScope)

    private fun TestScope.source() =
        WatchSource(
            tracker = { rich ->
                WatchSessionTracker(
                    context = mockk(relaxed = true),
                    viewHistory = history,
                    repository = mockk(relaxed = true),
                    homeFeedCacheRepository = mockk(relaxed = true),
                    videoStats = stats,
                    scope = backgroundScope,
                    networkDispatcher = StandardTestDispatcher(testScheduler),
                    shortsEnabled = { true },
                    relatedVideosFor = { emptyList() },
                    richVideoFor = rich,
                    elapsedRealtime = { currentTime },
                )
            },
            describe = { video("full") },
        )

    private fun TestScope.at(
        sessions: WatchSessions,
        positionMs: Long,
        durationMs: Long = DURATION,
        viewerChose: Boolean = true,
    ) {
        val report = WatchReport("v", positionMs, durationMs, viewerChose = viewerChose)
        sessions.open(report, source())
        sessions.progress(report, video("row"))
        runCurrent()
    }

    private fun TestScope.play(
        sessions: WatchSessions,
        reports: Int,
        from: Long = 0L,
        durationMs: Long = DURATION,
        viewerChose: Boolean = true,
    ) {
        at(sessions, from, durationMs, viewerChose)
        repeat(reports) {
            advanceTimeBy(15_000)
            at(sessions, from + (it + 1) * 15_000L, durationMs, viewerChose)
        }
    }

    @Test
    fun `many reports make one grading, with the full details`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 20)
            assertThat(lessons).isEmpty()
            sessions.end("v")
            assertThat(lessons.single().type).isEqualTo(InteractionType.WATCHED)
            assertThat(lessons.single().title).isEqualTo("full")
            assertThat(views.single().watchedMs).isEqualTo(300_000)
            coVerify { history.savePlaybackPosition("v", 300_000, DURATION, "row", any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a page back after leaving continues the same view`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 10)
            sessions.leave("v")
            play(sessions, reports = 1, from = 150_000)
            sessions.end("v")
            assertThat(lessons).hasSize(1)
            assertThat(views.count { it.counted }).isEqualTo(1)
            assertThat(views.sumOf { it.watchedMs }).isEqualTo(165_000)
        }

    @Test
    fun `silence ends the view`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 10)
            advanceTimeBy(11 * 60_000L)
            runCurrent()
            assertThat(lessons.single().type).isEqualTo(InteractionType.WATCHED)
        }

    @Test
    fun `a skip cut short by the page going away teaches nothing, a chosen one does`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 3)
            sessions.endAll()
            assertThat(lessons).isEmpty()
            play(sessions, reports = 3)
            sessions.end("v")
            assertThat(lessons.single().type).isEqualTo(InteractionType.SKIPPED)
        }

    @Test
    fun `an autoplayed view keeps that flag to its grading`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 1, viewerChose = false)
            sessions.end("v")
            assertThat(lessons.single().viewerChose).isFalse()
        }

    @Test
    fun `marked watched while playing teaches no skip and is held`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 2)
            sessions.hold("v")
            at(sessions, 45_000)
            sessions.end("v")
            assertThat(lessons).isEmpty()
            assertThat(sessions.isHeld("v")).isTrue()
            coVerify(exactly = 0) { history.savePlaybackPosition("v", 45_000, any(), any(), any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a live view counts after a minute and teaches nothing`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 5, durationMs = 0L)
            sessions.end("v")
            assertThat(views.single().watchedMs).isEqualTo(75_000)
            assertThat(views.single().counted).isTrue()
            assertThat(lessons).isEmpty()
        }
}
