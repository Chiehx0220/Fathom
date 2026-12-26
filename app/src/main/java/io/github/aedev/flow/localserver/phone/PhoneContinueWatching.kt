package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.local.dao.WatchProgress
import io.github.aedev.flow.data.local.isWatched
import io.github.aedev.flow.localserver.api.VideoCard
import io.github.aedev.flow.localserver.http.TOPIC_CONTINUE
import io.github.aedev.flow.localserver.http.TOPIC_PROGRESS
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.videoIdToUrl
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Continue-watching and watched ids. */
internal class PhoneContinueWatching(
    private val phone: PhoneData,
) {
    private fun watchProgress(): Flow<List<WatchProgress>> = phone.graph.watchProgressStore().videoProgress

    /** Watched ids: phone threshold, imported-rows setting. */
    suspend fun watchedIds(): Set<String> {
        val preferences = phone.graph.playerPreferences()
        val threshold = preferences.watchedThreshold.first()
        val countImported = preferences.countImportedAsWatched.first()
        return watchProgress()
            .first()
            .filter { threshold.isWatched(it.position, it.duration, countImported) }
            .mapTo(HashSet()) { it.videoId }
    }

    /** Phone Home history filter. */
    fun homeHistory(): Flow<HomeHistoryFilterResult> {
        val preferences = phone.graph.playerPreferences()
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
    fun continueWatching(): Flow<List<VideoHistoryEntry>> =
        homeHistory()
            .map { it.continueWatchingIds }
            .map { ids -> orderContinueWatching(ids, if (ids.isEmpty()) emptyList() else phone.history.viewHistory().getEntries(ids)) }

    suspend fun continueCards(): List<VideoCard> = continueWatching().first().toVideoCards()
}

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
