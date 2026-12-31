package io.github.aedev.flow.data.local

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.di.bilibiliApi
import kotlinx.coroutines.CancellationException

// BackupRepository non-YouTube (Bilibili) support.

/** Imported video id: YouTube or Bilibili link. */
internal fun importedVideoId(url: String): String? = extractYouTubeVideoId(url) ?: BilibiliRef.Video.ofUrl(url)?.id

/** Imported channel id; blank if unresolved. */
internal fun importedChannelId(url: String?): String = url?.let(BilibiliRef.Uploader::ofLink)?.id ?: extractImportedChannelId(url)

/** Takeout channel link without a `UC` id: Bilibili space, else YouTube home. */
internal fun takeoutChannelUrl(channelId: String): String = BilibiliRef.Uploader.ofId(channelId.trim())?.url ?: "https://www.youtube.com/"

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
    )
}
