@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.aedev.flow.localserver.remote

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import kotlinx.coroutines.launch

/** Remaining places, their order, Deep Flow. */
@Composable
internal fun RemoteMoreSheet(
    places: RemotePlaces,
    send: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val tick = rememberKeyTick()
    var sorting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (sorting) R.string.notes_reorder else R.string.remote_open_on_screen),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { sorting = !sorting }) {
                    Text(stringResource(if (sorting) R.string.done else R.string.notes_reorder))
                }
            }
            if (sorting) {
                RemotePlacesOrder(places)
                TextButton(onClick = { places.arrange(RemotePlace.entries) }, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(stringResource(R.string.sb_color_reset))
                }
                return@Column
            }
            places.order.drop(PLACES_ON_PAGE).forEach { place ->
                PlaceRow(
                    place,
                    containerColor = Color.Transparent,
                    modifier =
                        Modifier.clickable {
                            tick()
                            send(place.command)
                            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                        },
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            DeepFlowRow()
        }
    }
}
