package io.github.aedev.flow.data.comments

import io.github.aedev.flow.bilibili.BilibiliApi
import io.github.aedev.flow.bilibili.BilibiliComment
import io.github.aedev.flow.bilibili.BilibiliCommentSort
import io.github.aedev.flow.bilibili.BilibiliRef
import io.github.aedev.flow.data.model.Comment
import io.github.aedev.flow.innertube.pages.VideoCommentSort
import io.github.aedev.flow.utils.formatYouTubeRelativeTime

/** Bilibili comments for [CommentsPager]; main list: "<sort>:<offset>", replies: page number. */
internal class BilibiliCommentSource(
    private val now: () -> Long = System::currentTimeMillis,
    apiProvider: () -> BilibiliApi,
) : CommentsSource {
    private val api by lazy(apiProvider)

    override suspend fun firstPage(
        videoId: String,
        sortToken: String?,
    ): CommentsPageResult {
        // Live room: no comments (chat via danmaku layer).
        if (BilibiliRef.Live.ofId(videoId) != null) return CommentsPageResult.DISABLED
        return nextPage(videoId, sortToken ?: SORT_OPTIONS.first().token).copy(sortOptions = SORT_OPTIONS)
    }

    override suspend fun nextPage(
        videoId: String,
        continuation: String,
    ): CommentsPageResult {
        val sort = BilibiliCommentSort.valueOf(continuation.substringBefore(':'))
        val page = api.comments(bvidOf(videoId), continuation.substringAfter(':'), sort)
        return CommentsPageResult(
            comments = page.comments.map { it.toComment() },
            continuation = page.nextOffset?.let { sort.cursor(it) },
        )
    }

    /** [continuation] "<comment id>:<page>" (reply API keyed by parent). */
    override suspend fun replies(
        videoId: String,
        continuation: String,
    ): CommentsPageResult {
        val commentId = continuation.substringBeforeLast(':')
        val page = api.commentReplies(bvidOf(videoId), commentId, continuation.substringAfterLast(':').toIntOrNull() ?: 1)
        return CommentsPageResult(
            comments = page.replies.map { it.toComment(hasReplies = false) },
            continuation = page.nextPage?.let { "$commentId:$it" },
        )
    }

    override suspend fun timed(
        videoId: String,
        sectionToken: String,
    ): CommentsPageResult = CommentsPageResult.EMPTY

    private fun bvidOf(videoId: String) = BilibiliRef.Video.parse(videoId).bvid

    private fun BilibiliComment.toComment(hasReplies: Boolean = true) =
        Comment(
            id = id,
            author = authorName,
            authorThumbnail = authorAvatarUrl,
            text = text,
            likeCount = likeCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            publishedTime = formatYouTubeRelativeTime(postedSec * 1000, now()),
            replyCount = replyCount,
            // First reply page token.
            continuationToken = if (hasReplies && replyCount > 0) "$id:1" else null,
            isPinned = isPinned,
            authorChannelId = authorMid.takeIf { it > 0 }?.toString().orEmpty(),
            isHearted = isLikedByUploader,
        )

    private companion object {
        fun BilibiliCommentSort.cursor(offset: String = "") = "$name:$offset"

        /** Menu order: Top, Newest; blank title: app label. */
        val SORT_OPTIONS =
            listOf(BilibiliCommentSort.HOT, BilibiliCommentSort.NEWEST).map { sort ->
                VideoCommentSort(title = "", token = sort.cursor(), selected = sort == BilibiliCommentSort.HOT)
            }
    }
}
