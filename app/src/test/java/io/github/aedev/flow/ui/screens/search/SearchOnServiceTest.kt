package io.github.aedev.flow.ui.screens.search

import io.github.aedev.flow.data.local.ContentType
import io.github.aedev.flow.data.local.SearchFilter
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

class SearchOnServiceTest {
    private fun viewModel(type: ContentType) =
        mockk<SearchViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(SearchUiState(query = "cats", filters = SearchFilter(contentType = type)))
        }

    @Test
    fun `a kind Bilibili lacks falls back to all results`() {
        val viewModel = viewModel(ContentType.PLAYLISTS)
        viewModel.searchOn(5)
        verify { viewModel.updateFilters(SearchFilter(contentType = ContentType.ALL)) }
    }

    @Test
    fun `a kind both have is kept`() {
        val viewModel = viewModel(ContentType.CHANNELS)
        viewModel.searchOn(5)
        viewModel.searchOn(0)
        verify(exactly = 0) { viewModel.updateFilters(any()) }
    }
}
