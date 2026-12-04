package io.github.aedev.flow.data.local

import android.content.Context
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.theme.ThemeVariant

/** Theme style before any stored choice; per build type (nightly: dark). */
internal fun Context.freshThemeVariant(): ThemeVariant =
    if (resources.getBoolean(R.bool.default_theme_light)) ThemeVariant.LIGHT else ThemeVariant.DARK
