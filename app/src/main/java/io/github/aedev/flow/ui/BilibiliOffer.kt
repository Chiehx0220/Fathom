package io.github.aedev.flow.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.setBilibiliEnabled
import io.github.aedev.flow.data.local.takeBilibiliOffer
import kotlinx.coroutines.channels.Channel

/** Opened Bilibili link: pending question whether to add Bilibili. */
internal object BilibiliOffer {
    private val opened = Channel<Unit>(Channel.CONFLATED)

    fun linkOpened() {
        opened.trySend(Unit)
    }

    suspend fun awaitLink() = opened.receive()
}

/** One-time question with Undo, [enabled] once the shell is up. */
@Composable
internal fun BilibiliOfferHost(
    enabled: Boolean,
    preferences: PlayerPreferences,
    snackbar: SnackbarHostState,
) {
    val question = stringResource(R.string.bilibili_offer)
    val add = stringResource(R.string.bilibili_offer_add)
    val added = stringResource(R.string.bilibili_added)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(enabled) {
        while (enabled) {
            BilibiliOffer.awaitLink()
            if (!preferences.takeBilibiliOffer()) continue
            if (snackbar.showSnackbar(question, add, duration = SnackbarDuration.Long) != SnackbarResult.ActionPerformed) continue
            preferences.setBilibiliEnabled(true)
            if (snackbar.showSnackbar(added, undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                preferences.setBilibiliEnabled(false)
            }
        }
    }
}
