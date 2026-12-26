package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.DEEP_FLOW_NEVER_EXPIRES_HOURS
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SearchHistoryRepository
import io.github.aedev.flow.localserver.localServerEntryPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private fun HistoryDbHelper.searchHistoryRepository() = localServerEntryPoint(appContext).searchHistoryRepository()

/** `SearchHistoryRepository` query strings; [deleteSearchQuery] by text. */
fun HistoryDbHelper.addSearchQuery(query: String?) {
    if (query.isNullOrBlank()) return
    runBlocking {
        // Deep Flow: no search history.
        if (localServerEntryPoint(appContext).privacyGate().allowsSearchHistory()) searchHistoryRepository().saveSearchQuery(query.trim())
    }
}

fun HistoryDbHelper.searchHistory(): List<String> =
    runBlocking {
        searchHistoryRepository().getRecentSearches(10).map { it.query }
    }

fun HistoryDbHelper.deleteSearchQuery(query: String?) {
    if (query.isNullOrBlank()) return
    runBlocking {
        val repo = searchHistoryRepository()
        val item = repo.getSearchHistoryFlow().first().find { it.query == query }
        if (item != null) repo.deleteSearchItem(item.id)
    }
}

internal fun HistoryDbHelper.playerPreferences() = localServerEntryPoint(appContext).playerPreferences()

/** `PlayerPreferences`: `videoQuality` Wi-Fi slot; phone toggles in [PhoneToggle]. */
fun HistoryDbHelper.videoQuality(): String = runBlocking { playerPreferences().defaultQualityWifi.first().label }

/** [endsAt]: timer expiry epoch ms; 0: inactive. */
data class DeepFlowStatus(
    val active: Boolean,
    val endsAt: Long,
)

fun HistoryDbHelper.deepFlow(): DeepFlowStatus =
    runBlocking {
        val preferences = playerPreferences()
        if (!preferences.isDeepFlowCurrentlyActive()) return@runBlocking DeepFlowStatus(active = false, endsAt = 0L)
        DeepFlowStatus(
            active = true,
            endsAt = deepFlowEndsAt(preferences.deepFlowActivatedAt.first(), preferences.deepFlowExpireHours.first()),
        )
    }

internal fun deepFlowChangeFlows(preferences: PlayerPreferences): List<Flow<Any?>> =
    listOf(preferences.deepFlowActive, preferences.deepFlowActivatedAt, preferences.deepFlowExpireHours)

fun HistoryDbHelper.setDeepFlow(enabled: Boolean) {
    runBlocking { playerPreferences().setDeepFlowActive(enabled) }
}

internal fun deepFlowEndsAt(
    activatedAt: Long,
    expireHours: Int,
): Long = if (expireHours == DEEP_FLOW_NEVER_EXPIRES_HOURS) 0L else activatedAt + expireHours * 3_600_000L
