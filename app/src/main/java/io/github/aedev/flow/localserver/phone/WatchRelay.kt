package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.player.PlaybackResumePolicy
import kotlinx.coroutines.flow.first

/** Phone player's participant id; pages: view ids. */
internal const val PHONE_VIEW = "phone"

private const val HISTORY_VIEW = "history"
private const val LIMIT = 64

/** History row: resume position and write time. */
internal data class Saved(
    val positionMs: Long,
    val durationMs: Long,
    val atMs: Long,
)

/** Persistence behind the baton. */
internal interface WatchPositions {
    suspend fun saved(videoUrl: String): Saved?

    suspend fun updateWatchPosition(
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    )
}

/** Pickup position; [elsewhere]: moved by another participant since [atMs]. */
internal data class Pickup(
    val positionMs: Long,
    val elsewhere: Boolean,
    val atMs: Long,
)

/**
 * Per-video playback baton, last mover holds; phone player and page views alike.
 * History: persistence, unobserved moves.
 */
internal class WatchRelay(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Mark(
        val positionMs: Long,
        val durationMs: Long,
        val by: String,
        val atMs: Long,
    )

    private class Lru<V> : LinkedHashMap<String, V>(LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>): Boolean = size > LIMIT
    }

    private val batons = Lru<Mark>()

    // Last position per participant and video; outlives watch sessions (idle tabs).
    private val reported = Lru<Long>()

    // History rows seen; removal voids the baton.
    private val persisted = Lru<Boolean>()

    private var last = 0L

    /** Playback given up: final position takes the baton. */
    @Synchronized
    fun hand(
        view: String,
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    ) = take(LocalServerMedia.getVideoId(videoUrl), view, positionMs, durationMs)

    /**
     * Single gate; true: news. Restated position, unknown view closing: ignored (stale overwrite).
     * [keep]: news takes the baton.
     */
    @Synchronized
    fun move(
        view: String,
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
        closing: Boolean = false,
        keep: Boolean = true,
    ): Boolean {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        val before = reported.put("$view|$videoId", positionMs)
        val news = if (before == null) !closing else before != positionMs
        if (news && keep) take(videoId, view, positionMs, durationMs)
        return news
    }

    /** [move], persisted when news. */
    suspend fun report(
        history: WatchPositions,
        view: String,
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
        closing: Boolean,
        save: Boolean,
    ): Boolean {
        val news = move(view, videoUrl, positionMs, durationMs, closing, keep = save)
        if (news && save) history.updateWatchPosition(videoUrl, positionMs, durationMs)
        return news
    }

    /** Deliberate push (handoff to phone). */
    suspend fun push(
        history: WatchPositions,
        view: String,
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        synchronized(this) { take(LocalServerMedia.getVideoId(videoUrl), view, positionMs, durationMs) }
        history.updateWatchPosition(videoUrl, positionMs, durationMs)
    }

    /** [sinceMs]: asker's last [Pickup.atMs]; null: first look. */
    suspend fun pickUp(
        history: WatchPositions,
        view: String,
        videoUrl: String,
        sinceMs: Long?,
    ): Pickup {
        val videoId = LocalServerMedia.getVideoId(videoUrl)
        val saved = history.saved(videoUrl)
        return synchronized(this) {
            if (saved != null) {
                persisted[videoId] = true
            } else if (persisted.remove(videoId) != null) {
                batons.remove(videoId)
            }
            var mark = batons[videoId]
            // Moved unobserved: other device, server restart.
            if (saved != null && (mark == null || (saved.atMs > mark.atMs && saved.positionMs != mark.positionMs))) {
                mark = Mark(saved.positionMs, saved.durationMs, HISTORY_VIEW, saved.atMs)
                batons[videoId] = mark
            }
            if (mark == null) return@synchronized Pickup(0L, false, 0L)
            Pickup(
                PlaybackResumePolicy.resolveStartPosition(mark.positionMs, mark.durationMs, resumeAllowed = true),
                sinceMs != null && mark.by != view && mark.atMs > sinceMs,
                mark.atMs,
            )
        }
    }

    // Strictly increasing: same-tick ordering.
    private fun take(
        videoId: String,
        by: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        last = maxOf(now(), last + 1)
        batons[videoId] = Mark(positionMs, durationMs, by, last)
    }
}
