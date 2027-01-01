package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.content.Page
import io.github.aedev.flow.data.comments.CommentsPageResult
import io.github.aedev.flow.innertube.pages.VideoCommentSort
import io.github.aedev.flow.localserver.api.CommentCursor
import io.github.aedev.flow.localserver.api.PageToken
import io.github.aedev.flow.localserver.api.toDto
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

class ApiCommentsTest {
    private val replies = CommentCursor(CommentCursor.List.REPLIES, "tok")

    private fun cursorOf(token: String?) = PageToken.decode(token)?.let(CommentCursor::of)

    @Test
    fun `an author's channel link follows the service`() {
        assertThat(comment("c1").toDto(0).authorChannelId).isEqualTo("https://www.youtube.com/channel/UCcommenter")
        assertThat(comment("c1").copy(authorChannelId = "42").toDto(5).authorChannelId).isEqualTo("https://space.bilibili.com/42")
        assertThat(comment("c1").copy(authorChannelId = "").toDto(0).authorChannelId).isEmpty()
    }

    @Test
    fun `a blank avatar stays empty`() {
        assertThat(comment("c1").copy(authorThumbnail = "").toDto(0).authorThumbnail).isEmpty()
    }

    @Test
    fun `replies open from the comment's own continuation`() {
        assertThat(cursorOf(comment("c1").copy(continuationToken = "tok").toDto(0).continuationToken)).isEqualTo(replies)
        assertThat(comment("c1").copy(continuationToken = null).toDto(0).continuationToken).isNull()
    }

    @Test
    fun `a next page stays in its list`() {
        val page = CommentsPageResult(continuation = "a:b")

        fun next(cursor: CommentCursor) =
            cursorOf(
                page
                    .toDto(cursor, 0) { "" }
                    .nextPage
                    ?.jsonPrimitive
                    ?.content,
            )
        assertThat(next(CommentCursor.FIRST)).isEqualTo(CommentCursor(CommentCursor.List.MORE, "a:b"))
        assertThat(next(replies)).isEqualTo(CommentCursor(CommentCursor.List.REPLIES, "a:b"))
    }

    @Test
    fun `an untitled order takes the app's label`() {
        val sorts = listOf(VideoCommentSort("Beste", "t", selected = true), VideoCommentSort("", "n", selected = false))
        val orders = CommentsPageResult(sortOptions = sorts).toDto(CommentCursor.FIRST, 0) { "label" }.orders
        assertThat(orders?.map { it.title }).containsExactly("Beste", "label").inOrder()
        assertThat(cursorOf(orders?.last()?.first)).isEqualTo(CommentCursor(CommentCursor.List.SORTED, "n"))
    }

    @Test
    fun `another list's cursor is not a comment cursor`() {
        assertThat(CommentCursor.of(Page("https://www.youtube.com/youtubei"))).isNull()
        assertThat(CommentCursor.of(Page("2"))).isNull()
    }
}
