package io.github.aedev.flow.data.local

import android.content.Context
import io.github.aedev.flow.bilibili.BILIBILI_SERVICE_ID
import io.github.aedev.flow.data.model.isYouTubeServiceId
import io.github.aedev.flow.di.bilibiliApi
import io.github.aedev.flow.localserver.videoIdToUrl
import io.github.aedev.flow.utils.resolveNonYouTubeChannelId
import io.github.aedev.flow.utils.resolveNonYouTubeChannelUrl
import io.github.aedev.flow.utils.resolveNonYouTubeStreamId
import kotlinx.coroutines.CancellationException

// BackupRepository non-YouTube (Bilibili) support via service link handlers.

/** Imported video id: [youtube] parser or service link handler. */
internal fun importedVideoId(
    url: String,
    serviceId: Int,
    youtube: (String) -> String?,
): String? = if (serviceId.isYouTubeServiceId) youtube(url) else nonYouTubeVideoId(url, serviceId)

/** Imported channel id; blank if unresolved. */
internal fun importedChannelId(
    url: String?,
    serviceId: Int,
    youtube: (String?) -> String,
): String =
    when {
        serviceId.isYouTubeServiceId -> youtube(url)
        url.isNullOrBlank() -> ""
        else -> resolveNonYouTubeChannelId(url, serviceId) { "" }
    }

/** Takeout channel link: YouTube `UC` id or service-specific. */
internal fun takeoutChannelUrl(
    channelId: String,
    serviceId: Int,
    ucIdRegex: Regex,
): String =
    if (serviceId.isYouTubeServiceId) {
        ucIdRegex
            .find(channelId.trim())
            ?.value
            ?.let { "https://www.youtube.com/channel/$it" }
            ?: "https://www.youtube.com/"
    } else {
        nonYouTubeChannelUrlOrHome(channelId, serviceId)
    }

/** Takeout history watch link. */
internal fun takeoutVideoUrl(
    videoId: String,
    serviceId: Int,
): String = videoIdToUrl(videoId, serviceId)

/** Non-YouTube video id of [url]; null on service mismatch. */
internal fun nonYouTubeVideoId(
    url: String,
    serviceId: Int,
): String? = resolveNonYouTubeStreamId(url, serviceId) { "" }.ifEmpty { null }

/** Non-YouTube channel link; YouTube home fallback. */
internal fun nonYouTubeChannelUrlOrHome(
    channelId: String,
    serviceId: Int,
): String = resolveNonYouTubeChannelUrl(channelId, serviceId) { "" }.ifEmpty { "https://www.youtube.com/" }

/** NewPipe-export uploader: exported name, best-effort Bilibili avatar. */
internal suspend fun bilibiliSubscriptionFromNewPipe(
    context: Context,
    mid: Long,
    name: String,
): ChannelSubscription {
    val info =
        try {
            bilibiliApi(context).channelInfo(mid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    return ChannelSubscription(
        channelId = mid.toString(),
        channelName = name.ifBlank { info?.name.orEmpty() }.ifBlank { mid.toString() },
        channelThumbnail = info?.avatarUrl.orEmpty(),
        serviceId = BILIBILI_SERVICE_ID,
    )
}
