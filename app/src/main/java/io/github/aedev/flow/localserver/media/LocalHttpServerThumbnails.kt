package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.content.Frameset
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.Reply
import io.github.aedev.flow.localserver.http.RequestContext
import java.net.URLEncoder
import java.util.Locale

// Seek-bar preview WebVTT (`url#xywh=` cues) from storyboard sprites.

/** Preview storyboard: widest within tooltip width. */
internal fun List<Frameset>.bestForSeekBar(): Frameset? {
    val usable = filter { it.urls.isNotEmpty() && it.frameWidth > 0 && it.frameHeight > 0 && it.durationPerFrame > 0 }
    return usable.filter { it.frameWidth <= MAX_PREVIEW_WIDTH }.maxByOrNull { it.frameWidth }
        ?: usable.minByOrNull { it.frameWidth }
}

internal fun Frameset.toWebVtt(): String {
    val perSheet = framesPerPageX * framesPerPageY
    val vtt = StringBuilder("WEBVTT\n\n")
    for (frame in 0 until totalCount) {
        val sheet = frame / perSheet
        if (sheet >= urls.size) break
        val slot = frame % perSheet
        val x = (slot % framesPerPageX) * frameWidth
        val y = (slot / framesPerPageX) * frameHeight
        vtt
            .append(vttTime(startMs(frame)))
            .append(" --> ")
            .append(vttTime(if (frame + 1 < totalCount) startMs(frame + 1) else startMs(frame) + durationPerFrame))
            .append('\n')
            .append(
                IMAGE_ROUTE,
            ).append(
                URLEncoder.encode(urls[sheet], "UTF-8"),
            ).append("#xywh=")
            .append(x)
            .append(',')
            .append(y)
            .append(',')
            .append(frameWidth)
            .append(',')
            .append(frameHeight)
            .append("\n\n")
    }
    return vtt.toString()
}

private fun vttTime(millis: Long): String =
    String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", millis / 3600000, millis / 60000 % 60, millis / 1000 % 60, millis % 1000)

private const val MAX_PREVIEW_WIDTH = 320

// Image proxy: YouTube CORS, Bilibili Referer (403), DeArrow.
private const val IMAGE_ROUTE = "/image-proxy?u="

internal suspend fun RequestContext.handleThumbnailsProxy(
    reply: Reply,
    params: Query,
) {
    val serviceId = getServiceId(params)
    val mediaUrl = params.required("id")
    val frameset =
        source
            .of(serviceId)
            .streamInfo(mediaUrl)
            .previewFrames
            .bestForSeekBar()
    if (frameset == null) {
        reply.send(404, "No preview thumbnails.", "text/plain; charset=UTF-8")
        return
    }
    reply.send(200, frameset.toWebVtt(), "text/vtt; charset=UTF-8")
}

internal suspend fun RequestContext.handleImageProxy(
    reply: Reply,
    params: Query,
) {
    val url = params["u"]
    if (url == null || imageRelayHeaders(url) == null) {
        reply.send(400, "Not a proxiable image.", "text/plain; charset=UTF-8")
        return
    }
    val fetched = fetchAllowed(url, { hop -> imageRelayHeaders(hop)?.plus("User-Agent" to "Mozilla/5.0") })
    if (fetched == null) {
        reply.send(502, "Image unavailable.", "text/plain; charset=UTF-8")
        return
    }
    fetched.use { response ->
        val body = response.body.bytes()
        if (!response.isSuccessful) {
            reply.send(502, "Image unavailable.", "text/plain; charset=UTF-8")
            return
        }
        val contentType = response.header("Content-Type") ?: "image/jpeg"
        reply.sendBytes(200, body, contentType, mapOf("Cache-Control" to "public, max-age=21600"))
    }
}

/** Same-origin proxy URL for blocked hosts; others unchanged. */
internal fun sameOriginImageUrl(url: String): String =
    if (imageRelayHeaders(url) != null) IMAGE_ROUTE + URLEncoder.encode(url, "UTF-8") else url
