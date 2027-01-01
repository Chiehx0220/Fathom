package io.github.aedev.flow.bilibili

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.fake.FakeBilibili
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

private const val URL = "https://api.bilibili.com/x/test"

class BilibiliRiskControlTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun session(
        status: Int,
        body: String,
    ) = BilibiliSession(
        OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                if (chain.request().url.toString() != URL) return@addInterceptor FakeBilibili().intercept(chain)
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(status)
                    .message("test")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build(),
    )

    private fun failureOf(
        status: Int,
        body: String,
    ) = runCatching { runBlocking { session(status, body).getJson<CodeOnly>(json, URL) { URL } } }.exceptionOrNull()

    @Test
    fun `status 412 and the risk control codes are a block`() {
        assertThat(failureOf(412, "<!DOCTYPE html>")).isInstanceOf(BilibiliBlockedException::class.java)
        assertThat(failureOf(200, """{"code":-352}""")).isInstanceOf(BilibiliBlockedException::class.java)
        assertThat(failureOf(200, """{"code":-412}""")).isInstanceOf(BilibiliBlockedException::class.java)
    }

    private val video = FakeBilibili().serve(FakeBilibili.VIEW, "view.json").serve(FakeBilibili.PLAYURL, "playurl.json")

    @Test
    fun `a refused playback is asked again as a new visitor`() {
        video.serveOnce(FakeBilibili.VIEW, "blocked.html").serveOnce(FakeBilibili.PLAYURL, "playurl_captcha.json")

        val playback = runBlocking { video.api().playback("BV1GJ411x7h7") }

        assertThat(playback.videoFormats).isNotEmpty()
        assertThat(video.count(FakeBilibili.VIEW)).isEqualTo(2)
        assertThat(video.count(FakeBilibili.PLAYURL)).isEqualTo(2)
    }

    @Test
    fun `requests refused together renew the identity once`() {
        val session = FakeBilibili().session()
        val refusals = AtomicInteger()
        runBlocking {
            val together = CompletableDeferred<Unit>()
            List(5) {
                async {
                    var first = true
                    session.guarded {
                        if (!first) return@guarded
                        first = false
                        if (refusals.incrementAndGet() == 5) together.complete(Unit)
                        together.await()
                        throw BilibiliBlockedException("test")
                    }
                }
            }.awaitAll()
        }

        assertThat(session.identity).isEqualTo(1)
    }

    @Test
    fun `the retry asks with a newly built address`() {
        val fake = FakeBilibili().serve(FakeBilibili.CARD, "card.json").serveOnce(FakeBilibili.CARD, "risk_352.json")
        var built = 0
        runBlocking { fake.session().getJson<CodeOnly>(json, URL) { "https://${FakeBilibili.CARD}?n=${++built}" } }

        assertThat(
            fake.requests.filter {
                it.startsWith(FakeBilibili.CARD)
            },
        ).containsExactly("${FakeBilibili.CARD}?n=1", "${FakeBilibili.CARD}?n=2").inOrder()
    }

    @Test
    fun `other answers reach the caller`() {
        assertThat(failureOf(200, """{"code":-404}""")).isNull()
        assertThat(failureOf(500, "")).isNotInstanceOf(BilibiliBlockedException::class.java)
    }
}
