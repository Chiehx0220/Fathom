package io.github.aedev.flow.localserver

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.local.WatchProgressStore
import io.github.aedev.flow.data.local.dao.WatchProgress
import io.github.aedev.flow.data.local.isWatched
import io.github.aedev.flow.player.WatchedSuggestions
import io.github.aedev.flow.ui.screens.home.HomeHistoryFilterResult
import io.github.aedev.flow.ui.screens.home.filterHomeHistory
import io.github.aedev.flow.ui.screens.home.orderContinueWatching
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LocalServerWatchEntryPoint {
    fun watchProgressStore(): WatchProgressStore

    fun watchedSuggestions(): WatchedSuggestions
}

internal fun HistoryDbHelper.watchEntryPoint(): LocalServerWatchEntryPoint =
    EntryPointAccessors.fromApplication(appContext, LocalServerWatchEntryPoint::class.java)

private fun HistoryDbHelper.watchProgress(): Flow<List<WatchProgress>> = watchEntryPoint().watchProgressStore().videoProgress

/** Watched ids: phone threshold, imported-rows setting. */
internal suspend fun HistoryDbHelper.watchedIds(): Set<String> {
    val preferences = PlayerPreferences(appContext)
    val threshold = preferences.watchedThreshold.first()
    val countImported = preferences.countImportedAsWatched.first()
    return watchProgress()
        .first()
        .filter { threshold.isWatched(it.position, it.duration, countImported) }
        .mapTo(HashSet()) { it.videoId }
}

/** Phone Home history filter. */
internal fun HistoryDbHelper.homeHistory(): Flow<HomeHistoryFilterResult> {
    val preferences = PlayerPreferences(appContext)
    return combine(
        watchProgress(),
        preferences.hideWatchedVideosFromHome,
        preferences.watchedThreshold.combine(preferences.countImportedAsWatched, ::Pair),
        preferences.continueWatchingEnabled,
        preferences.hideWatchedShorts,
    ) { history, hideWatched, (threshold, countImported), enabled, hideWatchedShorts ->
        filterHomeHistory(
            history = history,
            hideWatchedVideos = hideWatched,
            watchedThreshold = threshold,
            continueWatchingEnabled = enabled,
            hideWatchedShorts = hideWatchedShorts,
            countImported = countImported,
        )
    }
}

/** Phone Home continue shelf. */
internal fun HistoryDbHelper.continueWatching(): Flow<List<VideoHistoryEntry>> =
    homeHistory()
        .map { it.continueWatchingIds }
        .map { ids -> orderContinueWatching(ids, if (ids.isEmpty()) emptyList() else viewHistory().getEntries(ids)) }

internal fun HistoryDbHelper.continueCards(): List<VideoCard> = runBlocking { continueWatching().first().toVideoCards() }

private val VideoHistoryEntry.percent get() = progressPercentage.toInt().coerceIn(0, 100)

/** Frame for [before] → [after]; null: no visible change. */
internal fun continueFrame(
    before: List<VideoHistoryEntry>,
    after: List<VideoHistoryEntry>,
): String? {
    if (before.map { it.videoId } != after.map { it.videoId }) return TOPIC_CONTINUE
    val moved = after.filterIndexed { index, entry -> entry.percent != before[index].percent }
    val card = moved.singleOrNull() ?: return TOPIC_CONTINUE.takeIf { moved.isNotEmpty() }
    val payload =
        buildJsonObject {
            put("url", videoIdToUrl(card.videoId, card.serviceId))
            put("progress", card.percent)
        }
    return "$TOPIC_PROGRESS $payload"
}

/** Shelf frames; initial value as baseline. */
@OptIn(FlowPreview::class)
internal fun continueFrames(
    shelf: Flow<List<VideoHistoryEntry>>,
    settleMs: Long,
): Flow<String> =
    flow {
        var before: List<VideoHistoryEntry>? = null
        shelf.distinctUntilChanged().debounce(settleMs).collect { after ->
            before?.let { continueFrame(it, after) }?.let { emit(it) }
            before = after
        }
    }
