package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.PHONE_VIEW
import io.github.aedev.flow.localserver.phone.PageStage
import io.github.aedev.flow.localserver.phone.Saved
import io.github.aedev.flow.localserver.phone.WatchEvent
import io.github.aedev.flow.localserver.phone.WatchPositions
import io.github.aedev.flow.localserver.phone.WatchRelay
import io.github.aedev.flow.localserver.phone.WatchReport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val DURATION = 600_000L
private const val URL = "https://www.youtube.com/watch?v=jNQXAC9IVRw"

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WatchRelayTest {
    private var clock = 1_000L

    private class Stored(
        private val clock: () -> Long,
    ) : WatchPositions {
        var row: Saved? = null
        var frozen = false

        override suspend fun saved(videoUrl: String) = row

        override suspend fun updateWatchPosition(
            videoUrl: String,
            positionMs: Long,
            durationMs: Long,
        ) {
            if (!frozen) row = Saved(positionMs, durationMs, clock())
        }
    }

    private val history = Stored { clock }
    private val relay = WatchRelay { clock }
    private val stage by lazy { PageStage(relay) }

    private suspend fun report(
        view: String,
        positionMs: Long,
        closing: Boolean = false,
    ): Boolean {
        clock += 1_000
        val event = if (closing) WatchEvent.END else WatchEvent.PROGRESS
        return relay.report(history, WatchReport(URL, positionMs, DURATION, view, event), save = true)
    }

    private suspend fun look(
        view: String,
        since: Long?,
    ) = relay.pickUp(history, view, URL, since)

    @Test
    fun `a participant is news only when its position moves`() =
        runTest {
            assertThat(report("a", 50_000)).isTrue()
            assertThat(report("b", 90_000)).isTrue()
            assertThat(report("a", 50_000, closing = true)).isFalse()
            assertThat(report("c", 50_000, closing = true)).isFalse()
            assertThat(history.row?.positionMs).isEqualTo(90_000)
            assertThat(report("a", 60_000, closing = true)).isTrue()
            assertThat(history.row?.positionMs).isEqualTo(60_000)
        }

    @Test
    fun `whoever moved last holds the baton, the phone included`() =
        runTest {
            val opened = look("a", null)
            report("a", 50_000)
            assertThat(look("a", opened.atMs).elsewhere).isFalse()
            clock += 1_000
            relay.move(PHONE_VIEW, URL, 120_000, DURATION)
            val pickup = look("a", opened.atMs)
            assertThat(pickup.elsewhere).isTrue()
            assertThat(pickup.positionMs).isEqualTo(120_000)
            assertThat(look("a", pickup.atMs).elsewhere).isFalse()
            assertThat(look(PHONE_VIEW, pickup.atMs).elsewhere).isFalse()
            report("a", 130_000)
            assertThat(look(PHONE_VIEW, pickup.atMs).elsewhere).isTrue()
        }

    @Test
    fun `it works with history saving off`() =
        runTest {
            history.frozen = true
            report("a", 50_000)
            val seen = look("a", null)
            clock += 1_000
            relay.move(PHONE_VIEW, URL, 200_000, DURATION)
            assertThat(look("a", seen.atMs).positionMs).isEqualTo(200_000)
            assertThat(history.row).isNull()
        }

    @Test
    fun `history moved while unobserved is picked up, also after a restart`() =
        runTest {
            report("a", 50_000)
            val seen = look("a", null)
            history.row = Saved(300_000, DURATION, clock + 5_000)
            assertThat(look("a", seen.atMs).positionMs).isEqualTo(300_000)
            assertThat(WatchRelay { clock }.pickUp(history, "a", URL, seen.atMs).elsewhere).isTrue()
        }

    @Test
    fun `a removed row takes the baton with it, however it was removed`() =
        runTest {
            history.row = Saved(1_000, DURATION, clock)
            report("a", 50_000)
            assertThat(look("a", null).positionMs).isEqualTo(50_000)
            history.row = null
            assertThat(look("a", null).positionMs).isEqualTo(0)
        }

    @Test
    fun `a yield is waited for only while a page plays, and carries its position`() =
        runTest {
            stage.awaitYield(URL, 2_000)
            assertThat(currentTime).isEqualTo(0)
            val seen = look("a", null)
            stage.update("a", URL, isPlaying = true, positionMs = 10_000, durationMs = DURATION)
            launch {
                delay(300)
                clock += 1_000
                stage.update("a", URL, isPlaying = false, positionMs = 138_000, durationMs = DURATION)
            }
            stage.awaitYield(URL, 2_000)
            assertThat(currentTime).isEqualTo(300)
            val pickup = look(PHONE_VIEW, seen.atMs)
            assertThat(pickup.positionMs).isEqualTo(138_000)
            assertThat(pickup.elsewhere).isTrue()
        }

    @Test
    fun `a page that never answers is given up on, and leaves with its connection`() =
        runTest {
            stage.update("a", URL, isPlaying = true, positionMs = 0, durationMs = DURATION)
            stage.awaitYield(URL, 2_000)
            assertThat(currentTime).isEqualTo(2_000)
            stage.leave(setOf("a"))
            stage.awaitYield(URL, 2_000)
            assertThat(currentTime).isEqualTo(2_000)
        }
}
