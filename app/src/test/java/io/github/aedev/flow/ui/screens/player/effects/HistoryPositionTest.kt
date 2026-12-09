package io.github.aedev.flow.ui.screens.player.effects

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HistoryPositionTest {
    @Test
    fun `player position wins over a frozen screen position`() {
        assertThat(historyPosition("a", "a", playerPositionMs = 90_000, screenPositionMs = 10_000)).isEqualTo(90_000)
    }

    @Test
    fun `no write once the player moved to another video`() {
        assertThat(historyPosition("a", "b", playerPositionMs = 5_000, screenPositionMs = 10_000)).isNull()
    }

    @Test
    fun `screen position while the player has no video or position`() {
        assertThat(historyPosition("a", null, playerPositionMs = null, screenPositionMs = 10_000)).isEqualTo(10_000)
        assertThat(historyPosition("a", "a", playerPositionMs = null, screenPositionMs = 10_000)).isEqualTo(10_000)
    }
}
