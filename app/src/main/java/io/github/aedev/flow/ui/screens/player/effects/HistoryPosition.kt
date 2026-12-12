package io.github.aedev.flow.ui.screens.player.effects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.ui.screens.player.VideoPlayerViewModel
import io.github.aedev.flow.ui.screens.player.state.VideoPlayerUiState

/**
 * History write position, player-sourced (screen position frozen below STARTED).
 * Null: stale composition, player on another video.
 */
internal fun historyPosition(
    videoId: String,
    playingId: String?,
    playerPositionMs: Long?,
    screenPositionMs: Long,
): Long? =
    when {
        playingId == null -> screenPositionMs
        playingId != videoId -> null
        else -> playerPositionMs?.coerceAtLeast(0L) ?: screenPositionMs
    }

/** [saveWatchProgress] at [historyPosition]; live: screen timeline. [playerOnly]: no write without a player position. */
internal fun saveFromPlayer(
    viewModel: VideoPlayerViewModel,
    video: Video,
    uiState: VideoPlayerUiState,
    position: Long,
    duration: Long,
    playerOnly: Boolean = false,
) {
    val manager = EnhancedPlayerManager.getInstance()
    val playerPosition = manager.getPlayer()?.takeIf { it.playbackState != Player.STATE_IDLE }?.currentPosition
    if (playerOnly && playerPosition == null) return
    val resolved =
        if (uiState.isCurrentLiveStream()) {
            position
        } else {
            historyPosition(
                videoId = video.id,
                playingId = manager.playerState.value.currentVideoId,
                playerPositionMs = playerPosition,
                screenPositionMs = position,
            )
        } ?: return
    saveWatchProgress(viewModel, video, uiState, resolved, duration)
}

/** Playing → paused edge of [key]. */
@Composable
internal fun PauseEdgeEffect(
    key: String,
    isPlaying: Boolean,
    onPause: () -> Unit,
) {
    var played by remember(key) { mutableStateOf(false) }
    val action by rememberUpdatedState(onPause)
    LaunchedEffect(key, isPlaying) {
        if (isPlaying) {
            played = true
        } else if (played) {
            action()
        }
    }
}
