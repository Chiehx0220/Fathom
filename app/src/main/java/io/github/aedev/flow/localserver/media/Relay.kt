package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.bilibili.BilibiliCdn
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

// Client-addressed URL relay: allowlists, redirect-checked fetch.

private const val MAX_REDIRECTS = 5

/** Image relay headers; null: refused. */
internal fun imageRelayHeaders(url: String): Map<String, String>? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    if (!parsed.isHttps) return null
    val host = parsed.host
    return when {
        host == "ytimg.com" || host.endsWith(".ytimg.com") || host == "dearrow-thumb.ajay.app" -> {
            emptyMap()
        }

        host == "hdslb.com" || host.endsWith(".hdslb.com") -> {
            mapOf(
                "Referer" to "https://www.bilibili.com/",
                "Origin" to "https://www.bilibili.com",
            )
        }

        else -> {
            null
        }
    }
}

/** Live master-playlist gateway origin. */
internal fun isLiveGateway(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    return parsed.scheme == "https" && parsed.host == "api.live.bilibili.com" && parsed.encodedPath.startsWith("/xlive/play-gateway/")
}

/** YouTube live HLS: googlevideo manifest and segment paths. */
internal fun isYouTubeLiveHls(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (parsed.scheme != "https" || !parsed.host.endsWith(".googlevideo.com")) return false
    return parsed.encodedPath.startsWith("/api/manifest/hls") || parsed.encodedPath.startsWith("/videoplayback")
}

/** Live relay headers; null: refused (no open proxy). */
internal fun liveRelayHeaders(url: String): Map<String, String>? =
    when {
        isYouTubeLiveHls(url) -> emptyMap()
        url.startsWith("https://") && (BilibiliCdn.isCdnUrl(url) || isLiveGateway(url)) -> BilibiliCdn.headers()
        else -> null
    }

/**
 * GET of [url] with [headersFor] applied to it and to every redirect target.
 * Null: a hop refused by [headersFor], or too many redirects.
 */
internal fun fetchAllowed(
    url: String,
    headersFor: (String) -> Map<String, String>?,
    client: OkHttpClient = LocalServerCaches.httpClient,
): Response? {
    // Manual redirects: per-hop allowlist.
    val manual =
        client
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    var target = url
    repeat(MAX_REDIRECTS + 1) {
        val headers = headersFor(target) ?: return null
        val request =
            Request
                .Builder()
                .url(target)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .build()
        val response = manual.newCall(request).execute()
        val location = response.header("Location")
        if (!response.isRedirect || location == null) return response
        response.close()
        target = request.url.resolve(location)?.toString() ?: return null
    }
    return null
}
