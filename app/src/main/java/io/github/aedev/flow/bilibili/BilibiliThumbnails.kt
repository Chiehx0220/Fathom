package io.github.aedev.flow.bilibili

import io.github.aedev.flow.data.local.ThumbnailQuality
import io.github.aedev.flow.data.localmedia.LocalMediaIds

// hdslb.com on-demand resize ("<cover>@320w.webp"): thumbnail quality tiers.

internal fun resizedImage(
    url: String,
    width: Int,
): String = "$url@${width}w.webp"

/** No `i.ytimg.com` thumbnail: device file or Bilibili video. */
fun hasNoYoutubeThumbnail(id: String): Boolean = LocalMediaIds.isLocal(id) || BilibiliRef.isVideoId(id)

private val RESIZABLE_COVER = Regex("""^https?://[^/@]+\.hdslb\.com/bfs/[^@]+$""", RegexOption.IGNORE_CASE)

/** Resize candidates for [quality], original last; null if not resizable. HIGH: original; OFF: none. */
fun bilibiliThumbnailCandidates(
    url: String,
    quality: ThumbnailQuality,
    portrait: Boolean,
): List<String>? {
    if (!RESIZABLE_COVER.matches(url)) return null
    val width =
        when (quality) {
            ThumbnailQuality.HIGH -> return listOf(url)
            ThumbnailQuality.MEDIUM -> MEDIUM_WIDTH
            ThumbnailQuality.LOW -> if (portrait) PORTRAIT_LOW_WIDTH else LOW_WIDTH
            ThumbnailQuality.OFF -> return null
        }
    return listOf(resizedImage(url, width), url)
}

private const val MEDIUM_WIDTH = 672
private const val PORTRAIT_LOW_WIDTH = 480
private const val LOW_WIDTH = 320
