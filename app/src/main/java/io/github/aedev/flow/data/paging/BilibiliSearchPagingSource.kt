package io.github.aedev.flow.data.paging

import android.content.Context
import androidx.paging.PagingSource
import androidx.paging.PagingState
import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.data.local.SearchFilter
import io.github.aedev.flow.data.local.WatchState
import io.github.aedev.flow.data.model.DistinctKeyTracker
import io.github.aedev.flow.data.model.isYouTubeServiceId
import io.github.aedev.flow.data.recommendation.FeedExclusions
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** Bilibili search paging; null for YouTube, which keeps [SearchPagingSource]. */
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
        BilibiliSearchPagingSource(bilibiliApi(context), query, filter, watchedVideos, exclusions)
    }

/** @mirrors SearchPagingSource.loadPages: hidden and watched filters, de-duplication, paging limits. */
internal class BilibiliSearchPagingSource(
    private val api: BilibiliApi,
    private val query: String,
    private val filter: SearchFilter,
    private val watchedVideos: WatchedVideoLookup,
    private val exclusions: suspend () -> FeedExclusions,
    private val loadContext: CoroutineContext = PerformanceDispatcher.networkIO,
) : PagingSource<String, SearchResultItem>() {
    override fun getRefreshKey(state: PagingState<String, SearchResultItem>): String? = null

    private val loadedItemKeys = DistinctKeyTracker()
    private var emptyLoadsInARow = 0

    private val watchState =
        filter.watchState.takeIf { filter.contentType.supportsVideoFilters() } ?: WatchState.ANY

    override suspend fun load(params: LoadParams<String>): LoadResult<String, SearchResultItem> =
        withContext(loadContext) { loadPages(params) }

    private suspend fun loadPages(params: LoadParams<String>): LoadResult<String, SearchResultItem> =
        try {
            val hidden = exclusions()
            val results = mutableListOf<SearchResultItem>()
            var continuation = params.key
            var requests = 0
            do {
                val requested = continuation
                val page = BilibiliNativeSearch.load(api, query, filter, requested)
                requests++
                results +=
                    loadedItemKeys.filter(page.items.withoutHidden(hidden).watchFiltered()) { it.identityKey() }
                continuation = page.nextKey.takeUnless { it == requested }
            } while (watchState != WatchState.ANY &&
                results.size < MIN_FILTERED_PAGE &&
                continuation != null &&
                requests < MAX_REQUESTS_PER_LOAD
            )
            emptyLoadsInARow = if (results.isEmpty()) emptyLoadsInARow + 1 else 0
            LoadResult.Page(data = results, prevKey = null, nextKey = continuation.takeUnless { emptyLoadsInARow >= MAX_EMPTY_LOADS })
        } catch (e: Exception) {
            LoadResult.Error(e)
        }

    private suspend fun List<SearchResultItem>.watchFiltered(): List<SearchResultItem> {
        if (watchState == WatchState.ANY) return this
        return withWatchState(watchState, watchedVideos(videos()))
    }

    /** Native search lists videos and channels only. */
    private fun SearchResultItem.identityKey(): String =
        when (this) {
            is SearchResultItem.VideoResult -> "video:${video.id}"
            is SearchResultItem.ChannelResult -> "channel:${channel.id}"
            is SearchResultItem.PlaylistResult -> "playlist:${playlist.id}"
            is SearchResultItem.ShelfResult -> "shelf:${hashCode()}"
        }

    private companion object {
        const val MIN_FILTERED_PAGE = 6
        const val MAX_REQUESTS_PER_LOAD = 3
        const val MAX_EMPTY_LOADS = 2
    }
}
