package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.player.PlaybackResumePolicy
import kotlinx.coroutines.flow.first

/** Relay participant id of the phone's player; pages use their own view ids. */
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

/** Where a participant picks up; [elsewhere]: another one moved past [atMs] the asker knew. */
internal data class Pickup(
    val positionMs: Long,
    val elsewhere: Boolean,
    val atMs: Long,
)

/**
 * Playback baton per video, held by whoever moved last: the phone's player and every page view are
 * participants under one rule. History persists it and covers what moved while unobserved.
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

    // Last position per participant and video; outlives watch sessions: idle tabs report hours later.
    private val reported = Lru<Long>()

    // Videos whose history row has been seen: its removal voids the baton.
    private val persisted = Lru<Boolean>()

    private var last = 0L

    /** A participant giving up playback: its final position takes the baton. */
    @Synchronized
    fun hand(
        view: String,
        videoUrl: String,
        positionMs: Long,
        durationMs: Long,
    ) = take(LocalServerMedia.getVideoId(videoUrl), view, positionMs, durationMs)

    /**
     * Single gate, true when news: a participant restating its position, or an unknown one closing,
     * is not (it would overwrite newer progress). [keep]: the news takes the baton.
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

    /** Position pushed on purpose (handoff to the phone). */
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

    /** [sinceMs]: [Pickup.atMs] the asker last got; null: first look. */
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

    // Strictly increasing: order survives one clock tick.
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
