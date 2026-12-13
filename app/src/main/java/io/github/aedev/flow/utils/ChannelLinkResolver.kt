package io.github.aedev.flow.utils

import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.model.isBilibiliServiceId

/** Non-YouTube (Bilibili) ids/links; caller-supplied fallback. */
fun resolveNonYouTubeChannelId(
    url: String,
    serviceId: Int,
    fallback: () -> String,
): String = if (serviceId.isBilibiliServiceId) BilibiliRef.Uploader.ofLink(url)?.id ?: fallback() else fallback()

fun resolveNonYouTubeChannelUrl(
    channelId: String,
    serviceId: Int,
    fallback: () -> String,
): String = if (serviceId.isBilibiliServiceId) BilibiliRef.Uploader.ofId(channelId)?.url ?: fallback() else fallback()

/** Video id ("BV1xx?p=2") from link, else [fallback]. */
fun resolveNonYouTubeStreamId(
    url: String,
    serviceId: Int,
    fallback: () -> String,
): String {
    if (!serviceId.isBilibiliServiceId) return fallback()
    return BilibiliRef.Video.ofUrl(url)?.id ?: fallback()
}
