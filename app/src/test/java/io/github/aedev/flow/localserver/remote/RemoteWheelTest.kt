package io.github.aedev.flow.localserver.remote

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RemoteWheelTest {
    @get:Rule
    val rule = createComposeRule()

    private val sent = mutableListOf<String>()

    @Before
    fun show() {
        rule.setContent {
            MaterialTheme { Box(Modifier.testTag("wheel")) { DirectionWheel(sent::add, 200.dp) } }
        }
    }

    private fun hold(
        at: (Float, Float) -> Offset,
        ms: Long,
    ) {
        val wheel = rule.onNodeWithTag("wheel")
        rule.mainClock.autoAdvance = false
        wheel.performTouchInput { down(at(width.toFloat(), height.toFloat())) }
        rule.mainClock.advanceTimeBy(ms)
        wheel.performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun `a tap moves one step`() {
        hold({ w, h -> Offset(w / 2, h * 0.9f) }, 50)
        assertThat(sent).containsExactly("key:down")
    }

    @Test
    fun `a held direction repeats until release and never opens options`() {
        hold({ w, h -> Offset(w / 2, h * 0.9f) }, 1_500)
        assertThat(sent.size).isAtLeast(4)
        assertThat(sent.toSet()).containsExactly("hold:down")
    }

    @Test
    fun `held OK opens options without confirming, tapped OK confirms`() {
        hold({ w, h -> Offset(w / 2, h / 2) }, 1_000)
        assertThat(sent).containsExactly("key:menu")
        sent.clear()
        hold({ w, h -> Offset(w / 2, h / 2) }, 50)
        assertThat(sent).containsExactly("key:ok")
    }

    @Test
    fun `the repeat speeds up to a floor`() {
        assertThat(repeatDelayMs(0)).isGreaterThan(repeatDelayMs(3))
        assertThat(repeatDelayMs(50)).isEqualTo(repeatDelayMs(500))
    }
}
