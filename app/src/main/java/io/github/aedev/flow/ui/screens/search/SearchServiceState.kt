package io.github.aedev.flow.ui.screens.search

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

/** Search service pick; change re-keys results pager. */
internal class SearchServiceState {
    private val _id = MutableStateFlow(0)
    val id: StateFlow<Int> = _id.asStateFlow()

    fun set(serviceId: Int) {
        _id.value = serviceId
    }

    fun <K> keyed(
        keys: Flow<K>,
        withService: (K, Int) -> K,
    ): Flow<K> = combine(keys, _id, withService)
}
