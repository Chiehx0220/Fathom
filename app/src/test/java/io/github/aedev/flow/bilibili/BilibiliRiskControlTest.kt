package io.github.aedev.flow.bilibili

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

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
    ) = runCatching { runBlocking { session(status, body).getJson<CodeOnly>(json, URL, emptyMap()) } }.exceptionOrNull()

    @Test
    fun `status 412 and the risk control codes are a block`() {
        assertThat(failureOf(412, "<!DOCTYPE html>")).isInstanceOf(BilibiliBlockedException::class.java)
        assertThat(failureOf(200, """{"code":-352}""")).isInstanceOf(BilibiliBlockedException::class.java)
        assertThat(failureOf(200, """{"code":-412}""")).isInstanceOf(BilibiliBlockedException::class.java)
    }

    @Test
    fun `other answers reach the caller`() {
        assertThat(failureOf(200, """{"code":-404}""")).isNull()
        assertThat(failureOf(500, "")).isNotInstanceOf(BilibiliBlockedException::class.java)
    }
}
