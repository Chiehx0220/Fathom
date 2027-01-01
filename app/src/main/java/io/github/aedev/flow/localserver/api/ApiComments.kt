package io.github.aedev.flow.localserver.api

import io.github.aedev.flow.content.Page
import io.github.aedev.flow.data.comments.CommentsPageResult
import io.github.aedev.flow.data.comments.CommentsSource
import io.github.aedev.flow.data.model.Comment
import io.github.aedev.flow.localserver.channelIdToUrl
import io.github.aedev.flow.ui.components.shared.CommentSortFilter
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

/** Position in a comment section; wire: [Page] url "<list>:<native token>". */
internal data class CommentCursor(
    private val list: List,
    private val token: String = "",
) {
    enum class List { SORTED, MORE, REPLIES }

    val wire: String? get() = Page("$list:$token").token()

    suspend fun read(
        source: CommentsSource,
        videoId: String,
    ): CommentsPageResult =
        when (list) {
            List.SORTED -> source.firstPage(videoId, token.ifEmpty { null })
            List.MORE -> source.nextPage(videoId, token)
            List.REPLIES -> source.replies(videoId, token) ?: throw IOException("Replies unavailable")
        }

    /** Following page of the same list. */
    fun next(continuation: String) = CommentCursor(if (list == List.REPLIES) list else List.MORE, continuation)

    companion object {
        val FIRST = CommentCursor(List.SORTED)

        /** Null for another list's cursor. */
        fun of(page: Page): CommentCursor? {
            val (name, token) = page.url?.split(':', limit = 2)?.takeIf { it.size == 2 } ?: return null
            return List.entries.firstOrNull { it.name == name }?.let { CommentCursor(it, token) }
        }
    }
}

/** [label]: string resource lookup for untitled orders. */
internal fun CommentsPageResult.toDto(
    cursor: CommentCursor,
    serviceId: Int,
    label: (Int) -> String,
): CommentsDto {
    if (disabled) return CommentsDto(emptyList(), JsonNull, commentsDisabled = true)
    return CommentsDto(
        comments = comments.map { it.toDto(serviceId) },
        nextPage = continuation?.let { cursor.next(it).wire }?.let(::JsonPrimitive),
        commentsDisabled = false,
        orders =
            sortOptions
                .mapIndexed { index, sort ->
                    val filter = CommentSortFilter.entries.firstOrNull { it.menuIndex == index }
                    CommentOrderDto(
                        title = sort.title.ifBlank { filter?.let { label(it.labelRes) }.orEmpty() },
                        first = CommentCursor(CommentCursor.List.SORTED, sort.token).wire,
                        selected = sort.selected,
                    )
                }.ifEmpty { null },
    )
}

internal fun Comment.toDto(serviceId: Int) =
    CommentDto(
        id = id,
        author = author,
        authorThumbnail = avatarUrl(authorThumbnail),
        text = text,
        likeCount = likeCount,
        publishedTime = publishedTime,
        isPinned = isPinned,
        authorChannelId = authorChannelId.ifEmpty { null }?.let { channelIdToUrl(it, serviceId) }.orEmpty(),
        replyCount = replyCount,
        continuationToken = continuationToken?.let { CommentCursor(CommentCursor.List.REPLIES, it).wire },
    )
