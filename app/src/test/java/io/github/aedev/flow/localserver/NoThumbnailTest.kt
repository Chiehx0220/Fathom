package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.content.Image
import io.github.aedev.flow.localserver.web.WebFormat
import org.junit.Test

class NoThumbnailTest {
    private fun image(url: String) = Image(url)

    @Test
    fun `a missing thumbnail is an empty url, not a stock image`() {
        assertThat(WebFormat.getThumbnailUrl(null as String?)).isEqualTo("")
        assertThat(WebFormat.getThumbnailUrl("  ")).isEqualTo("")
        assertThat(WebFormat.getThumbnailUrl(emptyList<Image>())).isEqualTo("")
        assertThat(WebFormat.hasThumbnail(null as String?)).isFalse()
        assertThat(WebFormat.hasThumbnail(emptyList<Image>())).isFalse()
    }

    @Test
    fun `a real thumbnail is kept, protocol-relative ones upgraded to https`() {
        assertThat(WebFormat.getThumbnailUrl("https://i.ytimg.com/vi/x/hq.jpg")).isEqualTo("https://i.ytimg.com/vi/x/hq.jpg")
        assertThat(WebFormat.getThumbnailUrl("//i0.hdslb.com/a.jpg")).isEqualTo("https://i0.hdslb.com/a.jpg")
        assertThat(WebFormat.hasThumbnail(listOf(image("https://i.ytimg.com/vi/x/hq.jpg")))).isTrue()
    }
}
