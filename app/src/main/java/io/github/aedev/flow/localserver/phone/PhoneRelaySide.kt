package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Closer than this: same place. */
private const val SAME_PLACE_MS = 5_000L

/** A page that dropped off the network never answers. */
private const val YIELD_TIMEOUT_MS = 2_000L

internal val phoneSide = PhoneRelaySide(watchRelay, pageStage)

/** The phone as a relay participant: all of its turns. */
internal class PhoneRelaySide(
    private val relay: WatchRelay,
    private val pages: PageStage,
) {
    /** Handoff sent here: the loaded video jumps (a new one opens through the player route). */
    fun receive(
        videoId: String,
        positionMs: Long?,
        play: Boolean,
    ) {
        if (positionMs == null || !PhoneDeck.loaded(videoId)) return
        PhoneDeck.seekTo(positionMs)
        if (play) PhoneDeck.play()
    }

    /** Handoff notification tapped. */
    fun resume(videoId: String) {
        if (PhoneDeck.loaded(videoId)) PhoneDeck.play()
    }

    /** Sent to a page: url and position, player paused; null when nothing is loaded. */
    fun giveAway(): Pair<String, Long>? {
        val url = PhoneDeck.url() ?: return null
        val positionMs = PhoneDeck.positionMs()
        PhoneDeck.pause()
        return url to positionMs
    }

    /**
     * A page asks where [url] stands (main thread inside): a playing phone holds the baton with its
     * live position; [take]: the page starts playing and the phone yields.
     */
    suspend fun answerPage(
        url: String,
        take: Boolean,
    ) {
        if (!PhoneDeck.isPlaying(LocalServerMedia.getVideoId(url))) return
        withContext(Dispatchers.Main) {
            // Pause first: the position read stays final.
            if (take) PhoneDeck.pause()
            hand(url)
        }
    }

    /**
     * Follows the phone's player, main thread: on play pages yield and it catches up; on pause it
     * hands over its position (also with history saving off).
     */
    suspend fun follow(history: WatchPositions) {
        var current: String? = null
        // Pickup time per video at which the phone last stopped.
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
                // Never stopped here: compare with the baton before the yield.
                val since = left[url] ?: relay.pickUp(history, PHONE_VIEW, url, null).atMs
                PushEvents.taken(url)
                pages.awaitYield(url, YIELD_TIMEOUT_MS)
                catchUp(history, url, since)
            }
        }
    }

    private fun hand(url: String) {
        if (PhoneDeck.durationMs() > 0) relay.move(PHONE_VIEW, url, PhoneDeck.positionMs(), PhoneDeck.durationMs())
    }

    private suspend fun catchUp(
        history: WatchPositions,
        url: String,
        sinceMs: Long?,
    ) {
        val pickup = relay.pickUp(history, PHONE_VIEW, url, sinceMs)
        if (pickup.elsewhere && pickup.positionMs > 0 && abs(pickup.positionMs - PhoneDeck.positionMs()) > SAME_PLACE_MS) {
            PhoneDeck.seekTo(pickup.positionMs)
        }
    }
}
