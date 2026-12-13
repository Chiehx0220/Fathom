package io.github.aedev.flow.ui.screens.home

import io.github.aedev.flow.data.model.Video

/** Filter-wide [HomeSearchPages]; forward new upstream methods. */
internal class MultiSourceSearchPages(
    private val pages: HomeSearchPages,
    private val feedSources: HomeFeedSources,
) {
    suspend fun firstPage(query: String): List<Video> = feedSources.searchDiscovery(query, pages::firstPage)

    suspend fun nextPageOfProductive(origins: Map<String, HomeCardOrigin>) = pages.nextPageOfProductive(origins)

    suspend fun nextPageOfAny() = pages.nextPageOfAny()

    suspend fun queryOf(videoId: String) = pages.queryOf(videoId)

    suspend fun forget(query: String) = pages.forget(query)

    suspend fun reset() = pages.reset()
}

internal fun HomeSearchPages.acrossSources(feedSources: HomeFeedSources) = MultiSourceSearchPages(this, feedSources)
