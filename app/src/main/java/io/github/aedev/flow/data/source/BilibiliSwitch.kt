package io.github.aedev.flow.data.source

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Shared [bilibiliEnabled] state: one store collector, value known at first composition. */
@Singleton
class BilibiliSwitch
    @Inject
    constructor(
        preferences: PlayerPreferences,
        @ApplicationScope scope: CoroutineScope,
    ) {
        val enabled: StateFlow<Boolean> = preferences.bilibiliEnabled.stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)

        @EntryPoint
        @InstallIn(SingletonComponent::class)
        internal interface Access {
            fun bilibiliSwitch(): BilibiliSwitch
        }

        companion object {
            internal fun of(context: Context): BilibiliSwitch =
                EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).bilibiliSwitch()
        }
    }
