package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.screens.player.WatchSessionTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val IDLE_END_MS = 10 * 60_000L
private const val LIMIT = 64

/** What a view needs from the app: native tracker, full video details. */
internal class WatchSource(
    val tracker: (richVideoFor: (String) -> Video?) -> WatchSessionTracker,
    val describe: suspend () -> Video?,
)

/**
 * Page playback → native [WatchSessionTracker], one per video: several browsers.
 * Page teardown: app-background checkpoint. End: client report, [idleMs] silence, server stop.
 */
internal class WatchSessions(
    private val scope: CoroutineScope,
    private val idleMs: Long = IDLE_END_MS,
) {
    private class View(
        source: WatchSource,
    ) {
        @Volatile var video: Video? = null
        val tracker = source.tracker { video }
        var details: Deferred<Video?>? = null
        var idle: Job? = null
    }

    private val views =
        object : LinkedHashMap<String, View>(LIMIT, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, View>): Boolean = size > LIMIT
        }

    // Marked watched mid-play, until another video plays.
    private var held: String? = null

    /** Opened or resumed view; full details once looked up. */
    @Synchronized
    fun open(
        report: WatchReport,
        source: WatchSource,
    ): Deferred<Video?> {
        val videoId = report.videoId
        held?.takeIf { it != videoId }?.let(::release)
        val view = views.getOrPut(videoId) { View(source) }
        view.tracker.onLoadStarted(videoId, report.viewerChose)
        if (videoId == held) view.tracker.holdWatched(videoId)
        view.idle?.cancel()
        view.idle =
            scope.launch {
                delay(idleMs)
                leave(videoId)
                end(videoId)
            }
        return view.details?.takeIf { it.isActive || view.video != null }
            ?: scope.async { source.describe()?.copy(id = videoId).also { view.video = it } }.also { view.details = it }
    }

    /** Position of an [open] view; [video]: history row details. */
    @Synchronized
    fun progress(
        report: WatchReport,
        video: Video,
    ) {
        val tracker = views[report.videoId]?.tracker ?: return
        if (report.durationMs <= 0) return tracker.trackLive(video, report.positionMs)
        tracker.savePlaybackPosition(
            videoId = report.videoId,
            positionMs = report.positionMs,
            durationMs = report.durationMs,
            title = video.title,
            thumbnailUrl = video.thumbnailUrl,
            channelName = video.channelName,
            channelId = video.channelId,
            isShort = video.isShort,
            isLocal = false,
        )
    }

    @Synchronized
    fun isHeld(videoId: String): Boolean = videoId == held

    @Synchronized
    fun hold(videoId: String) {
        held = videoId
        views[videoId]?.tracker?.holdWatched(videoId)
    }

    @Synchronized
    fun release(videoId: String) {
        if (held != videoId) return
        held = null
        views[videoId]?.tracker?.releaseWatched(videoId)
    }

    /** Page gone, possibly back soon. */
    @Synchronized
    fun leave(videoId: String) {
        views[videoId]?.tracker?.checkpoint()
    }

    @Synchronized
    fun end(videoId: String) {
        val view = views[videoId] ?: return
        view.tracker.finalizeActiveSession()
        view.idle?.cancel()
    }

    /** Server stop, profile switch. */
    @Synchronized
    fun endAll() {
        views.keys.toList().forEach {
            leave(it)
            end(it)
        }
        views.clear()
        held = null
    }
}
