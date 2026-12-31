package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.PageStage
import io.github.aedev.flow.localserver.phone.PhoneDeck
import io.github.aedev.flow.localserver.phone.PhoneRelaySide
import io.github.aedev.flow.localserver.phone.Saved
import io.github.aedev.flow.localserver.phone.WatchEvent
import io.github.aedev.flow.localserver.phone.WatchPositions
import io.github.aedev.flow.localserver.phone.WatchRelay
import io.github.aedev.flow.localserver.phone.WatchReport
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val URL = "https://www.youtube.com/watch?v=live"

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneRelaySideTest {
    private val relay = WatchRelay()
    private val stage = PageStage()
    private val side = PhoneRelaySide(relay, stage)
    private val playing = MutableStateFlow<String?>(null)
    private var position = 95_000L

    @Before
    fun liveOnTheDeck() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockkObject(PhoneDeck)
        every { PhoneDeck.loaded("live") } returns true
        every { PhoneDeck.url() } returns URL
        every { PhoneDeck.positionMs() } returns null
        justRun { PhoneDeck.play() }
        justRun { PhoneDeck.pause() }
        justRun { PhoneDeck.seekTo(any()) }
    }

    @After
    fun restore() {
        unmockkObject(PhoneDeck)
        Dispatchers.resetMain()
    }

    @Test
    fun `a live stream is given away paused and without a position`() {
        assertThat(side.giveAway()).isEqualTo(URL to null)
        verify { PhoneDeck.pause() }
    }

    @Test
    fun `a live stream handed to the phone plays without seeking`() {
        side.receive("live", positionMs = null, play = true)
        verify { PhoneDeck.play() }
        verify(exactly = 0) { PhoneDeck.seekTo(any()) }
    }

    private val history =
        object : WatchPositions {
            override suspend fun saved(videoUrl: String): Saved? = null

            override suspend fun updateWatchPosition(
                videoUrl: String,
                positionMs: Long,
                durationMs: Long,
            ) = Unit
        }

    private fun report(
        positionMs: Long,
        event: WatchEvent,
    ) = WatchReport(URL, positionMs, 320_000L, "page", event)

    private suspend fun page(
        positionMs: Long,
        event: WatchEvent,
    ) {
        val report = report(positionMs, event)
        relay.move(report, keep = report.hasPlace)
        side.pageMoved(history, report)
    }

    /** Phone followed, stopped at 95 s. */
    private fun onDeck(body: suspend TestScope.() -> Unit) =
        runTest {
            every { PhoneDeck.playing() } returns playing
            every { PhoneDeck.isPlaying("live") } answers { playing.value != null }
            every { PhoneDeck.positionMs() } answers { position }
            every { PhoneDeck.durationMs() } returns 320_000L
            every { PhoneDeck.seekTo(any()) } answers { position = firstArg() }
            every { PhoneDeck.park() } answers { position = 319_000L }
            backgroundScope.launch(Dispatchers.Main) { side.follow(history) }
            playing.value = URL
            playing.value = null
            body()
        }

    @Test
    fun `the phone's paused copy moves to where the page stopped`() =
        onDeck {
            page(110_000L, WatchEvent.PROGRESS)
            assertThat(position).isEqualTo(95_000L)
            page(118_000L, WatchEvent.PAUSE)
            assertThat(position).isEqualTo(118_000L)
            verify(exactly = 0) { PhoneDeck.play() }
        }

    @Test
    fun `scrubbing the followed copy is kept when it plays`() =
        onDeck {
            page(118_000L, WatchEvent.PAUSE)
            position = 20_000L
            playing.value = URL
            assertThat(position).isEqualTo(20_000L)
        }

    @Test
    fun `a playing phone is left alone when a page stops`() =
        onDeck {
            playing.value = URL
            page(118_000L, WatchEvent.PAUSE)
            assertThat(position).isEqualTo(95_000L)
        }

    @Test
    fun `the phone waits for the playing page, then goes on from its last place`() =
        onDeck {
            side.answerPage(URL, "page", take = true)
            playing.value = URL
            assertThat(position).isEqualTo(95_000L)
            page(138_000L, WatchEvent.PAUSE)
            assertThat(position).isEqualTo(138_000L)
        }

    @Test
    fun `a video the page finished is left at its end, and replays from the start`() =
        onDeck {
            page(300_000L, WatchEvent.PROGRESS)
            page(320_000L, WatchEvent.END)
            assertThat(position).isEqualTo(319_000L)
            page(320_000L, WatchEvent.LEFT)
            playing.value = URL
            assertThat(position).isEqualTo(0L)
        }

    @Test
    fun `scrubbing back from the end is kept`() =
        onDeck {
            page(300_000L, WatchEvent.PROGRESS)
            page(320_000L, WatchEvent.END)
            assertThat(position).isEqualTo(319_000L)
            page(320_000L, WatchEvent.LEFT)
            position = 60_000L
            playing.value = URL
            assertThat(position).isEqualTo(60_000L)
        }
}
