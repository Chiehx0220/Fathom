package io.github.aedev.flow.ui.screens.settings.index

import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.settings.SettingEntry
import io.github.aedev.flow.ui.components.settings.SettingsDestination

internal val UseBilibiliEntry =
    SettingEntry(
        key = "home.use_bilibili",
        title = R.string.settings_use_bilibili,
        summary = R.string.settings_use_bilibili_summary,
        section = R.string.settings_group_watching,
        destination = SettingsDestination.HOME,
    )
