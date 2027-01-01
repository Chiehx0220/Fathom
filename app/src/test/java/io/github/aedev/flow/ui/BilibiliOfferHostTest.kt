package io.github.aedev.flow.ui

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.data.local.playerPreferencesDataStore
import io.github.aedev.flow.data.local.setBilibiliEnabled
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class BilibiliOfferHostTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = PlayerPreferences(context)

    @Before
    fun setUp() =
        runBlocking<Unit> {
            context.playerPreferencesDataStore.edit { it.clear() }
            preferences.setBilibiliEnabled(false)
        }

    private fun enabled() = runBlocking { preferences.bilibiliEnabled.first() }

    private fun show() {
        val snackbar = SnackbarHostState()
        rule.setContent {
            MaterialTheme {
                SnackbarHost(snackbar)
                BilibiliOfferHost(enabled = true, preferences, snackbar)
            }
        }
        BilibiliOffer.linkOpened()
    }

    private fun tap(id: Int) {
        val text = context.getString(id)
        rule.waitUntil(WAIT_MS) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).performClick()
    }

    @Test
    fun `Add turns Bilibili on, Undo turns it off again`() {
        show()

        tap(R.string.bilibili_offer_add)
        rule.waitUntil(WAIT_MS) { enabled() }
        tap(R.string.undo)
        rule.waitUntil(WAIT_MS) { !enabled() }

        BilibiliOffer.linkOpened()
        rule.waitForIdle()
        assertThat(rule.onAllNodesWithText(context.getString(R.string.bilibili_offer)).fetchSemanticsNodes()).isEmpty()
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
