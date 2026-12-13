package io.github.aedev.flow.ui.components.videoplayer.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.aedev.flow.R
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.supportsBulletComments
import io.github.aedev.flow.ui.components.shared.FlowSwitchRow
import io.github.aedev.flow.ui.components.shared.flowRowGroupShape
import io.github.aedev.flow.ui.screens.player.state.PlayerScreenState

/** Danmaku switch row; null without bullet comments. */
class DanmakuToggle(
    val enabled: Boolean,
    val onToggle: (Boolean) -> Unit,
)

internal fun DanmakuToggle?.rowCount(): Int = if (this == null) 0 else 1

@Composable
internal fun DanmakuToggle?.SettingRow(groupSize: Int) {
    if (this == null) return
    FlowSwitchRow(
        leadingIcon = Icons.Filled.ChatBubble,
        title = stringResource(R.string.player_settings_danmaku),
        checked = enabled,
        shape = flowRowGroupShape(0, groupSize),
        onCheckedChange = onToggle,
    )
}

fun PlayerScreenState.danmakuToggleFor(video: Video): DanmakuToggle? =
    if (video.supportsBulletComments) DanmakuToggle(danmakuEnabled) { danmakuEnabled = it } else null
