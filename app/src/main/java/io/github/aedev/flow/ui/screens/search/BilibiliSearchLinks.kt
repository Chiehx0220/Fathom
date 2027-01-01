package io.github.aedev.flow.ui.screens.search

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.local.ContentType
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.SearchFilter
import io.github.aedev.flow.data.local.setBilibiliEnabled
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.paging.BilibiliNativeSearch
import io.github.aedev.flow.data.source.bilibiliQuery
import io.github.aedev.flow.ui.BilibiliOffer
import io.github.aedev.flow.ui.components.search.SearchServiceSwitcher
import io.github.aedev.flow.ui.components.shared.rememberBilibiliEnabled
import kotlinx.coroutines.launch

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
                BilibiliOffer.linkOpened()
                onVideoClick(sharedBilibiliVideo(videoId, context.getString(R.string.shared_video)))
            } else {
                submit(raw, filters)
            }
        }
    }
}

/** Search bar YouTube/Bilibili switch, hidden while Bilibili is off; YouTube query naming Bilibili: [BilibiliSearchHint]. */
@Composable
internal fun SearchServiceRow(
    viewModel: SearchViewModel,
    state: SearchScreenState,
) {
    val serviceId by viewModel.service.id.collectAsState()
    if (rememberBilibiliEnabled()) {
        SearchServiceSwitcher(
            selectedServiceId = serviceId,
            onServiceSelected = {
                state.stopTyping()
                viewModel.searchOn(it)
            },
        )
    }
    val query = bilibiliQuery(state.query)
    if (query != null && serviceId != BILIBILI_SERVICE_ID) BilibiliSearchHint(viewModel, state, query)
}

/** Kind the service lacks: back to all results. */
internal fun SearchViewModel.searchOn(serviceId: Int) {
    service.set(serviceId)
    val filters = uiState.value.filters
    if (filters.contentType !in servedContentTypes(serviceId)) updateFilters(filters.copy(contentType = ContentType.ALL))
}

internal fun servedContentTypes(serviceId: Int): List<ContentType> =
    if (serviceId == BILIBILI_SERVICE_ID) BilibiliNativeSearch.CONTENT_TYPES else ContentType.entries

/** Turns Bilibili on and searches [query] there. */
@Composable
private fun BilibiliSearchHint(
    viewModel: SearchViewModel,
    state: SearchScreenState,
    query: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    AssistChip(
        onClick = {
            scope.launch {
                PlayerPreferences(context).setBilibiliEnabled(true)
                viewModel.searchOn(BILIBILI_SERVICE_ID)
                state.textFieldState.setTextAndPlaceCursorAtEnd(query)
                if (query.isEmpty()) return@launch
                state.onSubmit(query)
                viewModel.submit(query, viewModel.uiState.value.filters)
            }
        },
        label = { Text(stringResource(R.string.search_open_bilibili)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
