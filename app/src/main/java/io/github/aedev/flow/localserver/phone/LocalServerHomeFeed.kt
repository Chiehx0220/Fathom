package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import io.github.aedev.flow.data.model.Video as FlowVideo

/** Unranked, unpaginated trending kiosk. */
fun HistoryDbHelper.fetchTrendingItems(serviceId: Int): List<StreamInfoItem> =
    runBlocking {
        trendingVideos().map { it.toStreamInfoItem(serviceId) }
    }

/** YouTube Music trending chart for user region. */
private suspend fun HistoryDbHelper.trendingVideos(): List<FlowVideo> {
    val region = playerPreferences().trendingRegion.first()
    return YouTube
        .musicVideoChart(region)
        .getOrNull()
        ?.entries
        .orEmpty()
}
