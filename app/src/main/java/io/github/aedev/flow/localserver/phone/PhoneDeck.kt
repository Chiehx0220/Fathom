package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.GlobalPlayerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Inside `PlaybackResumePolicy`'s finished range. */
private const val END_MARGIN_MS = 1_000L

/** Phone player adapter, sole localserver access. Reads: thread-safe; calls: main thread. */
internal object PhoneDeck {
    private val player get() = EnhancedPlayerManager.getInstance()
    private val video get() = GlobalPlayerState.currentVideo.value

    fun loaded(videoId: String): Boolean = video?.id == videoId

    fun isPlaying(videoId: String): Boolean = loaded(videoId) && player.playerState.value.let { it.playWhenReady && !it.hasEnded }

    fun isPaused(videoId: String): Boolean = loaded(videoId) && !isPlaying(videoId)

    fun url(): String? = video?.let { videoIdToUrl(it.id, it.serviceId) }

    /** Url of the video meant to be playing, null when paused; buffering does not count. */
    fun playing(): Flow<String?> =
        combine(GlobalPlayerState.currentVideo, player.playerState) { current, state ->
            current?.takeIf { state.playWhenReady && !state.hasEnded }?.let { videoIdToUrl(it.id, it.serviceId) }
        }.distinctUntilChanged()

    /** Null: live, no position to share with pages. */
    fun positionMs(): Long? = player.getCurrentPosition().takeUnless { video?.isLive == true || player.playerState.value.isLive }

    fun durationMs(): Long = player.getDuration()

    fun play() = player.play()

    /** Just short of the end: reads as watched, no autoplay; past any closing segment. */
    fun park() = player.skipToSegmentEnd((durationMs() - END_MARGIN_MS).coerceAtLeast(0L))

    fun pause() {
        player.pause()
    }

    /** Exact: keyframe snap lands seconds off. */
    fun seekTo(positionMs: Long) = player.seekTo(positionMs, exact = true)
}
