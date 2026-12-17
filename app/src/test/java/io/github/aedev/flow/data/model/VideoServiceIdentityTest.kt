package io.github.aedev.flow.data.model

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.content.ServiceIds
import org.junit.Test

class VideoServiceIdentityTest {
    private fun video(id: String) =
        Video(
            id = id,
            title = "t",
            channelName = "c",
            channelId = "1",
            thumbnailUrl = "",
            duration = 60,
            viewCount = 1,
            uploadDate = "",
        )

    @Test
    fun `a Bilibili video or live id is Bilibili`() {
        assertThat(video("BV1xx411c7mD").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(video("BV1xx411c7mD?p=2").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(video("live:12345").isYouTube).isFalse()
    }

    @Test
    fun `a YouTube id is YouTube`() {
        assertThat(video("dQw4w9WgXcQ").isYouTube).isTrue()
        assertThat(video("dQw4w9WgXcQ").serviceId).isEqualTo(ServiceIds.YOUTUBE)
    }

    @Test
    fun `a local media id has no shape of its own and is YouTube`() {
        assertThat(video("local:42").serviceId).isEqualTo(ServiceIds.YOUTUBE)
    }

    @Test
    fun `bullet comments follow the video service`() {
        assertThat(video("BV1xx411c7mD").supportsBulletComments).isTrue()
        assertThat(video("dQw4w9WgXcQ").supportsBulletComments).isFalse()
    }
}
