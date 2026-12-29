package io.github.aedev.flow.localserver.remote

import io.github.aedev.flow.localserver.control.RemoteSession
import io.github.aedev.flow.localserver.phone.phoneSide
import java.util.Locale

private const val PLAY_VIDEO_AT = "play_video_at:"

/** Wire format `play_video_at:<seconds>:<url>`, seconds empty for live; receiver: remote.js handle(). */
internal fun playVideoAtCommand(
    url: String,
    positionMs: Long?,
) = PLAY_VIDEO_AT + positionMs?.let { String.format(Locale.US, "%.1f", it.coerceAtLeast(0L) / 1000.0) }.orEmpty() + ":" + url

/** Handoff to page at current position; phone pause. */
internal fun sendPhoneVideoToPage(): Boolean {
    val (url, positionMs) = phoneSide.giveAway() ?: return false
    RemoteSession.sendOrHold(playVideoAtCommand(url, positionMs))
    return true
}
