package io.github.aedev.flow.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BackupNonYouTubeTest {
    @Test
    fun `an imported video link gives its id on either service`() {
        assertThat(importedVideoId("https://youtu.be/dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ")
        assertThat(importedVideoId("https://www.bilibili.com/video/BV1xx411c7mD?p=2")).isEqualTo("BV1xx411c7mD?p=2")
        assertThat(importedVideoId("https://example.com/watch")).isNull()
    }

    @Test
    fun `an imported channel link gives its id on either service, blank when it names none`() {
        assertThat(importedChannelId("https://youtube.com/channel/UC1")).isEqualTo("UC1")
        assertThat(importedChannelId("https://space.bilibili.com/12345")).isEqualTo("12345")
        assertThat(importedChannelId(null)).isEmpty()
    }

    @Test
    fun `a Takeout entry without a UC id links the Bilibili space or YouTube's home`() {
        assertThat(takeoutChannelUrl("12345")).isEqualTo("https://space.bilibili.com/12345")
        assertThat(takeoutChannelUrl("@handle")).isEqualTo("https://www.youtube.com/")
    }
}
