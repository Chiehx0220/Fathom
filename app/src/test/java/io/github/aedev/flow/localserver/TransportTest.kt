package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.aedev.flow.localserver.media.sameOriginImageUrl
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(application = HiltTestApplication::class)
@HiltAndroidTest
class TransportTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Test
    fun `large json is gzipped when asked`() =
        serverScenario {
            repeat(12) { client.get("/playlist_action?action=create&name=Playlist+number+$it+with+a+long+name") }
            val plain = client.get("/api/v1/playlists")
            val zipped = client.get("/api/v1/playlists") { header(HttpHeaders.AcceptEncoding, "gzip") }

            assertThat(plain.headers[HttpHeaders.ContentEncoding]).isNull()
            assertThat(plain.bodyAsText().length).isGreaterThan(512)
            assertThat(zipped.headers[HttpHeaders.ContentEncoding]).isEqualTo("gzip")
        }

    @Test
    fun `relay routes are sandboxed, the app shell is not`() =
        serverScenario {
            listOf("/image-proxy", "/hls", "/stream", "/hlsvod", "/subtitles", "/thumbnails").forEach { path ->
                val relayed = client.get(path)
                assertThat(relayed.headers["Content-Security-Policy"]).isEqualTo("sandbox")
                assertThat(relayed.headers["X-Content-Type-Options"]).isEqualTo("nosniff")
            }
            assertThat(client.get("/").headers["Content-Security-Policy"]).isNull()
        }

    @Test
    fun `look-alike image hosts are not proxied`() =
        serverScenario {
            listOf("https://evilhdslb.com/x.html", "https://hdslb.com.evil.example/x.html").forEach { url ->
                assertThat(sameOriginImageUrl(url)).isEqualTo(url)
                assertThat(client.get("/image-proxy?u=$url").status.value).isEqualTo(400)
            }
            assertThat(sameOriginImageUrl("https://i0.hdslb.com/a.jpg")).startsWith("/image-proxy?u=")
        }

    @Test
    fun `a small body is not compressed`() =
        serverScenario {
            val response = client.get("/api/v1/cast/stop") { header(HttpHeaders.AcceptEncoding, "gzip") }

            assertThat(response.headers[HttpHeaders.ContentEncoding]).isNull()
        }
}
