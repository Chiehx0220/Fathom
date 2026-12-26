package io.github.aedev.flow.localserver.phone

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import io.github.aedev.flow.data.stats.LedgerTime
import io.github.aedev.flow.data.stats.RankedItem
import io.github.aedev.flow.data.stats.RecapPeriod
import io.github.aedev.flow.data.stats.ViewFormat
import io.github.aedev.flow.localserver.LocalServerEntryPoint
import io.github.aedev.flow.localserver.api.ErrorBody
import io.github.aedev.flow.localserver.api.fail
import io.github.aedev.flow.localserver.api.toDto
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.RequestContext
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.localserver.web.WebFormat
import io.github.aedev.flow.ui.screens.recap.RecapRoutes
import io.github.aedev.flow.ui.screens.recap.RecapSource
import io.github.aedev.flow.ui.screens.recap.RecapUiState
import io.github.aedev.flow.ui.screens.recap.RecapViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

// Recap bridge: headless [RecapViewModel], video ledger.

private const val LOAD_TIMEOUT_MS = 20_000L

/** Ledger snapshot: one read per ViewModel. */
private const val SNAPSHOT_TTL_MS = 60_000L

private object LocalServerRecap {
    private val mutex = Mutex()
    private var graph: LocalServerEntryPoint? = null
    private var builtAt = 0L
    private val host =
        HeadlessViewModel(RecapViewModel::class.java) {
            val app = checkNotNull(graph)
            RecapViewModel(
                videoStats = app.videoStats(),
                musicBrain = app.musicBrain(),
                watchHistoryDao = app.watchHistoryDao(),
                searchHistory = app.searchHistoryRepository(),
                images = app.recapImages(),
                musicGraph = app.musicGraph(),
                linkedWatchTime = app.linkedWatchTime(),
                preferences = app.playerPreferences(),
            )
        }

    fun release() = host.release()

    private fun current(entryPoint: LocalServerEntryPoint): RecapViewModel {
        if (SystemClock.elapsedRealtime() - builtAt >= SNAPSHOT_TTL_MS) host.release()
        graph = entryPoint
        return host.current ?: host.get().also { builtAt = SystemClock.elapsedRealtime() }
    }

    /** [asked] null: newest month. */
    suspend fun state(
        graph: LocalServerEntryPoint,
        asked: RecapPeriod?,
    ): RecapUiState? =
        mutex.withLock {
            val recap = current(graph)
            withTimeoutOrNull(LOAD_TIMEOUT_MS) {
                val loaded = recap.state.first { !it.loading }
                val newest = loaded.months.firstOrNull() ?: return@withTimeoutOrNull loaded
                val period = asked ?: RecapPeriod.Month(newest)
                // Unpersisted source: phone choice untouched.
                recap.openAt(period, RecapSource.VIDEO)
                recap.state.first { it.period == period && it.source == RecapSource.VIDEO && it.summary?.period == period }
            }
        }
}

internal fun releaseLocalServerRecap() = LocalServerRecap.release()

@Serializable
internal class RankDto(
    val id: String,
    val name: String,
    val count: Int,
    val detail: String,
    val imageUrl: String,
)

private fun List<RankedItem>.toRanks() =
    map {
        RankDto(
            it.id,
            it.name,
            it.count,
            it.detail,
            it.imageUrl
                .takeIf(String::isNotBlank)
                ?.let(WebFormat::getThumbnailUrl)
                .orEmpty(),
        )
    }

@Serializable
internal class RecapDto(
    val months: List<String>,
    val period: String,
    val empty: Boolean,
    val periodEmpty: Boolean,
    val totalMs: Long = 0,
    val previousTotalMs: Long? = null,
    val views: Int = 0,
    val activeDays: Int = 0,
    val longestStreak: Int = 0,
    val busiestDay: String? = null,
    val busiestMs: Long = 0,
    val days: Map<String, Long> = emptyMap(),
    val hours: List<Int> = emptyList(),
    val weekdays: List<Int> = emptyList(),
    val insights: List<String> = emptyList(),
    val channels: List<RankDto> = emptyList(),
    val videos: List<RankDto> = emptyList(),
    val topics: List<String> = emptyList(),
    val newTopics: List<String> = emptyList(),
    val formats: Map<String, Long> = emptyMap(),
    val discovered: List<String> = emptyList(),
    val skippedVideos: List<RankDto> = emptyList(),
    val dislikes: Int = 0,
    val actions: Map<String, Int> = emptyMap(),
    val queries: List<RankDto> = emptyList(),
    val sponsor: Map<String, Long> = emptyMap(),
    val history: List<RankDto> = emptyList(),
)

private fun RecapUiState.toDto(): RecapDto {
    val months = months.map(LedgerTime::monthKey)
    val summary = summary
    if (summary == null || isEmpty) return RecapDto(months, RecapRoutes.encode(period), empty = isEmpty, periodEmpty = true)
    val video = summary.video
    val activity = video.activity
    return RecapDto(
        months = months,
        period = RecapRoutes.encode(period),
        empty = false,
        periodEmpty = video.isEmpty,
        totalMs = activity.totalMs,
        previousTotalMs = summary.previousTotalMs,
        views = video.views,
        activeDays = activity.activeDays,
        longestStreak = activity.longestStreak,
        busiestDay = activity.busiestDay?.first?.toString(),
        busiestMs = activity.busiestDay?.second ?: 0,
        days = activity.dayMs.entries.associate { (day, ms) -> day.toString() to ms },
        hours = activity.hourCounts,
        weekdays = activity.weekdayCounts,
        insights = summary.insights.map { it.name.lowercase() },
        channels = video.topChannels.toRanks(),
        videos = video.topVideos.toRanks(),
        topics = video.topTopics.map { it.name },
        newTopics = video.newTopics,
        formats = ViewFormat.entries.associate { it.name.lowercase() to (video.formatMs[it] ?: 0L) },
        discovered = video.discoveredChannels.map { it.name },
        skippedVideos = video.skippedVideos.toRanks(),
        dislikes = video.dislikes.size,
        actions = video.actions.entries.associate { (action, count) -> action.name.lowercase() to count },
        queries = video.topQueries.toRanks(),
        sponsor = video.sponsorSkippedMs,
        history = history.map { RankDto(it.channelId, it.channelName.ifBlank { it.channelId }, it.videos, "", "") },
    )
}

/** `period`: "2026-09", "2026", "all"; absent: newest month. */
internal fun RequestContext.handleApiRecap(params: Query): RecapDto {
    val graph = localServerEntryPoint(dbHelper.appContext)
    val state =
        runBlocking { LocalServerRecap.state(graph, RecapRoutes.decode(params["period"])) }
            ?: fail(503, ErrorBody(error = "Recap unavailable"))
    return state.toDto()
}
