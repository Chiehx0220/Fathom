package io.github.aedev.flow.ui.screens.player.dialogs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.components.shared.quickactions.sharedQuickActionsViewModel

// PlayerDialogsContainer hook: download via card-menu loader (no InnerTube state).
@Composable
internal fun BilibiliDownloadRedirect(
    video: Video,
    onDismiss: () -> Unit,
) {
    val quickActions = sharedQuickActionsViewModel()
    LaunchedEffect(video.id) {
        quickActions.requestDownload(video)
        onDismiss()
    }
}
