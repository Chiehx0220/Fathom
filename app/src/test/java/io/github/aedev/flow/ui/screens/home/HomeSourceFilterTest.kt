package io.github.aedev.flow.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.model.Video
import org.junit.Test

class HomeSourceFilterTest {
    private fun video(id: String) = Video(id, "t", "c", "ch-$id", "", 60, 1, uploadDate = "1 day ago")

    private val youtube = listOf(video("y1"), video("y2"))
    private val bilibili = listOf(video("BV1xx411c7m1"), video("BV1xx411c7m2"))

    @Test
    fun `a page keeps only the services the filter allows`() {
        assertThat((youtube + bilibili).forSourceFilter(HomeContentSourceFilter.BILIBILI)).containsExactlyElementsIn(bilibili)
        assertThat((youtube + bilibili).forSourceFilter(HomeContentSourceFilter.YOUTUBE)).containsExactlyElementsIn(youtube)
    }

    @Test
    fun `a mixed page spreads the services through it`() {
        val page = (youtube + bilibili).forSourceFilter(HomeContentSourceFilter.MIX)

        assertThat(page.map { it.id }).containsExactly("y1", "BV1xx411c7m1", "y2", "BV1xx411c7m2")
        assertThat(page.map { it.serviceId }.zipWithNext().count { (a, b) -> a != b }).isAtLeast(2)
    }
}
