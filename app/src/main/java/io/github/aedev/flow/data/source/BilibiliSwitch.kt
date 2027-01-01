package io.github.aedev.flow.data.source

import android.content.Context
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.di.ApplicationScope
import io.github.aedev.flow.di.bilibiliEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Shared hot [bilibiliEnabled]: single store collector, first-composition value. */
@Singleton
class BilibiliSwitch
    @Inject
    constructor(
        preferences: PlayerPreferences,
        @ApplicationScope scope: CoroutineScope,
    ) {
        val enabled: StateFlow<Boolean> = preferences.bilibiliEnabled.stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)

        companion object {
            internal fun of(context: Context): BilibiliSwitch = bilibiliEntryPoint(context).bilibiliSwitch()
        }
    }
