package io.github.aedev.flow.localserver.media

import io.github.aedev.flow.localserver.api.webKey
import io.github.aedev.flow.localserver.http.Access
import io.github.aedev.flow.localserver.http.Query
import io.github.aedev.flow.localserver.http.Reply
import io.github.aedev.flow.localserver.http.RequestContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun RequestContext.handleSubtitlesProxy(
    reply: Reply,
    params: Query,
) {
    val serviceId = getServiceId(params)
    val track = params.required("track")
    val target =
        source
            .of(serviceId)
            .streamInfo(params.required("id"))
            .subtitles
            .firstOrNull { it.webKey == track }
    if (target == null) {
        reply.send(404, "Subtitles not found", "text/plain; charset=UTF-8")
        return
    }
    val text = withContext(Dispatchers.IO) { phone.graph.captionTextFetcher().fetch(target.url) }
    if (text == null) {
        reply.send(502, "Subtitles unavailable", "text/plain; charset=UTF-8")
        return
    }
    reply.sendBytes(
        200,
        text.withoutCueSettings().toByteArray(Charsets.UTF_8),
        "text/vtt; charset=UTF-8",
        mapOf("Access-Control-Allow-Origin" to "*"),
    )
}

/** Cue settings stripped ("align:start position:0%" pins left); default centred. */
private fun String.withoutCueSettings(): String = replace(Regex("""^(\S+ --> \S+)[ \t]+\S.*$""", RegexOption.MULTILINE), "$1")
