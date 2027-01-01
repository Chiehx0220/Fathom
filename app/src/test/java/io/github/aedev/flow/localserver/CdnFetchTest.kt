package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.media.fetchFromCdn
import io.github.aedev.flow.localserver.media.isCdnDenial
import io.github.aedev.flow.player.datasource.BilibiliMirrors
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Web relay over the player's Bilibili mirrors. */
class CdnFetchTest {
    private val primary = "https://upos-sz-mirrorcosov.bilivideo.com/v/1.m4s"
    private val backup = "https://upos-hz-mirrorakam.akamaized.net/v/1.m4s"
    private val asked = CopyOnWriteArrayList<String>()

    @After
    fun tearDown() = BilibiliMirrors.clearForTest()

    private fun fetch(
        url: String,
        status: (host: String) -> Int,
    ): Response {
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val host = chain.request().url.host
                    asked += "$host ${chain.request().header("Referer")} ${chain.request().header("Range")}"
                    val code = status(host)
                    if (code == 0) throw IOException("unreachable")
                    Response
                        .Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("test")
                        .body(host.toResponseBody())
                        .build()
                }.build()
        return fetchFromCdn(url, "key", "bytes=0-9", client)
    }

    @Test
    fun `a refused or unreachable address falls back to the mirror`() {
        BilibiliMirrors.register(primary, listOf(backup))
        for (failure in listOf(403, 0)) {
            BilibiliMirrors.groupFor(primary)!!.markWinner(primary)
            fetch(primary) { if (it in primary) failure else 206 }.use {
                assertThat(it.code).isEqualTo(206)
                assertThat(it.body.string()).isEqualTo("upos-hz-mirrorakam.akamaized.net")
            }
        }
        assertThat(asked).contains("upos-hz-mirrorakam.akamaized.net https://www.bilibili.com/ bytes=0-9")
    }

    @Test
    fun `all mirrors refusing is answered with the status`() {
        BilibiliMirrors.register(primary, listOf(backup))
        fetch(primary) { 403 }.use {
            assertThat(it.code).isEqualTo(403)
            assertThat(it.body.string()).isEmpty()
        }
        assertThat(asked).hasSize(2)
    }

    @Test
    fun `other hosts are asked once`() {
        assertThat(fetch("https://r1.googlevideo.com/videoplayback") { 403 }.code).isEqualTo(403)
        assertThat(asked).hasSize(1)
    }

    @Test
    fun `fresh addresses are worth a try after a refusal only`() {
        assertThat(isCdnDenial(primary, 403)).isTrue()
        assertThat(isCdnDenial("https://r1.googlevideo.com/videoplayback", 403)).isTrue()
        assertThat(isCdnDenial(primary, 206)).isFalse()
        assertThat(isCdnDenial(primary, 416)).isFalse()
        assertThat(isCdnDenial("https://example.com/v", 403)).isFalse()
    }
}
