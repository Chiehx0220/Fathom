package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.player.PlaybackResumePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Closer than this: same place. */
private const val SAME_PLACE_MS = 2_000L

/** Yield wait cap: page gone offline. */
private const val YIELD_TIMEOUT_MS = 2_000L

internal val phoneSide = PhoneRelaySide(watchRelay, pageStage)

/** Phone as relay participant; all player turns. */
internal class PhoneRelaySide(
    private val relay: WatchRelay,
    private val pages: PageStage,
) {
    // Video id to last look at its baton; newer moves by others are news. Main thread.
    private val seen = HashMap<String, Long>()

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

    /** Page pickup: playing phone's live position takes the baton; [take]: [view] starts, phone yields. */
    suspend fun answerPage(
        url: String,
        view: String,
        take: Boolean,
    ) {
        val videoId = LocalServerMedia.getVideoId(url)
        if (take) pages.enter(view, videoId)
        if (!PhoneDeck.isPlaying(videoId)) return
        withContext(Dispatchers.Main) {
            // Pause before read: final position.
            if (take) PhoneDeck.pause()
            hand(url)
        }
    }

    /** After the baton. Stop: everyone paused on the video moves along. */
    suspend fun pageMoved(
        history: WatchPositions,
        report: WatchReport,
    ) {
        if (!report.stopped) return pages.enter(report.view, report.videoId)
        pages.leave(report.view)
        PushEvents.moved(report.videoUrl, report.view)
        // Paused copy left behind: its later saves restore the older position.
        if (!PhoneDeck.isPaused(report.videoId)) return
        withContext(Dispatchers.Main) {
            if (!PhoneDeck.isPaused(report.videoId)) return@withContext
            val pickup = catchUp(history, report.videoUrl, seen[report.videoId] ?: 0L) ?: return@withContext
            if (pickup.elsewhere && pickup.finished) PhoneDeck.park()
        }
    }

    /** Player follower, main thread. */
    suspend fun follow(history: WatchPositions) {
        var current: String? = null
        // Loaded before the server started.
        PhoneDeck.url()?.let { look(history, it, null) }
        PhoneDeck.playing().collectLatest { url ->
            current?.let { stopped(history, it) }
            current = url
            url?.let { started(history, it) }
        }
    }

    /** Position handed over (history saving off too); paused pages move along. */
    private suspend fun stopped(
        history: WatchPositions,
        url: String,
    ) {
        if (!PhoneDeck.loaded(LocalServerMedia.getVideoId(url))) return
        hand(url)
        look(history, url, null)
        PushEvents.moved(url, PHONE_VIEW)
    }

    /** Pages yield, phone catches up. */
    private suspend fun started(
        history: WatchPositions,
        url: String,
    ) {
        // End reached by a page, not here: replay.
        if (relay.isElsewhere(PHONE_VIEW, url) && atEnd()) PhoneDeck.seekTo(0L)
        // First play here: baton time before the yield.
        val since = seen[LocalServerMedia.getVideoId(url)] ?: look(history, url, null).atMs
        PushEvents.taken(url)
        pages.awaitYield(url, YIELD_TIMEOUT_MS)
        catchUp(history, url, since)
    }

    private fun atEnd(): Boolean {
        val positionMs = PhoneDeck.positionMs() ?: return false
        return PlaybackResumePolicy.shouldRestartCompletedPlayback(positionMs, PhoneDeck.durationMs())
    }

    private fun hand(url: String) {
        val positionMs = PhoneDeck.positionMs() ?: return
        if (PhoneDeck.durationMs() > 0) relay.move(PHONE_VIEW, url, positionMs, PhoneDeck.durationMs())
    }

    private suspend fun catchUp(
        history: WatchPositions,
        url: String,
        sinceMs: Long,
    ): Pickup? {
        val here = PhoneDeck.positionMs() ?: return null
        val pickup = look(history, url, sinceMs)
        if (pickup.elsewhere && pickup.positionMs > 0 && abs(pickup.positionMs - here) > SAME_PLACE_MS) {
            PhoneDeck.seekTo(pickup.positionMs)
        }
        return pickup
    }

    private suspend fun look(
        history: WatchPositions,
        url: String,
        sinceMs: Long?,
    ) = relay.pickUp(history, PHONE_VIEW, url, sinceMs).also { seen[LocalServerMedia.getVideoId(url)] = it.atMs }
}
