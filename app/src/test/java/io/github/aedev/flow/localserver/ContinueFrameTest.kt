package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.localserver.phone.continueFrame
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import org.junit.Test

class ContinueFrameTest {
    private fun card(
        id: String,
        position: Long,
        timestamp: Long = 0,
    ) = VideoHistoryEntry(videoId = id, position = position, duration = 100_000, timestamp = timestamp, title = id, thumbnailUrl = "")

    @Test
    fun `one card moving sends that card`() {
        val frame = continueFrame(listOf(card("a", 10_000), card("b", 5_000)), listOf(card("a", 45_000), card("b", 5_000)))

        assertThat(frame).startsWith("progress {")
        assertThat(frame).contains("\"progress\":45")
    }

    @Test
    fun `membership or order change asks for a re-read`() {
        val a = card("a", 10_000)
        val b = card("b", 5_000)

        assertThat(continueFrame(listOf(a), listOf(b, a))).isEqualTo("continue")
        assertThat(continueFrame(listOf(a, b), listOf(b, a))).isEqualTo("continue")
        assertThat(continueFrame(listOf(a, b), emptyList())).isEqualTo("continue")
        assertThat(continueFrame(listOf(a, b), listOf(card("a", 50_000), card("b", 60_000)))).isEqualTo("continue")
    }

    @Test
    fun `timestamp alone sends nothing`() {
        assertThat(continueFrame(listOf(card("a", 10_000, timestamp = 1)), listOf(card("a", 10_400, timestamp = 2)))).isNull()
    }
}
