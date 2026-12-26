package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.media.fetchAllowed
import io.github.aedev.flow.localserver.media.imageRelayHeaders
import io.github.aedev.flow.localserver.media.liveRelayHeaders
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

class RelayTest {
    private val requested = mutableListOf<String>()

    /** Stub client: [redirects] URL to `Location`, else 200. */
    private fun client(redirects: Map<String, String>) =
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val url = request.url.toString()
                requested += url
                val location = redirects[url]
                Response
                    .Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (location == null) 200 else 302)
                    .message("canned")
                    .apply { if (location != null) header("Location", location) }
                    .body("".toResponseBody())
                    .build()
            }.build()

    private val start = "https://i0.hdslb.com/a.jpg"

    @Test
    fun `a redirect to an allowed host is followed with its own headers`() {
        val next = "https://i.ytimg.com/b.jpg"

        val response = fetchAllowed(start, ::imageRelayHeaders, client(mapOf(start to next)))

        assertThat(response?.code).isEqualTo(200)
        assertThat(requested).containsExactly(start, next).inOrder()
        assertThat(response?.request?.header("Referer")).isNull()
    }

    @Test
    fun `a redirect to any other address is refused before it is requested`() {
        listOf("https://evil.example/x", "http://i0.hdslb.com/x", "https://192.168.1.1/admin").forEach { target ->
            requested.clear()

            assertThat(fetchAllowed(start, ::imageRelayHeaders, client(mapOf(start to target)))).isNull()
            assertThat(requested).containsExactly(start)
        }
    }

    @Test
    fun `a relative redirect stays on the host`() {
        val response = fetchAllowed(start, ::imageRelayHeaders, client(mapOf(start to "/b.jpg")))

        assertThat(response?.request?.url.toString()).isEqualTo("https://i0.hdslb.com/b.jpg")
    }

    @Test
    fun `a redirect loop ends`() {
        assertThat(fetchAllowed(start, ::imageRelayHeaders, client(mapOf(start to start)))).isNull()
        assertThat(requested).hasSize(6)
    }

    @Test
    fun `a refused address is never requested`() {
        assertThat(fetchAllowed("https://evil.example/x", ::liveRelayHeaders, client(emptyMap()))).isNull()
        assertThat(requested).isEmpty()
    }
}
