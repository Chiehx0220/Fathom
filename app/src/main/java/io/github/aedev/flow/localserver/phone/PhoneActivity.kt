package io.github.aedev.flow.localserver.phone

import android.os.SystemClock
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.stats.ViewFormat
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.serverScope
import io.github.aedev.flow.localserver.source.ContentSource
import io.github.aedev.flow.localserver.source.streamInfo
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.ui.screens.player.viewEventFor
import io.github.aedev.flow.ui.screens.player.watchSignalFor
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Web activity → engine and recap ledger, native rules.

internal val watchSessions = WatchSessions(serverScope, SystemClock::elapsedRealtime)
internal val watchRelay = WatchRelay()

private const val FLUSH_TIMEOUT_MS = 3_000L

/** Open views graded before process exit; bounded. */
internal suspend fun flushWatchSessions() {
    withTimeoutOrNull(FLUSH_TIMEOUT_MS) { watchSessions.endAll().joinAll() }
}

internal fun RequestContext.trackWatch(
    serviceId: Int,
    videoUrl: String,
    positionMs: Long,
    durationMs: Long,
) {
    val db = phone
    val content = source
    watchSessions.report(LocalServerMedia.getVideoId(videoUrl), positionMs, durationMs) { result ->
        runCatching { db.activity.recordWatch(content, serviceId, videoUrl, result) }
            .onFailure { serverLog("Watch record failed: ${it.message}") }
    }
}

/** Web activity recording. */
internal class PhoneActivity(
    private val phone: PhoneData,
) {
    suspend fun recordWatch(
        source: ContentSource,
        serviceId: Int,
        videoUrl: String,
        result: WatchResult,
    ) {
        val info = source.streamInfo(serviceId, videoUrl)
        val video = info.toFlowVideo()
        val format =
            when {
                result.durationMs <= 0L -> ViewFormat.LIVE
                video.isShort -> ViewFormat.SHORT
                else -> ViewFormat.LONG
            }
        val signal = watchSignalFor(result.maxPositionMs, result.durationMs)
        viewEventFor(video, format, result.watchedMs, signal, viewAlreadySent = result.alreadyCounted)
            ?.let { phone.graph.videoStats().onView(it, video) }
        serverLog("View graded: ${signal?.type} ${result.watchedMs / 1000}s watched, teach=${result.teach}")
        // Shorts: classifier rules, no watch signal.
        if (format == ViewFormat.LONG && signal != null && result.teach) {
            phone.ranking.reportFlowNeuroInteraction(info, signal.type, signal.fractionWatched)
        }
    }

    /** New query: engine interest, recap count (text only with search history on). */
    fun recordSearch(query: String) {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty() || normalized == lastSearched) return
        lastSearched = normalized
        val graph = phone.graph
        serverScope.launch {
            runCatching { FlowNeuroEngine.onSearchQuery(phone.appContext, query) }
            runCatching { graph.videoStats().onSearch(query.takeIf { graph.searchHistoryRepository().isSearchHistoryEnabled() }) }
        }
    }

    fun recordSponsorSkip(
        category: String,
        skippedMs: Long,
    ) = phone.graph.videoStats().onSponsorSkip(category, skippedMs)
}

@Volatile
private var lastSearched: String? = null
