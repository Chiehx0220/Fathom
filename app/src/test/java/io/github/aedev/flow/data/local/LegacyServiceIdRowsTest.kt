package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.local.entity.VideoEntity
import io.github.aedev.flow.data.local.entity.WatchHistoryEntity
import org.junit.Test

/** Rows stored before the service column (0): every persisted-to-domain mapping resolves the service from the id. */
class LegacyServiceIdRowsTest {
    private val bilibiliVideo = "BV1xx411c7mD?p=1"
    private val bilibiliChannel = "123456"
    private val youtubeVideo = "dQw4w9WgXcQ"

    private fun history(
        videoId: String,
        channelId: String,
    ) = WatchHistoryEntity(
        videoId = videoId,
        position = 0,
        duration = 0,
        timestamp = 0,
        title = "t",
        thumbnailUrl = "",
        channelName = "c",
        channelId = channelId,
        isMusic = false,
    )

    private fun video(id: String) =
        VideoEntity(
            id = id,
            title = "t",
            channelName = "c",
            channelId = "1",
            thumbnailUrl = "",
            duration = 0,
            viewCount = 0,
            uploadDate = "",
            description = "",
            channelThumbnailUrl = "",
        )

    @Test
    fun `history entry resolves from the video id`() {
        assertThat(history(bilibiliVideo, bilibiliChannel).toDomain().serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(history(youtubeVideo, "UCuAXFkgsw1L7xaCfnd5JJOw").toDomain().serviceId).isEqualTo(ServiceIds.YOUTUBE)
    }

    @Test
    fun `history video resolves from the video id`() {
        assertThat(history(bilibiliVideo, bilibiliChannel).toVideo().serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(history(youtubeVideo, "UCuAXFkgsw1L7xaCfnd5JJOw").toVideo().serviceId).isEqualTo(ServiceIds.YOUTUBE)
    }

    @Test
    fun `saved video round trip keeps the service resolved`() {
        val saved = VideoEntity.fromDomain(video(bilibiliVideo).toDomain())
        assertThat(saved.serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(saved.toDomain().serviceId).isEqualTo(BILIBILI_SERVICE_ID)
    }

    @Test
    fun `subscription record without the service suffix resolves from the channel id`() {
        val legacy = SubscriptionRecordCodec.encode(ChannelSubscription(bilibiliChannel, "n", ""))
        assertThat(SubscriptionRecordCodec.decode(legacy)?.serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        val youtube = SubscriptionRecordCodec.encode(ChannelSubscription("UCuAXFkgsw1L7xaCfnd5JJOw", "n", ""))
        assertThat(SubscriptionRecordCodec.decode(youtube)?.serviceId).isEqualTo(ServiceIds.YOUTUBE)
    }
}
