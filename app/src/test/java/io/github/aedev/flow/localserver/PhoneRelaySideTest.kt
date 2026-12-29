package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.PageStage
import io.github.aedev.flow.localserver.phone.PhoneDeck
import io.github.aedev.flow.localserver.phone.PhoneRelaySide
import io.github.aedev.flow.localserver.phone.WatchRelay
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val URL = "https://www.youtube.com/watch?v=live"

class PhoneRelaySideTest {
    private val relay = WatchRelay()
    private val side = PhoneRelaySide(relay, PageStage(relay))

    @Before
    fun liveOnTheDeck() {
        mockkObject(PhoneDeck)
        every { PhoneDeck.loaded("live") } returns true
        every { PhoneDeck.url() } returns URL
        every { PhoneDeck.positionMs() } returns null
        justRun { PhoneDeck.play() }
        justRun { PhoneDeck.pause() }
        justRun { PhoneDeck.seekTo(any()) }
    }

    @After
    fun restore() = unmockkObject(PhoneDeck)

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
}
