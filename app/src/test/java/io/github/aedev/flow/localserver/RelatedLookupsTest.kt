package io.github.aedev.flow.localserver

import io.github.aedev.flow.data.repository.WatchRelatedPages
import io.github.aedev.flow.data.repository.YouTubeRepository
import io.github.aedev.flow.innertube.pages.WatchRelatedResultsTest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Related lane lookup budget (web: zero). */
class RelatedLookupsTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository: YouTubeRepository = mockk(relaxed = true)

    @Test
    fun `lookup budget reaches the enrichment`() =
        runTest(dispatcher) {
            coEvery { repository.enrichLikelyCollabAvatarStacks(any(), any()) } answers { firstArg() }
            coEvery { repository.watchNextResponse("v") } returns
                WatchRelatedResultsTest.watch(results = listOf(WatchRelatedResultsTest.videoLockup("a")))

            WatchRelatedPages(repository, dispatcher, collabLookups = 0).firstPage("v")

            coVerify(exactly = 1) { repository.enrichLikelyCollabAvatarStacks(any(), 0) }
        }
}
