package io.github.aedev.flow.bilibili

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.ChannelSubscription
import io.github.aedev.flow.data.local.serviceId
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.serviceId
import org.junit.Test

/** Service derived from the id, so a caller cannot omit it. */
class DerivedServiceIdTest {
    private fun video(id: String) = Video(id, "t", "c", "ch", "", 60, 1, uploadDate = "1 day ago")

    @Test
    fun `a video takes its service from its id`() {
        assertThat(video("dQw4w9WgXcQ").serviceId).isEqualTo(0)
        assertThat(video("BV1xx411c7mD").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(video("BV1xx411c7mD?p=2").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
        assertThat(video("live:22908869").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
    }

    @Test
    fun `a channel id carries its service`() {
        assertThat(serviceIdOfChannel("UCuAXFkgsw1L7xaCfnd5JJOw")).isEqualTo(0)
        assertThat(serviceIdOfChannel("@handle")).isEqualTo(0)
        assertThat(serviceIdOfChannel("123456")).isEqualTo(BILIBILI_SERVICE_ID)
    }

    @Test
    fun `a subscription keeps resolving a numeric channel id to Bilibili`() {
        assertThat(ChannelSubscription("123456", "n", "").serviceId).isEqualTo(BILIBILI_SERVICE_ID)
    }
}
