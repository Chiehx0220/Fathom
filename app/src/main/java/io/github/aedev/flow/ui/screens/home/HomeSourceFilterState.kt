package io.github.aedev.flow.ui.screens.home

import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.homeContentSourceFilter
import io.github.aedev.flow.data.local.setHomeContentSourceFilter
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Persisted home source filter; [onChanged] after [set]. */
internal class HomeSourceFilterState(
    private val preferences: PlayerPreferences,
    private val scope: CoroutineScope,
    private val onChanged: suspend () -> Unit,
) {
    val filter: StateFlow<HomeContentSourceFilter> = preferences.homeContentSourceFilterIn(scope, SharingStarted.WhileSubscribed(5_000))

    suspend fun current(): HomeContentSourceFilter = preferences.homeContentSourceFilter.first()

    fun set(filter: HomeContentSourceFilter) {
        scope.launch(PerformanceDispatcher.diskIO) {
            preferences.setHomeContentSourceFilter(filter)
            onChanged()
        }
    }
}
