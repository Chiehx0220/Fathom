package io.github.aedev.flow.bilibili

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.Locale

/** Subtitle addresses answer WebVTT instead of Bilibili's JSON; other requests untouched. */
object BilibiliSubtitleText : Interceptor {
    private val json = Json { ignoreUnknownKeys = true }
    private val vtt = "text/vtt; charset=utf-8".toMediaType()
    private val blankLines = Regex("\\s*\\n\\s*")

    fun handles(url: String): Boolean = url.toHttpUrlOrNull()?.let(::handles) == true

    private fun handles(url: HttpUrl): Boolean =
        url.host.endsWith(".hdslb.com") &&
            (url.encodedPath.startsWith("/bfs/subtitle/") || url.encodedPath.startsWith("/bfs/ai_subtitle/"))

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful || !handles(chain.request().url)) return response
        val text = response.use { toWebVtt(it.body.string()) }
        return response
            .newBuilder()
            .removeHeader("Content-Length")
            .header("Content-Type", vtt.toString())
            .body(text.toResponseBody(vtt))
            .build()
    }

    internal fun toWebVtt(body: String): String {
        val lines =
            try {
                json.decodeFromString<Document>(body).body
            } catch (e: SerializationException) {
                throw IOException("Unreadable Bilibili subtitle", e)
            }
        return lines
            .filter { it.to > it.from && it.content.isNotBlank() }
            .joinToString(separator = "", prefix = "WEBVTT\n\n") { "${time(it.from)} --> ${time(it.to)}\n${text(it.content)}\n\n" }
    }

    /** One cue: markup escaped, blank lines (cue separators) dropped. */
    private fun text(content: String): String =
        content
            .trim()
            .replace(blankLines, "\n")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun time(seconds: Double): String {
        val millis = Math.round(seconds * 1000)
        return String.format(
            Locale.ROOT,
            "%02d:%02d:%02d.%03d",
            millis / 3_600_000,
            millis / 60_000 % 60,
            millis / 1000 % 60,
            millis % 1000,
        )
    }

    @Serializable
    private data class Document(
        val body: List<Line>,
    )

    @Serializable
    private data class Line(
        val from: Double,
        val to: Double,
        val content: String = "",
    )
}
