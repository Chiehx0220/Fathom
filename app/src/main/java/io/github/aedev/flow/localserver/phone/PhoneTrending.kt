package io.github.aedev.flow.localserver.phone

import io.github.aedev.flow.content.StreamInfoItem
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import kotlinx.coroutines.flow.first
import io.github.aedev.flow.data.model.Video as FlowVideo

/** Trending kiosk. */
internal class PhoneTrending(
    private val phone: PhoneData,
) {
    /** Unranked, unpaginated trending kiosk. */
    suspend fun fetchTrendingItems(serviceId: Int): List<StreamInfoItem> = trendingVideos().map { it.toStreamInfoItem(serviceId) }

    /** YouTube Music trending chart for user region. */
    private suspend fun trendingVideos(): List<FlowVideo> {
        val region = phone.playerPreferences().trendingRegion.first()
        return YouTube
            .musicVideoChart(region)
            .getOrNull()
            ?.entries
            .orEmpty()
    }
}
