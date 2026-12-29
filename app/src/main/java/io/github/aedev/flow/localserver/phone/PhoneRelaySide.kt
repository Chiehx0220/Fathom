package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Closer than this: same place. */
private const val SAME_PLACE_MS = 5_000L

/** Yield wait cap: page gone offline. */
private const val YIELD_TIMEOUT_MS = 2_000L

internal val phoneSide = PhoneRelaySide(watchRelay, pageStage)

/** Phone as relay participant; all player turns. */
internal class PhoneRelaySide(
    private val relay: WatchRelay,
    private val pages: PageStage,
) {
    /** Incoming handoff: loaded video jumps; other videos: player route. */
    fun receive(
        videoId: String,
        positionMs: Long?,
        play: Boolean,
    ) {
        if (!PhoneDeck.loaded(videoId)) return
        positionMs?.let(PhoneDeck::seekTo)
        if (play) PhoneDeck.play()
    }

    /** Handoff notification tapped. */
    fun resume(videoId: String) {
        if (PhoneDeck.loaded(videoId)) PhoneDeck.play()
    }

    /** Send to page: url, position (null: live), player paused; null: nothing loaded. */
    fun giveAway(): Pair<String, Long?>? {
        val url = PhoneDeck.url() ?: return null
        val positionMs = PhoneDeck.positionMs()
        PhoneDeck.pause()
        return url to positionMs
    }

    /** Page pickup: playing phone's live position takes the baton; [take]: phone yields. */
    suspend fun answerPage(
        url: String,
        take: Boolean,
    ) {
        if (!PhoneDeck.isPlaying(LocalServerMedia.getVideoId(url))) return
        withContext(Dispatchers.Main) {
            // Pause before read: final position.
            if (take) PhoneDeck.pause()
            hand(url)
        }
    }

    /**
     * Player follower, main thread. Play: pages yield, phone catches up.
     * Pause: position handed over (history saving off too).
     */
    suspend fun follow(history: WatchPositions) {
        var current: String? = null
        // Per-video pickup time at last stop.
        val left = HashMap<String, Long>()
        // Loaded before the server started.
        PhoneDeck.url()?.let { left[it] = relay.pickUp(history, PHONE_VIEW, it, null).atMs }
        PhoneDeck.playing().collectLatest { url ->
            current?.let { stopped ->
                if (PhoneDeck.loaded(LocalServerMedia.getVideoId(stopped))) {
                    hand(stopped)
                    left[stopped] = relay.pickUp(history, PHONE_VIEW, stopped, null).atMs
                }
            }
            current = url
            if (url != null) {
                // First play here: baton time before the yield.
                val since = left[url] ?: relay.pickUp(history, PHONE_VIEW, url, null).atMs
                PushEvents.taken(url)
                pages.awaitYield(url, YIELD_TIMEOUT_MS)
                catchUp(history, url, since)
            }
        }
    }

    private fun hand(url: String) {
        val positionMs = PhoneDeck.positionMs() ?: return
        if (PhoneDeck.durationMs() > 0) relay.move(PHONE_VIEW, url, positionMs, PhoneDeck.durationMs())
    }

    private suspend fun catchUp(
        history: WatchPositions,
        url: String,
        sinceMs: Long?,
    ) {
        val here = PhoneDeck.positionMs() ?: return
        val pickup = relay.pickUp(history, PHONE_VIEW, url, sinceMs)
        if (pickup.elsewhere && pickup.positionMs > 0 && abs(pickup.positionMs - here) > SAME_PLACE_MS) {
            PhoneDeck.seekTo(pickup.positionMs)
        }
    }
}
