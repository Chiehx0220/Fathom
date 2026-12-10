package io.github.aedev.flow.data.paging

import android.content.Context
import androidx.paging.PagingSource
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.data.local.SearchFilter
import io.github.aedev.flow.data.model.DistinctKeyTracker
import io.github.aedev.flow.data.model.isYouTubeServiceId
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.innertube.pages.renderer.FeedItem
import io.github.aedev.flow.innertube.pages.search.SearchResultsPage
import io.github.aedev.flow.innertube.pages.search.SearchSection

/** Bilibili pages through [SearchPagingSource]; null for YouTube, which keeps its own loader. */
internal fun bilibiliSearchSource(
    context: Context,
    serviceId: Int,
    query: String,
    filter: SearchFilter,
    watchedVideos: WatchedVideoLookup,
    exclusions: suspend () -> FeedExclusions,
): PagingSource<String, SearchResultItem>? =
    if (serviceId.isYouTubeServiceId) {
        null
    } else {
        val api = bilibiliApi(context)
        SearchPagingSource(
            query = query,
            filter = filter,
            loadPage = { _, _, continuation -> BilibiliNativeSearch.load(api, query, filter, continuation).toResultsPage() },
            watchedVideos = watchedVideos,
            exclusions = exclusions,
        )
    }

/** Videos and channels only. */
internal fun BilibiliSearchPage.toResultsPage(): SearchResultsPage =
    SearchResultsPage(
        sections =
            items.mapNotNull { item ->
                when (item) {
                    is SearchResultItem.VideoResult -> FeedItem.VideoItem(item.video)
                    is SearchResultItem.ChannelResult -> FeedItem.RelatedChannelItem(item.channel)
                    else -> null
                }?.let(SearchSection::Result)
            },
        continuation = nextKey,
    )
