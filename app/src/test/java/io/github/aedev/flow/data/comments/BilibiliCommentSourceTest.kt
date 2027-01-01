package io.github.aedev.flow.data.comments

import android.app.Application
import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.bilibili.fake.FakeBilibili
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val VIDEO = "BV1xx411c7mD"

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BilibiliCommentSourceTest {
    private val fake = FakeBilibili().serve(FakeBilibili.COMMENTS, "comments.json")
    private val source = BilibiliCommentSource { fake.api() }

    private fun modes() =
        fake.requests
            .filter { it.startsWith(FakeBilibili.COMMENTS) }
            .map { it.substringAfter("mode=").substringBefore('&') }

    @Test
    fun `the first page is hot and offers top then newest`() =
        runBlocking<Unit> {
            val page = source.firstPage(VIDEO, sortToken = null)
            assertThat(page.comments).isNotEmpty()
            assertThat(page.sortOptions.map { it.selected }).containsExactly(true, false).inOrder()
            assertThat(page.sortOptions.map { it.title }.toSet()).containsExactly("")
            assertThat(modes()).containsExactly("3")
        }

    @Test
    fun `a comment's age is exact to the minute`() =
        runBlocking<Unit> {
            val dated = BilibiliCommentSource(now = { 1_600_000_900_000 }) { fake.api() }
            val ages = dated.firstPage(VIDEO, sortToken = null).comments.map { it.publishedTime }
            assertThat(ages).containsExactly("5 minutes ago", "3 minutes ago").inOrder()
        }

    @Test
    fun `newest keeps its order on the next page`() =
        runBlocking<Unit> {
            val newest = source.firstPage(VIDEO, sortToken = null).sortOptions[1]
            val page = source.firstPage(VIDEO, newest.token)
            source.nextPage(VIDEO, checkNotNull(page.continuation))
            assertThat(modes()).containsExactly("3", "2", "2").inOrder()
            assertThat(fake.requests.last()).contains("OFFSET-2")
        }

    @Test
    fun `an order's token also pages from its start`() =
        runBlocking<Unit> {
            val newest = source.firstPage(VIDEO, sortToken = null).sortOptions[1]
            assertThat(source.nextPage(VIDEO, newest.token).comments).isNotEmpty()
            assertThat(modes()).containsExactly("3", "2").inOrder()
        }
}
