package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.recommendation.FlowNeuroEngine
import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.serverScope
import io.github.aedev.flow.localserver.source.streamInfo
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.ui.screens.player.WatchSessionTracker
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.launch

// Web activity → native tracker, engine and recap ledger.

internal val watchSessions = WatchSessions(serverScope)
internal val watchRelay = WatchRelay()

/** Single entry for page playback: relay, engine click, native watch session. */
internal suspend fun RequestContext.reportWatch(report: WatchReport) {
    val news = watchRelay.move(report, keep = report.hasPlace)
    phoneSide.pageMoved(phone.history, report)
    when {
        report.serviceId != null -> trackSession(report, report.serviceId, news)
        news && report.hasPlace -> savePosition(report)
    }
}

private suspend fun RequestContext.savePosition(report: WatchReport) {
    if (watchSessions.isHeld(report.videoId)) return
    phone.history.updateWatchPosition(report.videoUrl, report.positionMs, report.durationMs)
}

private suspend fun RequestContext.trackSession(
    report: WatchReport,
    serviceId: Int,
    news: Boolean,
) {
    val videoId = report.videoId
    if (news) {
        val details = watchSessions.open(report, watchSource(serviceId, report.videoUrl))
        if (report.event == WatchEvent.START) {
            if (report.viewerChose) serverScope.launch { details.await()?.let { phone.activity.recordClick(it) } }
        } else {
            (phone.history.entry(videoId)?.toVideo() ?: details.await())?.let { watchSessions.progress(report, it) }
        }
    }
    when (report.event) {
        WatchEvent.END -> watchSessions.end(videoId)
        WatchEvent.LEFT -> watchSessions.leave(videoId)
        else -> Unit
    }
}

private suspend fun RequestContext.watchSource(
    serviceId: Int,
    videoUrl: String,
): WatchSource {
    val shortsEnabled = !phone.settings.isOn(PhoneToggle.HIDE_SHORTS)
    val content = source
    return WatchSource(
        tracker = { richVideoFor -> phone.activity.tracker(shortsEnabled, richVideoFor) },
        describe = {
            runCatching { content.streamInfo(serviceId, videoUrl).toFlowVideo() }
                .onFailure { serverLog("Watch details failed: ${it.message}") }
                .getOrNull()
        },
    )
}

private fun VideoHistoryEntry.toVideo() =
    Video(
        id = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = (duration / 1000).toInt(),
        viewCount = 0,
        uploadDate = "",
        isShort = isShort,
    )

/** Web activity recording. */
internal class PhoneActivity(
    private val phone: PhoneData,
) {
    fun tracker(
        shortsEnabled: Boolean,
        richVideoFor: (String) -> Video?,
    ) = WatchSessionTracker(
        context = phone.appContext,
        viewHistory = phone.graph.viewHistory(),
        repository = phone.graph.youTubeRepository(),
        homeFeedCacheRepository = phone.graph.homeFeedCache(),
        videoStats = phone.graph.videoStats(),
        scope = serverScope,
        networkDispatcher = PerformanceDispatcher.networkIO,
        shortsEnabled = { shortsEnabled },
        relatedVideosFor = { emptyList() },
        richVideoFor = richVideoFor,
    )

    fun recordClick(video: Video) = FlowNeuroEngine.onVideoInteractionAsync(phone.appContext, video, InteractionType.CLICK)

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
