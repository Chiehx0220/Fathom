package io.github.aedev.flow.utils

/** Video id [parseYouTubeLink] finds in [url] (watch, Short, front-end link); null if none. */
fun youtubeVideoIdFromUrl(url: String): String? =
    when (val link = parseYouTubeLink(url)) {
        is YouTubeLink.Video -> link.id
        is YouTubeLink.Short -> link.id
        else -> null
    }
