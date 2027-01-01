package io.github.aedev.flow.ui.screens.home

import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.IsolatedHomeFeed
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.local.setHomeContentSourceFilter
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Persisted home source filter; [onChanged] per effective change, headless builds excluded. */
internal class HomeSourceFilterState(
    private val preferences: PlayerPreferences,
    private val scope: CoroutineScope,
    private val onChanged: suspend () -> Unit,
) {
    val filter: StateFlow<HomeContentSourceFilter> =
        preferences.homeContentSourceFilter.stateIn(scope, SharingStarted.WhileSubscribed(5_000), HomeContentSourceFilter.YOUTUBE)

    init {
        if (!IsolatedHomeFeed.headless) {
            scope.launch {
                preferences.homeContentSourceFilter
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { onChanged() }
            }
        }
    }

    fun set(filter: HomeContentSourceFilter) {
        scope.launch(PerformanceDispatcher.diskIO) { preferences.setHomeContentSourceFilter(filter) }
    }
}
