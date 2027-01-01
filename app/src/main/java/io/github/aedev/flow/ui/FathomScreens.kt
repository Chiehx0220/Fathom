package io.github.aedev.flow.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.data.local.SearchFilter
import io.github.aedev.flow.data.model.Channel
import io.github.aedev.flow.data.model.Playlist
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.shorts.queue.ShortsQueueSource
import io.github.aedev.flow.ui.components.search.LocalServedContentTypes
import io.github.aedev.flow.ui.components.shared.LocalShowPlatformBadge
import io.github.aedev.flow.ui.components.shared.ProvidePlatformBadge
import io.github.aedev.flow.ui.components.shared.mixesServices
import io.github.aedev.flow.ui.screens.onboarding.FathomOnboardingScreen
import io.github.aedev.flow.ui.screens.search.SearchViewModel
import io.github.aedev.flow.ui.screens.search.servedContentTypes
import io.github.aedev.flow.ui.screens.subscriptions.pickedUiState
import io.github.aedev.flow.ui.screens.subscriptions.sharedSubscriptionsViewModel
import io.github.aedev.flow.ui.screens.search.SearchScreen as UpstreamSearchScreen
import io.github.aedev.flow.ui.screens.subscriptions.SubscriptionsScreen as UpstreamSubscriptionsScreen

// Upstream screen names resolved here by [flowAppGraph]: same package, no import.

/** Badge-free search (single-service query), result kinds of the picked service. */
@Composable
fun SearchScreen(
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onShortsQueue: (ShortsQueueSource) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNewSearch: ((String, SearchFilter) -> Unit)? = null,
) {
    val viewModel: SearchViewModel = hiltViewModel()
    val serviceId by viewModel.service.id.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalShowPlatformBadge provides false,
        LocalServedContentTypes provides servedContentTypes(serviceId),
    ) {
        UpstreamSearchScreen(onVideoClick, onChannelClick, onPlaylistClick, onShortsQueue, onBack, modifier, onNewSearch, viewModel)
    }
}

/** Setup with the service question. */
@Composable
fun OnboardingScreen(onComplete: () -> Unit) = FathomOnboardingScreen(onComplete)

/** Platform marks only while the shown uploads mix services. */
@Composable
fun SubscriptionsScreen(
    openMusicSubscriptions: Boolean,
    onMusicSubscriptionsOpened: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onOpenSearch: () -> Unit,
    showGlobalSearchAction: Boolean,
) {
    val viewModel = sharedSubscriptionsViewModel()
    ProvidePlatformBadge(show = viewModel.pickedUiState().recentVideos.mixesServices()) {
        UpstreamSubscriptionsScreen(
            onVideoClick = onVideoClick,
            onShortClick = onShortClick,
            onChannelClick = onChannelClick,
            onOpenSearch = onOpenSearch,
            showGlobalSearchAction = showGlobalSearchAction,
            openMusicSubscriptions = openMusicSubscriptions,
            onMusicSubscriptionsOpened = onMusicSubscriptionsOpened,
            viewModel = viewModel,
        )
    }
}
