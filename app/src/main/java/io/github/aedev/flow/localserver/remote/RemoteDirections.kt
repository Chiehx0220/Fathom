@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.aedev.flow.localserver.remote

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.localserver.control.RemoteState

/** Directions page: search, library, wheel, shortcuts, mini playback. */
@Composable
internal fun DirectionsMode(
    state: RemoteState,
    places: RemotePlaces,
    send: (String) -> Unit,
    onOpenPlayback: () -> Unit,
) {
    var showMore by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(RemotePagePadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RemoteGroupSpacing),
    ) {
        SearchField(send)
        ButtonGroup(overflowIndicator = {}, modifier = Modifier.fillMaxWidth()) {
            places.order.take(PLACES_ON_PAGE).forEach { place -> wideKey(place.icon, place.label) { send(place.command) } }
            toolKey(Icons.Default.MoreHoriz, R.string.more_options, weight = 0.5f) { showMore = true }
        }
        // Wheel fills remaining height, capped (small screens).
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            DirectionWheel(send, minOf(300.dp, maxHeight, maxWidth))
        }
        ButtonGroup(overflowIndicator = {}, modifier = Modifier.fillMaxWidth()) {
            shortcutKey(Icons.AutoMirrored.Filled.ArrowBack, R.string.remote_back) { send("back") }
            shortcutKey(Icons.Default.Home, R.string.remote_home) { send("goto:home") }
            // Menu icon: web key-hint parity for "key:menu".
            shortcutKey(Icons.Default.Menu, R.string.remote_options) { send("key:menu") }
        }
        AnimatedVisibility(state.hasVideo) { MiniPlayback(state, send, onOpenPlayback) }
    }
    if (showMore) RemoteMoreSheet(places, send, onDismiss = { showMore = false })
}
