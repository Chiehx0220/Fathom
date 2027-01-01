package io.github.aedev.flow.ui.screens.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.bilibili.serviceIdOfChannel
import io.github.aedev.flow.data.local.HomeContentSourceFilter
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.setSubscriptionSource
import io.github.aedev.flow.data.local.subscriptionSource
import io.github.aedev.flow.data.model.Channel
import io.github.aedev.flow.ui.components.shared.rememberBilibiliEnabled
import io.github.aedev.flow.ui.screens.home.HomeContentSourceFilterChip
import kotlinx.coroutines.launch

/** Picked list source; null: no choice (Bilibili off, or one service subscribed). */
@Composable
private fun rememberSubscriptionSource(channels: List<Channel>): HomeContentSourceFilter? {
    val context = LocalContext.current
    val picked by remember(context) { PlayerPreferences(context).subscriptionSource }
        .collectAsStateWithLifecycle(HomeContentSourceFilter.MIX)
    val mixed = remember(channels) { channels.mapTo(HashSet()) { serviceIdOfChannel(it.id) }.size > 1 }
    return picked.takeIf { mixed && rememberBilibiliEnabled() }
}

internal fun SubscriptionsUiState.ofSource(source: HomeContentSourceFilter): SubscriptionsUiState =
    if (source.isMix) this else copy(recentVideos = recentVideos.filter(source::allows), shorts = shorts.filter(source::allows))

/** Screen state with the picked source's videos and Shorts; channels kept. */
@Composable
internal fun SubscriptionsViewModel.pickedUiState(): SubscriptionsUiState {
    val state by uiState.collectAsStateWithLifecycle()
    val source = rememberSubscriptionSource(state.subscribedChannels) ?: return state
    return remember(state, source) { state.ofSource(source) }
}

/** Group backlog, YouTube uploads only: not under a Bilibili pick. */
@Composable
internal fun SubscriptionsViewModel.servesOlderVideos(state: SubscriptionsUiState): Boolean =
    rememberSubscriptionSource(state.subscribedChannels) != HomeContentSourceFilter.BILIBILI && groupBacklog.servesSelection(state)

/** Source dropdown of the group chip row. */
@Composable
internal fun SubscriptionSourceChip(channels: List<Channel>) {
    val source = rememberSubscriptionSource(channels) ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    HomeContentSourceFilterChip(
        selected = source,
        onSelect = { picked -> scope.launch { PlayerPreferences(context).setSubscriptionSource(picked) } },
    )
}
