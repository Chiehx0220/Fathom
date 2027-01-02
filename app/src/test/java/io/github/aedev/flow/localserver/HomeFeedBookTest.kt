package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.HomeFeedBook
import org.junit.Test

class HomeFeedBookTest {
    private fun book() = HomeFeedBook<String> { it }

    private fun ids(
        prefix: String,
        count: Int = 12,
    ) = List(count) { "$prefix$it" }

    @Test
    fun `first candidate becomes the snapshot and nothing is held`() {
        val book = book()
        assertThat(book.offer(ids("a"))).isFalse()
        assertThat(book.snapshot?.rev).isEqualTo(1)
        assertThat(book.snapshot?.items).isEqualTo(ids("a"))
        assertThat(book.pending).isNull()
    }

    @Test
    fun `an empty candidate never replaces or holds anything`() {
        val book = book()
        assertThat(book.offer(emptyList())).isFalse()
        assertThat(book.snapshot).isNull()
        book.offer(ids("a"))
        assertThat(book.offer(emptyList())).isFalse()
        assertThat(book.snapshot?.items).isEqualTo(ids("a"))
        assertThat(book.pending).isNull()
    }

    @Test
    fun `a differing candidate is held and the snapshot is untouched`() {
        val book = book()
        book.offer(ids("a"))
        assertThat(book.offer(ids("b"))).isTrue()
        assertThat(book.snapshot?.items).isEqualTo(ids("a"))
        assertThat(book.snapshot?.rev).isEqualTo(1)
        assertThat(book.pending).isEqualTo(ids("b"))
    }

    @Test
    fun `the same candidate again is not a change`() {
        val book = book()
        book.offer(ids("a"))
        book.offer(ids("b"))
        assertThat(book.offer(ids("b"))).isFalse()
    }

    @Test
    fun `a candidate matching the snapshot drops a stale held one`() {
        val book = book()
        book.offer(ids("a"))
        book.offer(ids("b"))
        assertThat(book.offer(ids("a"))).isFalse()
        assertThat(book.pending).isNull()
    }

    @Test
    fun `apply swaps the held candidate in and raises the revision`() {
        val book = book()
        book.offer(ids("a"))
        book.offer(ids("b"))
        val applied = book.apply()
        assertThat(applied?.rev).isEqualTo(2)
        assertThat(applied?.items).isEqualTo(ids("b"))
        assertThat(book.pending).isNull()
    }

    @Test
    fun `apply without a held candidate keeps the snapshot and revision`() {
        val book = book()
        book.offer(ids("a"))
        assertThat(book.apply()?.rev).isEqualTo(1)
        assertThat(book.apply()?.items).isEqualTo(ids("a"))
    }

    @Test
    fun `apply on an empty book is null`() {
        assertThat(book().apply()).isNull()
    }

    @Test
    fun `extend appends unseen keys only and keeps the revision`() {
        val book = book()
        book.offer(ids("a", 3))
        book.extend(listOf("a1", "x", "y"))
        assertThat(book.snapshot?.items).containsExactly("a0", "a1", "a2", "x", "y").inOrder()
        assertThat(book.snapshot?.rev).isEqualTo(1)
    }

    @Test
    fun `extend before any snapshot does nothing`() {
        val book = book()
        book.extend(ids("a"))
        assertThat(book.snapshot).isNull()
    }

    @Test
    fun `a change past the compared head is not a new feed`() {
        val book = book()
        book.offer(ids("a", 20))
        assertThat(book.offer(ids("a", 10) + ids("z", 5))).isFalse()
        assertThat(book.pending).isNull()
    }

    @Test
    fun `paging through a held list drops it, other pages keep it`() {
        val book = book()
        book.offer(ids("a"))
        book.offer(ids("b"))
        book.extend(ids("c"))
        assertThat(book.pending).isEqualTo(ids("b"))
        book.extend(ids("b"))
        assertThat(book.pending).isNull()
        assertThat(book.snapshot?.items).isEqualTo(ids("a") + ids("c") + ids("b"))
    }
}
