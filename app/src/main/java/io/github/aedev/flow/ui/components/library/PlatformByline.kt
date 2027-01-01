package io.github.aedev.flow.ui.components.library

import androidx.compose.runtime.Composable
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.localmedia.LocalMediaIds
import io.github.aedev.flow.ui.components.shared.isPlatformMarked
import io.github.aedev.flow.ui.components.shared.serviceDisplayName

/** Own-list byline: channel name, platform; device files: none. */
@Composable
internal fun platformByline(
    videoId: String,
    channelName: String,
): String {
    val serviceId = if (BilibiliRef.isVideoId(videoId)) BILIBILI_SERVICE_ID else ServiceIds.YOUTUBE
    if (LocalMediaIds.isLocal(videoId) || !isPlatformMarked(serviceId)) return channelName
    val platform = serviceDisplayName(serviceId)
    return if (channelName.isBlank()) platform else "$channelName · $platform"
}
