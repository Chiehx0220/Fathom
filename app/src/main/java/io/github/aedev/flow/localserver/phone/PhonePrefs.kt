package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.DEEP_FLOW_NEVER_EXPIRES_HOURS
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SearchHistoryRepository
import io.github.aedev.flow.localserver.localServerEntryPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Search history, video quality, Deep Flow. */
internal class PhonePrefs(
    private val phone: PhoneData,
) {
    private fun searchHistoryRepository() = phone.graph.searchHistoryRepository()

    /** `SearchHistoryRepository` query strings; [deleteSearchQuery] by text. */
    suspend fun addSearchQuery(query: String?) {
        if (query.isNullOrBlank()) return
        // Deep Flow: no search history.
        if (phone.graph.privacyGate().allowsSearchHistory()) searchHistoryRepository().saveSearchQuery(query.trim())
    }

    suspend fun searchHistory(): List<String> = searchHistoryRepository().getRecentSearches(10).map { it.query }

    suspend fun deleteSearchQuery(query: String?) {
        if (query.isNullOrBlank()) return
        val repo = searchHistoryRepository()
        val item = repo.getSearchHistoryFlow().first().find { it.query == query }
        if (item != null) repo.deleteSearchItem(item.id)
    }

    /** `PlayerPreferences`: `videoQuality` Wi-Fi slot; phone toggles in [PhoneToggle]. */
    suspend fun videoQuality(): String =
        phone
            .playerPreferences()
            .defaultQualityWifi
            .first()
            .label

    suspend fun deepFlow(): DeepFlowStatus {
        val preferences = phone.playerPreferences()
        if (!preferences.isDeepFlowCurrentlyActive()) return DeepFlowStatus(active = false, endsAt = 0L)
        return DeepFlowStatus(
            active = true,
            endsAt = deepFlowEndsAt(preferences.deepFlowActivatedAt.first(), preferences.deepFlowExpireHours.first()),
        )
    }

    suspend fun setDeepFlow(enabled: Boolean) {
        phone.playerPreferences().setDeepFlowActive(enabled)
    }
}

/** [endsAt]: timer expiry epoch ms; 0: inactive. */
data class DeepFlowStatus(
    val active: Boolean,
    val endsAt: Long,
)

internal fun deepFlowChangeFlows(preferences: PlayerPreferences): List<Flow<Any?>> =
    listOf(preferences.deepFlowActive, preferences.deepFlowActivatedAt, preferences.deepFlowExpireHours)

internal fun deepFlowEndsAt(
    activatedAt: Long,
    expireHours: Int,
): Long = if (expireHours == DEEP_FLOW_NEVER_EXPIRES_HOURS) 0L else activatedAt + expireHours * 3_600_000L
