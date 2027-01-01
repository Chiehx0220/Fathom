package io.github.aedev.flow.localserver.remote

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Drag order of all places; stored on drop. */
@Composable
internal fun RemotePlacesOrder(places: RemotePlaces) {
    val haptics = LocalHapticFeedback.current
    val order = remember { mutableStateListOf<RemotePlace>().apply { addAll(places.order) } }
    LaunchedEffect(places.order) {
        if (order.toList() != places.order) {
            order.clear()
            order.addAll(places.order)
        }
    }
    val listState = rememberLazyListState()
    val reorderState =
        rememberReorderableLazyListState(listState) { from, to ->
            val fromIndex = order.indexOfFirst { it.name == from.key }
            val toIndex = order.indexOfFirst { it.name == to.key }
            if (fromIndex >= 0 && toIndex >= 0) {
                order.add(toIndex, order.removeAt(fromIndex))
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    LaunchedEffect(reorderState.isAnyItemDragging) {
        if (!reorderState.isAnyItemDragging && order.toList() != places.order) places.arrange(order.toList())
    }
    val rows: LazyListScope.(List<RemotePlace>) -> Unit = { shown ->
        items(shown, key = { it.name }) { place ->
            ReorderableItem(reorderState, key = place.name) { dragging ->
                PlaceRow(
                    place,
                    containerColor = with(MaterialTheme.colorScheme) { if (dragging) surfaceContainerHighest else surfaceContainerLow },
                    trailing = {
                        Icon(
                            Icons.Rounded.DragIndicator,
                            contentDescription = stringResource(R.string.notes_reorder),
                            modifier = Modifier.draggableHandle(),
                        )
                    },
                )
            }
        }
    }
    LazyColumn(state = listState) {
        item(key = "page") { PlacesHeading(R.string.remote_places_on_page) }
        rows(order.take(PLACES_ON_PAGE))
        item(key = "more") { PlacesHeading(R.string.remote_places_in_more) }
        rows(order.drop(PLACES_ON_PAGE))
    }
}

@Composable
internal fun PlaceRow(
    place: RemotePlace,
    containerColor: Color,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) = ListItem(
    headlineContent = { Text(stringResource(place.label)) },
    leadingContent = { Icon(place.icon, contentDescription = null) },
    trailingContent = trailing,
    colors = ListItemDefaults.colors(containerColor = containerColor),
    modifier = modifier,
)

@Composable
private fun PlacesHeading(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}
