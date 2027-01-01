package io.github.aedev.flow.ui.components.library

import androidx.compose.runtime.Composable
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.localmedia.LocalMediaIds
import io.github.aedev.flow.ui.components.shared.rememberBilibiliEnabled
import io.github.aedev.flow.ui.components.shared.serviceDisplayName

/** Channel name with its platform in the user's own lists; Bilibili off: YouTube unmarked. Device files: none. */
@Composable
internal fun platformByline(
    videoId: String,
    channelName: String,
): String {
    val bilibili = BilibiliRef.isVideoId(videoId)
    if (LocalMediaIds.isLocal(videoId) || !(bilibili || rememberBilibiliEnabled())) return channelName
    val platform = serviceDisplayName(if (bilibili) BILIBILI_SERVICE_ID else ServiceIds.YOUTUBE)
    return if (channelName.isBlank()) platform else "$channelName · $platform"
}
