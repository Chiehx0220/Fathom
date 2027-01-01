package io.github.aedev.flow.data.source

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BilibiliQueryTest {
    @Test
    fun `site name leaves the rest of the query`() {
        assertThat(bilibiliQuery("原神 B站")).isEqualTo("原神")
        assertThat(bilibiliQuery("b站原神 攻略")).isEqualTo("原神 攻略")
        assertThat(bilibiliQuery("Genshin  Bilibili  guide")).isEqualTo("Genshin guide")
        assertThat(bilibiliQuery("嗶哩嗶哩")).isEmpty()
        assertThat(bilibiliQuery("哔哩哔哩 直播")).isEqualTo("直播")
    }

    @Test
    fun `other queries are left alone`() {
        assertThat(bilibiliQuery("原神")).isNull()
        assertThat(bilibiliQuery("web站")).isNull()
        assertThat(bilibiliQuery("")).isNull()
    }
}
