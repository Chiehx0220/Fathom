package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertWithMessage
import io.github.aedev.flow.data.shorts.SHORT_COMPLETE_FRACTION
import org.junit.Test

/** `shorts-signals.js` constant copy; reel rules: `scripts/check-mirrors.js`. */
class ShortsMirrorTest {
    @Test
    fun `completion fraction matches the web copy`() {
        assertWithMessage("shorts-signals.js COMPLETE").that(SHORT_COMPLETE_FRACTION).isEqualTo(0.9f)
    }
}
