package io.github.aedev.flow.ui.screens.search

import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.bilibiliEnabled
import io.github.aedev.flow.data.local.searchServiceId
import io.github.aedev.flow.data.local.setSearchService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Search service of one page: last used at opening, own pick after; YouTube while Bilibili is off. Change re-keys the results pager. */
internal class SearchServiceState(
    private val preferences: PlayerPreferences,
    private val scope: CoroutineScope,
) {
    private val picked = MutableStateFlow<Int?>(null)
    private val current: Flow<Int> =
        combine(picked, preferences.bilibiliEnabled) { id, enabled ->
            if (enabled) id ?: preferences.searchServiceId().also { picked.compareAndSet(null, it) } else ServiceIds.YOUTUBE
        }.distinctUntilChanged()

    val id: StateFlow<Int> = current.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ServiceIds.YOUTUBE)

    fun set(serviceId: Int) {
        picked.value = serviceId
        scope.launch { preferences.setSearchService(serviceId) }
    }

    fun <K> keyed(
        keys: Flow<K>,
        withService: (K, Int) -> K,
    ): Flow<K> = combine(keys, current, withService)
}
