package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.http.Gate
import io.github.aedev.flow.localserver.http.ICON_PATH
import io.github.aedev.flow.localserver.http.PAIR_PATH
import io.github.aedev.flow.localserver.http.gateFor
import org.junit.Test

class PairingGateTest {
    @Test
    fun `an unpaired browser gets the pairing page and its icon, nothing else`() {
        assertThat(gateFor("/", paired = false, loopback = false)).isEqualTo(Gate.PAIR_PAGE)
        assertThat(gateFor("/api/v1/history", paired = false, loopback = false)).isEqualTo(Gate.REFUSE)
        assertThat(gateFor("/stream", paired = false, loopback = false)).isEqualTo(Gate.REFUSE)
        assertThat(gateFor(PAIR_PATH, paired = false, loopback = false)).isEqualTo(Gate.ADMIT)
        assertThat(gateFor(ICON_PATH, paired = false, loopback = false)).isEqualTo(Gate.ADMIT)
    }

    @Test
    fun `a paired browser and the phone itself pass`() {
        assertThat(gateFor("/api/v1/history", paired = true, loopback = false)).isEqualTo(Gate.ADMIT)
        assertThat(gateFor("/api/v1/history", paired = false, loopback = true)).isEqualTo(Gate.ADMIT)
    }
}
