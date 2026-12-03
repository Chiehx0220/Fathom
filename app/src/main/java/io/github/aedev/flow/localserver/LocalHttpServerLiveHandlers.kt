package io.github.aedev.flow.localserver

import io.github.aedev.flow.bilibili.BilibiliCdn
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.URI
import java.net.URLEncoder

// Web live: HLS relay (CDN Referer), chat poll.

private const val PLAYLIST_TYPE = "application/vnd.apple.mpegurl"
private val URI_ATTRIBUTE = Regex("""URI="([^"]*)"""")

/** Relay path for [url]. */
internal fun hlsRelayPath(url: String): String = "/hls?u=" + URLEncoder.encode(url, "UTF-8")

/** Playlist URI relay rewrite against [base]; content-steering tag dropped (Referer-less steering server). */
internal fun rewriteHlsPlaylist(
    playlist: String,
    base: String,
): String {
    fun relay(reference: String) = hlsRelayPath(URI(base).resolve(reference).toString())
    return playlist
        .lineSequence()
        .filterNot { it.startsWith("#EXT-X-CONTENT-STEERING") }
        .joinToString("\n") { line ->
            when {
                line.isBlank() -> line
                line.startsWith("#") -> URI_ATTRIBUTE.replace(line) { "URI=\"" + relay(it.groupValues[1]) + "\"" }
                else -> relay(line.trim())
            }
        }
}

/** Live master-playlist origin, allowed alongside stream CDN hosts. */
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

/** Upstream headers for a relayable [url]; null: refused (no open proxy). */
internal fun liveRelayHeaders(url: String): Map<String, String>? =
    when {
        isYouTubeLiveHls(url) -> emptyMap()
        url.startsWith("https://") && (BilibiliCdn.isCdnUrl(url) || isLiveGateway(url)) -> BilibiliCdn.headers()
        else -> null
    }

/** Live HLS relay endpoint. */
internal fun RequestContext.handleHlsProxy(
    reply: Reply,
    params: Query,
) {
    val url = params["u"].orEmpty()
    val headers = liveRelayHeaders(url)
    if (headers == null) {
        reply.send(404, "Not a live stream address.", "text/plain; charset=UTF-8")
        return
    }
    relayHls(reply, url, headers)
}

/** [url] relay; playlist addresses rewritten. */
internal fun relayHls(
    reply: Reply,
    url: String,
    headers: Map<String, String> = emptyMap(),
) {
    val request =
        okhttp3.Request
            .Builder()
            .url(url)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()
    LocalServerCaches.httpClient.newCall(request).execute().use { response ->
        val body = response.body
        if (!response.isSuccessful) {
            reply.send(502, "The live server answered ${response.code}.", "text/plain; charset=UTF-8")
            return
        }
        val type = response.header("Content-Type").orEmpty()
        val isPlaylist = url.substringBefore('?').endsWith(".m3u8") || type.contains("mpegurl", ignoreCase = true)
        if (isPlaylist) {
            val text = rewriteHlsPlaylist(body.string(), response.request.url.toString())
            reply.sendBytes(
                200,
                text.toByteArray(Charsets.UTF_8),
                PLAYLIST_TYPE,
                mapOf("Cache-Control" to "no-store", "Access-Control-Allow-Origin" to "*"),
            )
        } else {
            reply.stream(
                200,
                type.ifEmpty { "video/mp4" },
                body.contentLength().takeIf { it >= 0 },
                mapOf("Access-Control-Allow-Origin" to "*"),
            ) { out ->
                try {
                    body.byteStream().copyTo(out)
                } catch (e: IOException) {
                    // Player abort (newer segment).
                }
            }
        }
    }
}

/** Room chat since last position; first poll: position only. */
internal fun RequestContext.handleLiveChat(params: Query): LiveChat {
    val roomId = params.long("room") ?: throw BadRequestException("Missing 'room' parameter")
    val (seq, items) = source.liveChat(roomId, params.long("since"))
    return LiveChat(seq, items)
}
