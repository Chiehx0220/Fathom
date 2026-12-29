package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.recommendation.InteractionType
import io.github.aedev.flow.ui.screens.player.engineSignalFor
import io.github.aedev.flow.ui.screens.player.watchSignalFor
import io.github.aedev.flow.ui.screens.player.watchedStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One finished web view; [teach]: engine signal still due, [alreadyCounted]: recap view recorded. */
internal class WatchResult(
    val maxPositionMs: Long,
    val durationMs: Long,
    val watchedMs: Long,
    val teach: Boolean,
    val alreadyCounted: Boolean,
    val viewerChose: Boolean,
)

private typealias Grade = suspend (WatchResult) -> Unit

private const val IDLE_END_MS = 10 * 60_000L

/** `viewEventFor` live threshold. */
private const val LIVE_VIEW_MS = 60_000L

/**
 * Progress reports → one grading per view (`WatchSessionTracker` rules), per video: several browsers.
 * End: client report, [idleMs] silence, server stop.
 */
internal class WatchSessions(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val idleMs: Long = IDLE_END_MS,
) {
    private class Session(
        var positionMs: Long,
        var durationMs: Long,
        var wallMs: Long,
        var grade: Grade,
        val viewerChose: Boolean,
        var marked: Boolean,
    ) {
        var maxPositionMs = positionMs
        var watchedMs = 0L
        var timer: Job? = null
    }

    private val open = HashMap<String, Session>()
    private var taught: String? = null
    private var counted: String? = null

    // Marked watched mid-play: no progress write, no skip signal.
    private var held: String? = null

    @Synchronized
    fun report(
        report: WatchReport,
        grade: Grade,
    ) {
        val videoId = report.videoId
        val positionMs = report.positionMs
        val durationMs = report.durationMs
        if (videoId != held) held = null
        val session =
            open.getOrPut(videoId) { Session(positionMs, durationMs, now(), grade, report.viewerChose, videoId == held) }
        session.watchedMs += watchedStep(now() - session.wallMs, positionMs - session.positionMs)
        session.wallMs = now()
        session.positionMs = positionMs
        session.maxPositionMs = maxOf(session.maxPositionMs, positionMs)
        session.durationMs = maxOf(session.durationMs, durationMs)
        session.grade = grade
        session.timer?.cancel()
        session.timer =
            scope.launch {
                delay(idleMs)
                end(videoId, interrupted = true)
            }
    }

    @Synchronized
    fun isHeld(videoId: String): Boolean = videoId == held

    @Synchronized
    fun hold(videoId: String) {
        held = videoId
        open[videoId]?.marked = true
    }

    @Synchronized
    fun release(videoId: String) {
        if (held != videoId) return
        held = null
        open[videoId]?.marked = false
    }

    /**
     * [interrupted]: page/server teardown; skip signal suppressed.
     *
     * @mirrors WatchSessionTracker: interruption, marked-watched, self-started criteria.
     */
    @Synchronized
    fun end(
        videoId: String,
        interrupted: Boolean = false,
    ): Job? {
        val session = open.remove(videoId) ?: return null
        val signal = watchSignalFor(session.maxPositionMs, session.durationMs)
        val lesson = engineSignalFor(signal, interrupted, session.marked)
        val result =
            WatchResult(
                maxPositionMs = session.maxPositionMs,
                durationMs = session.durationMs,
                watchedMs = session.watchedMs,
                teach = lesson != null && taught != videoId,
                alreadyCounted = counted == videoId,
                viewerChose = session.viewerChose,
            )
        if (lesson != null) taught = videoId
        val countsAsView =
            if (session.durationMs > 0) signal?.type == InteractionType.WATCHED else session.watchedMs >= LIVE_VIEW_MS
        if (countsAsView) counted = videoId
        val grading = scope.launch { session.grade(result) }
        session.timer?.cancel()
        return grading
    }

    @Synchronized
    fun endAll(): List<Job> = open.keys.toList().mapNotNull { end(it, interrupted = true) }
}
