package io.github.aedev.flow.localserver.remote

import android.content.Context
import io.github.aedev.flow.localserver.ServerService
import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.utils.YouTubeLink
import io.github.aedev.flow.utils.parseYouTubeLink

internal const val SETTINGS_ROUTE = "settings"

/** Watch URL of video/short in [text]; else null. */
internal fun sharedVideoUrl(text: String?): String? =
    when (val link = text?.let(::parseYouTubeLink)) {
        is YouTubeLink.Video -> videoIdToUrl(link.id)
        is YouTubeLink.Short -> videoIdToUrl(link.id)
        else -> null
    }

/** True: delivered; else held. */
internal fun queueVideoForPage(url: String) = RemoteSession.sendOrHold("play_video:$url")

/** Settings switch equivalent. */
internal fun enableLocalServer(context: Context) = ServerService.start(context)

internal fun webAddress() = "http://${ServerService.getLocalIpAddress() ?: "127.0.0.1"}:${ServerService.port}"
