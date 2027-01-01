package io.github.aedev.flow.localserver.remote

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aedev.flow.R
import io.github.aedev.flow.localserver.control.RemoteNext
import io.github.aedev.flow.localserver.control.RemoteState

/** Directions-page playback strip; body opens the playback page. */
@Composable
internal fun MiniPlayback(
    state: RemoteState,
    send: (String) -> Unit,
    onOpen: () -> Unit,
) = VideoStrip(
    thumbnail = state.thumbnail,
    headline = state.title.orEmpty(),
    detail =
        if (state.durationSec > 0.0) {
            formatTime(state.positionSec.toFloat()) + " / " + formatTime(state.durationSec.toFloat())
        } else {
            null
        },
    onClick = onOpen,
) {
    StripKey(if (state.paused) Icons.Default.PlayArrow else Icons.Default.Pause, R.string.remote_play_pause) { send("play_pause") }
    if (state.next != null) NextKey(send)
}

/** Following video with skip key. */
@Composable
internal fun UpNext(
    next: RemoteNext,
    send: (String) -> Unit,
) = VideoStrip(
    thumbnail = next.thumbnail,
    headline = next.title,
    overline = stringResource(R.string.autoplay_countdown_up_next),
) {
    NextKey(send)
}

@Composable
private fun VideoStrip(
    thumbnail: String?,
    headline: String,
    overline: String? = null,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    keys: @Composable RowScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 78.dp, height = 44.dp).clip(MaterialTheme.shapes.medium),
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                overline?.let { StripNote(it) }
                Text(headline, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                detail?.let { StripNote(it) }
            }
            keys()
        }
    }
}

@Composable
private fun StripNote(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)

@Composable
private fun NextKey(send: (String) -> Unit) = StripKey(Icons.Default.SkipNext, R.string.autoplay_countdown_next_video) { send("next") }

@Composable
private fun StripKey(
    icon: ImageVector,
    description: Int,
    onClick: () -> Unit,
) {
    val tick = rememberKeyTick()
    IconButton(onClick = {
        tick()
        onClick()
    }) {
        KeyIcon(icon, 28.dp, stringResource(description))
    }
}
