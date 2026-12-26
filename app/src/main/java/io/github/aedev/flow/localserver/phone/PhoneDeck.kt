package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.GlobalPlayerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The phone's player as a relay participant; sole localserver access to it. State reads are
 * thread-safe; player calls belong to the main thread.
 */
internal object PhoneDeck {
    private val player get() = EnhancedPlayerManager.getInstance()
    private val video get() = GlobalPlayerState.currentVideo.value

    fun loaded(videoId: String): Boolean = video?.id == videoId

    fun isPlaying(videoId: String): Boolean = loaded(videoId) && player.playerState.value.let { it.playWhenReady && !it.hasEnded }

    fun url(): String? = video?.let { videoIdToUrl(it.id, it.serviceId) }

    /** Url of the video meant to be playing, null when paused; buffering does not count. */
    fun playing(): Flow<String?> =
        combine(GlobalPlayerState.currentVideo, player.playerState) { current, state ->
            current?.takeIf { state.playWhenReady && !state.hasEnded }?.let { videoIdToUrl(it.id, it.serviceId) }
        }.distinctUntilChanged()

    fun positionMs(): Long = player.getCurrentPosition()

    fun durationMs(): Long = player.getDuration()

    fun play() = player.play()

    fun pause() {
        player.pause()
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)
}
