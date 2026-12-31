package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.localserver.phone.thumbnailUrl
import io.github.aedev.flow.localserver.source.toFlowVideo
import io.github.aedev.flow.localserver.source.toStreamInfoItem
import io.github.aedev.flow.player.stream.model.StreamType
import org.junit.Test

class VideoConversionRoundTripTest {
    private fun video(
        isLive: Boolean = false,
        isShort: Boolean = false,
    ) = Video(
        id = "dQw4w9WgXcQ",
        title = "Title",
        channelName = "Channel",
        channelId = "UCuAXFkgsw1L7xaCfnd5JJOw",
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
        duration = 213,
        viewCount = 42,
        uploadDate = "3 days ago",
        isLive = isLive,
        isShort = isShort,
    )

    @Test
    fun `live flag survives the web conversion`() {
        val item = video(isLive = true).toStreamInfoItem(0)

        assertThat(item.streamType).isEqualTo(StreamType.LIVE_STREAM)
        assertThat(item.toFlowVideo().isLive).isTrue()
    }

    @Test
    fun `ordinary video stays a video stream`() {
        assertThat(video().toStreamInfoItem(0).streamType).isEqualTo(StreamType.VIDEO_STREAM)
    }

    @Test
    fun `Shorts flag and identity fields round-trip`() {
        val back = video(isShort = true).toStreamInfoItem(0).toFlowVideo()

        assertThat(back.isShort).isTrue()
        assertThat(back.id).isEqualTo("dQw4w9WgXcQ")
        assertThat(back.channelId).isEqualTo("UCuAXFkgsw1L7xaCfnd5JJOw")
        assertThat(back.duration).isEqualTo(213)
        assertThat(back.serviceId).isEqualTo(0)
    }
}
