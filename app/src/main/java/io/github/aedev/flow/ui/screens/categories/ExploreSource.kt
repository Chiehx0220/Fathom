package io.github.aedev.flow.ui.screens.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.exploreSource
import io.github.aedev.flow.data.local.setExploreSource
import io.github.aedev.flow.ui.screens.home.HomeContentSourceFilterChip
import kotlinx.coroutines.launch

private val ExploreSources = listOf(HomeContentSourceFilter.YOUTUBE, HomeContentSourceFilter.BILIBILI)

/** Explore source: [isBilibili] body swap, [chip] service switch. */
internal class ExploreSource(
    val isBilibili: Boolean,
    val chip: @Composable () -> Unit,
)

@Composable
internal fun rememberExploreSource(preferences: PlayerPreferences): ExploreSource {
    val selected by preferences.exploreSource.collectAsStateWithLifecycle(HomeContentSourceFilter.YOUTUBE)
    val scope = rememberCoroutineScope()
    return ExploreSource(
        isBilibili = selected == HomeContentSourceFilter.BILIBILI,
        chip = {
            HomeContentSourceFilterChip(
                selected = selected,
                options = ExploreSources,
                onSelect = { source -> scope.launch { preferences.setExploreSource(source) } },
            )
        },
    )
}
