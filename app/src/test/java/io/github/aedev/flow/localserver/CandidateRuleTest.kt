package io.github.aedev.flow.localserver

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.localserver.phone.shouldBuildCandidate
import org.junit.Test

class CandidateRuleTest {
    private val minute = 60_000L
    private val now = 10_000 * minute

    private fun due(
        snapshotAgeMin: Long = 1,
        unusedAgeMin: Long = 999,
        cacheAheadMs: Long = 0,
        phoneSource: Boolean = true,
        busy: Boolean = false,
    ) = shouldBuildCandidate(
        now = now,
        snapshotAt = now - snapshotAgeMin * minute,
        lastUnusedAt = now - unusedAgeMin * minute,
        cacheStamp = now + cacheAheadMs,
        seenStamp = now,
        phoneSource = phoneSource,
        busy = busy,
    )

    @Test
    fun `a fresh snapshot with an untouched cache wants no candidate`() {
        assertThat(due()).isFalse()
    }

    @Test
    fun `an expired snapshot wants one`() {
        assertThat(due(snapshotAgeMin = 31)).isTrue()
        assertThat(due(snapshotAgeMin = 29)).isFalse()
    }

    @Test
    fun `a phone refresh past the margin wants one, within it not`() {
        assertThat(due(cacheAheadMs = 31_000)).isTrue()
        assertThat(due(cacheAheadMs = 29_000)).isFalse()
    }

    @Test
    fun `an isolated source ignores the phone cache`() {
        assertThat(due(cacheAheadMs = 60_000, phoneSource = false)).isFalse()
        assertThat(due(snapshotAgeMin = 31, phoneSource = false)).isTrue()
    }

    @Test
    fun `a candidate already building or held blocks another`() {
        assertThat(due(snapshotAgeMin = 31, busy = true)).isFalse()
    }

    @Test
    fun `a recent unused candidate waits out the retry window`() {
        assertThat(due(snapshotAgeMin = 31, unusedAgeMin = 4)).isFalse()
        assertThat(due(snapshotAgeMin = 31, unusedAgeMin = 6)).isTrue()
    }
}
