package io.github.aedev.flow.ui.screens.settings.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.setBilibiliEnabled
import io.github.aedev.flow.ui.components.settings.SettingsGroupScope
import io.github.aedev.flow.ui.components.shared.FlowSwitchRow
import io.github.aedev.flow.ui.components.shared.rememberBilibiliEnabled
import io.github.aedev.flow.ui.screens.settings.index.UseBilibiliEntry
import kotlinx.coroutines.launch

internal fun SettingsGroupScope.bilibiliSwitch() =
    row(UseBilibiliEntry.key) { shape ->
        val context = LocalContext.current
        val preferences = remember(context) { PlayerPreferences(context) }
        val scope = rememberCoroutineScope()
        FlowSwitchRow(
            title = stringResource(UseBilibiliEntry.title),
            supportingText = UseBilibiliEntry.summary?.let { stringResource(it) },
            checked = rememberBilibiliEnabled(),
            onCheckedChange = { on -> scope.launch { preferences.setBilibiliEnabled(on) } },
            leadingIcon = Icons.Outlined.SmartDisplay,
            shape = shape,
        )
    }
