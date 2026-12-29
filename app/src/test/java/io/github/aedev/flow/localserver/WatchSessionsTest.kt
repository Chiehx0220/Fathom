package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.WatchReport
import io.github.aedev.flow.localserver.phone.WatchResult
import io.github.aedev.flow.localserver.phone.WatchSessions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

private const val DURATION = 600_000L

@OptIn(ExperimentalCoroutinesApi::class)
class WatchSessionsTest {
    private val results = mutableListOf<WatchResult>()

    private fun TestScope.sessions() = WatchSessions(backgroundScope, { currentTime })

    private fun WatchSessions.at(positionMs: Long) = report(WatchReport("v", positionMs, DURATION)) { results += it }

    private fun TestScope.play(
        sessions: WatchSessions,
        reports: Int,
        from: Long = 0L,
    ) {
        sessions.at(from)
        repeat(reports) {
            advanceTimeBy(15_000)
            sessions.at(from + (it + 1) * 15_000L)
        }
    }

    @Test
    fun `many reports make one grading`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 20)
            assertThat(results).isEmpty()
            sessions.end("v")
            runCurrent()
            val result = results.single()
            assertThat(result.maxPositionMs).isEqualTo(300_000)
            assertThat(result.watchedMs).isEqualTo(300_000)
            assertThat(result.teach).isTrue()
        }

    @Test
    fun `silence ends the view, and returning to it teaches nothing again`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 10)
            advanceUntilIdle()
            advanceTimeBy(11 * 60_000L)
            runCurrent()
            play(sessions, reports = 1, from = 150_000)
            sessions.end("v")
            runCurrent()
            assertThat(results.map { it.teach }).containsExactly(true, false).inOrder()
            assertThat(results.last().alreadyCounted).isTrue()
        }

    @Test
    fun `a skip cut short by the page going away teaches nothing, a chosen one does`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 3)
            sessions.end("v", interrupted = true)
            runCurrent()
            play(sessions, reports = 3)
            sessions.end("v")
            runCurrent()
            assertThat(results.map { it.teach }).containsExactly(false, true).inOrder()
        }

    @Test
    fun `an autoplayed view keeps that flag to its grading`() =
        runTest {
            val sessions = sessions()
            sessions.report(WatchReport("v", 0L, DURATION, viewerChose = false)) { results += it }
            sessions.at(15_000)
            sessions.end("v")
            runCurrent()
            assertThat(results.single().viewerChose).isFalse()
        }

    @Test
    fun `marked watched while playing still grades, without a skip`() =
        runTest {
            val sessions = sessions()
            play(sessions, reports = 2)
            sessions.hold("v")
            sessions.end("v")
            runCurrent()
            assertThat(results.map { it.teach }).containsExactly(false)
            assertThat(sessions.isHeld("v")).isTrue()
        }

    @Test
    fun `a live view counts once after a minute`() =
        runTest {
            val sessions = sessions()

            fun live(positionMs: Long) = sessions.report(WatchReport("l", positionMs, 0L)) { results += it }
            live(0)
            repeat(5) {
                advanceTimeBy(15_000)
                live((it + 1) * 15_000L)
            }
            sessions.end("l")
            live(75_000)
            sessions.end("l")
            runCurrent()
            assertThat(results.map { it.watchedMs }).containsExactly(75_000L, 0L).inOrder()
            assertThat(results.map { it.alreadyCounted }).containsExactly(false, true).inOrder()
            assertThat(results.none { it.teach }).isTrue()
        }
}
