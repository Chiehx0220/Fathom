package io.github.aedev.flow.localserver

import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.bilibili.serviceIdOfVideo
import io.github.aedev.flow.content.ServiceIds
import io.github.aedev.flow.data.model.isBilibiliServiceId
import io.github.aedev.flow.data.model.isYouTubeServiceId
import io.github.aedev.flow.localserver.media.LocalServerMedia
import io.github.aedev.flow.localserver.source.LocalServerBilibili

// URL-keyed InfoItems and native bare ids (YouTube, Bilibili).

/** Channel id to URL: YouTube canonical, numeric to Bilibili space. */
fun channelIdToUrl(
    channelId: String,
    serviceId: Int = ServiceIds.YOUTUBE,
): String =
    if (serviceId.isBilibiliServiceId) {
        LocalServerBilibili.channelUrl(channelId)
    } else {
        "https://www.youtube.com/channel/$channelId"
    }

/** Channel URL to bare id; else null. */
fun channelUrlToId(url: String?): String? {
    if (url == null) return null
    var normalized = url.trim()
    if (normalized.contains("m.youtube.com")) {
        normalized = normalized.replace("m.youtube.com", "www.youtube.com")
    }
    if (normalized.endsWith("/")) normalized = normalized.dropLast(1)
    for (marker in listOf("/channel/", "/@", "/c/", "/user/")) {
        val idx = normalized.indexOf(marker)
        if (idx != -1) {
            val id = normalized.substring(idx + marker.length).substringBefore("?")
            if (id.isNotEmpty()) return if (marker == "/@") "@$id" else id
        }
    }
    return BilibiliRef.Uploader.ofLink(normalized)?.id
}

/** Bare id to URL (round-trippable). */
fun videoIdToUrl(
    videoId: String,
    serviceId: Int = ServiceIds.YOUTUBE,
): String {
    // Bare id or whole link (Bilibili `BV…?p=`, `live:`).
    val id = LocalServerMedia.getVideoId(videoId)
    val isYouTube = serviceIdOfVideo(id, serviceId).isYouTubeServiceId
    return if (isYouTube) "https://www.youtube.com/watch?v=$id" else LocalServerBilibili.videoUrl(id)
}

fun playlistIdToUrl(playlistId: String): String = "https://www.youtube.com/playlist?list=$playlistId"

/** Bare playlist id from URL. */
fun playlistUrlToId(url: String?): String? {
    if (url == null) return null
    val idx = url.indexOf("list=")
    if (idx == -1) return null
    return url.substring(idx + 5).substringBefore("&").takeIf { it.isNotEmpty() }
}
