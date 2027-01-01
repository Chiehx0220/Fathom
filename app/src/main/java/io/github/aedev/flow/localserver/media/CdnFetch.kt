package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.bilibili.BilibiliCdn
import io.github.aedev.flow.innertube.models.YouTubeClient
import io.github.aedev.flow.localserver.serverLog
import io.github.aedev.flow.localserver.source.LocalServerBilibiliStreams
import io.github.aedev.flow.localserver.source.LocalServerYouTubeStreams
import io.github.aedev.flow.player.datasource.BilibiliHttpSupport
import io.github.aedev.flow.player.datasource.BilibiliMirrors
import io.github.aedev.flow.player.datasource.GoogleVideoRequestPolicy
import io.github.aedev.flow.player.error.StreamDenialClassifier
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import java.io.IOException

private const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
private const val GOOGLE_VIDEO = "googlevideo.com"

internal fun repCacheKey(
    serviceId: Int,
    mediaUrl: String,
    repId: String,
) = "${serviceId}_${mediaUrl}_rep_$repId"

/** Stream bytes; Bilibili: first mirror to answer, as in the player. */
internal fun fetchFromCdn(
    directUrl: String,
    cacheKey: String,
    rangeHeader: String?,
    client: OkHttpClient = LocalServerCaches.httpClient,
): Response {
    if (rangeHeader != null) serverLog("Forwarding Range to CDN: $rangeHeader")
    if (!BilibiliCdn.isCdnUrl(directUrl)) return fetchOne(directUrl, cacheKey, rangeHeader, client)
    return try {
        BilibiliHttpSupport
            .openFastest(
                url = directUrl,
                open = { mirror ->
                    val response = fetchOne(mirror, cacheKey, rangeHeader, client)
                    if (!response.isSuccessful) throw RefusedByMirror(response.withoutBody())
                    response
                },
                close = Response::close,
            ).value
            .measured()
    } catch (e: RefusedByMirror) {
        e.response
    }
}

/** Every mirror refused: status of the first. */
private class RefusedByMirror(
    val response: Response,
) : IOException("HTTP ${response.code}")

private fun Response.withoutBody(): Response {
    close()
    return newBuilder().removeHeader("Content-Length").body(ByteArray(0).toResponseBody()).build()
}

private fun Response.measured(): Response {
    val transfer = BilibiliMirrors.Transfer(request.url.toString())
    val source =
        object : ForwardingSource(body.source()) {
            override fun read(
                sink: Buffer,
                byteCount: Long,
            ): Long = transfer.read { super.read(sink, byteCount) }

            override fun close() {
                transfer.finish()
                super.close()
            }
        }
    return newBuilder().body(source.buffer().asResponseBody(body.contentType(), body.contentLength())).build()
}

private fun fetchOne(
    directUrl: String,
    cacheKey: String,
    rangeHeader: String?,
    client: OkHttpClient,
): Response {
    val request =
        Request
            .Builder()
            .url(directUrl)
            .header("User-Agent", cdnUserAgent(directUrl, cacheKey))
    if (GOOGLE_VIDEO in directUrl) {
        StreamDenialClassifier.clientOf(directUrl)?.let { client ->
            GoogleVideoRequestPolicy.headers(client).forEach { (name, value) -> request.header(name, value) }
        }
    }
    if (BilibiliCdn.isCdnUrl(directUrl) || "bilibili.com" in directUrl) {
        BilibiliCdn.headers().forEach { (name, value) -> request.header(name, value) }
    }
    if (rangeHeader != null) request.header("Range", rangeHeader)
    return client.newCall(request.build()).execute()
}

/** Refusal that fresh addresses may cure; an unsatisfiable range is an answer. */
internal fun isCdnDenial(
    directUrl: String,
    status: Int,
): Boolean = status !in 200..299 && (GOOGLE_VIDEO in directUrl || (status != 416 && BilibiliCdn.isCdnUrl(directUrl)))

/** Refusal without replacement: web client demoted to TV_TIZEN, video caches dropped, re-extraction on retry. */
internal fun dropAfterDenial(
    directUrl: String,
    cacheKey: String,
    mediaUrl: String,
    videoId: String?,
) {
    val client = StreamDenialClassifier.clientOf(directUrl)
    serverLog("CDN denial kind=${StreamDenialClassifier.classify(directUrl)} client=$client url=$directUrl")
    videoId?.let {
        if (client?.uppercase() in LocalServerYouTubeStreams.WEB_CLIENTS) {
            LocalServerYouTubeStreams.markWalled(it)
        } else {
            LocalServerYouTubeStreams.invalidate(it)
        }
    }
    if (BilibiliCdn.isCdnUrl(directUrl)) LocalServerBilibiliStreams.invalidate(mediaUrl, directUrl)
    LocalServerCaches.streamUrlCache.remove(cacheKey)
    LocalServerCaches.streamUaCache.remove(cacheKey)
}

/** [directUrl] User-Agent: exact minting client. */
private fun cdnUserAgent(
    directUrl: String,
    cacheKey: String,
): String {
    if (GOOGLE_VIDEO !in directUrl) return DEFAULT_USER_AGENT
    return GoogleVideoRequestPolicy.userAgent(
        StreamDenialClassifier.clientOf(directUrl),
        cachedOrGuessedUserAgent(directUrl, cacheKey),
    )
}

private fun cachedOrGuessedUserAgent(
    directUrl: String,
    cacheKey: String,
): String {
    LocalServerCaches.streamUaCache.get(cacheKey)?.let { return it }
    // Cache miss: User-Agent inferred from URL client marker.
    return try {
        when {
            "c=IOS" in directUrl || "c=ios" in directUrl -> YouTubeClient.IOS.userAgent
            "c=VISIONOS" in directUrl || "c=visionos" in directUrl -> YouTubeClient.VISIONOS.userAgent
            else -> YouTubeClient.ANDROID.userAgent
        }
    } catch (e: Exception) {
        DEFAULT_USER_AGENT
    }
}
