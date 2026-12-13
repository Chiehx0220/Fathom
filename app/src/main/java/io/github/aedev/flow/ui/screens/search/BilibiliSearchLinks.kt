package io.github.aedev.flow.ui.screens.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.aedev.flow.R
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.SearchFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.components.search.SearchServiceSwitcher

/** Pasted Bilibili/b23.tv video id, else null (YouTube: [parseYouTubeLink]). */
internal fun resolvePastedBilibiliVideoLink(url: String): String? {
    if (!url.startsWith("http")) return null
    return BilibiliRef.Video.ofUrl(url)?.id
}

internal fun sharedBilibiliVideo(
    videoId: String,
    title: String,
) = Video(
    id = videoId,
    title = title,
    channelName = title,
    channelId = "",
    thumbnailUrl = "",
    duration = 0,
    viewCount = 0L,
    uploadDate = "",
    serviceId = BILIBILI_SERVICE_ID,
)

/** Pasted Bilibili link: [onVideoClick], else [submit]. */
@Composable
internal fun rememberBilibiliLinkSubmitter(
    submit: (String, SearchFilter) -> Unit,
    onVideoClick: (Video) -> Unit,
): (String, SearchFilter) -> Unit {
    val context = LocalContext.current
    return remember(submit, onVideoClick, context) {
        { raw, filters ->
            val videoId = resolvePastedBilibiliVideoLink(raw.trim())
            if (videoId != null) {
                onVideoClick(sharedBilibiliVideo(videoId, context.getString(R.string.shared_video)))
            } else {
                submit(raw, filters)
            }
        }
    }
}

/** Search bar YouTube/Bilibili switch. */
@Composable
internal fun SearchServiceRow(
    viewModel: SearchViewModel,
    state: SearchScreenState,
) {
    val serviceId by viewModel.service.id.collectAsState()
    SearchServiceSwitcher(
        selectedServiceId = serviceId,
        onServiceSelected = {
            state.stopTyping()
            viewModel.service.set(it)
        },
    )
}
