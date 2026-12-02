package io.github.aedev.flow.data.comments

import android.content.Context
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.di.bilibiliApi

/** Per-video comment source: [bilibili] for a Bilibili id, else [youTube]. */
internal class BilibiliRoutedCommentsSource(
    private val youTube: CommentsSource,
    private val bilibili: CommentsSource,
) : CommentsSource {
    private fun sourceFor(videoId: String) = if (BilibiliRef.isVideoId(videoId)) bilibili else youTube

    override suspend fun firstPage(
        videoId: String,
        sortToken: String?,
    ) = sourceFor(videoId).firstPage(videoId, sortToken)

    override suspend fun nextPage(
        videoId: String,
        continuation: String,
    ) = sourceFor(videoId).nextPage(videoId, continuation)

    override suspend fun replies(
        videoId: String,
        continuation: String,
    ) = sourceFor(videoId).replies(videoId, continuation)

    override suspend fun timed(
        videoId: String,
        sectionToken: String,
    ) = sourceFor(videoId).timed(videoId, sectionToken)
}

internal fun CommentsSource.orBilibili(context: Context): CommentsSource =
    BilibiliRoutedCommentsSource(youTube = this, bilibili = BilibiliCommentSource { bilibiliApi(context) })
