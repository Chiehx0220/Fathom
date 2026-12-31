package io.github.aedev.flow.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.serviceId
import io.github.aedev.flow.data.recommendation.FeedExclusions
import org.junit.Test

class HomeSourceFilterTest {
    private fun video(id: String) = Video(id, "t", "c", "ch-$id", "", 60, 1, uploadDate = "1 day ago")

    private val youtube = listOf(video("y1"), video("y2"))
    private val bilibili = listOf(video("BV1xx411c7m1"), video("BV1xx411c7m2"))

    @Test
    fun `a page keeps only the services the filter allows`() {
        fun page(source: HomeContentSourceFilter) =
            (youtube + bilibili).filterNot(FeedExclusions().limitedTo(source::allows)::hidesFromRecommendations)

        assertThat(page(HomeContentSourceFilter.BILIBILI)).containsExactlyElementsIn(bilibili)
        assertThat(page(HomeContentSourceFilter.YOUTUBE)).containsExactlyElementsIn(youtube)
        assertThat(page(HomeContentSourceFilter.MIX)).hasSize(4)
    }

    @Test
    fun `the source leaves what the viewer asked not to see hidden`() {
        val exclusions = FeedExclusions(suppressedVideoIds = setOf("y1")).limitedTo(HomeContentSourceFilter.YOUTUBE::allows)

        assertThat((youtube + bilibili).filterNot(exclusions::hidesFromRecommendations).map { it.id }).containsExactly("y2")
    }

    @Test
    fun `a mixed page spreads the services through it`() {
        val page = (youtube + bilibili).spreadByService()

        assertThat(page.map { it.id }).containsExactly("y1", "BV1xx411c7m1", "y2", "BV1xx411c7m2")
        assertThat(page.map { it.serviceId }.zipWithNext().count { (a, b) -> a != b }).isAtLeast(2)
    }
}
