package io.github.aedev.flow.ui.components.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.data.source.BilibiliSwitch

/** Bilibili offered in the interface; off: no service pickers, YouTube unmarked. */
@Composable
internal fun rememberBilibiliEnabled(): Boolean {
    val context = LocalContext.current
    val enabled by remember(context) { BilibiliSwitch.of(context).enabled }.collectAsStateWithLifecycle()
    return enabled
}
