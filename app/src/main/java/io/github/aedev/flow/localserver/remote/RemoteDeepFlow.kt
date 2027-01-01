package io.github.aedev.flow.localserver.remote

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.localserver.localServerEntryPoint
import io.github.aedev.flow.ui.components.shared.DeepFlowState
import io.github.aedev.flow.ui.components.shared.deepFlowStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private fun PlayerPreferences.deepFlowState(): Flow<DeepFlowState> =
    combine(deepFlowActive, deepFlowActivatedAt, deepFlowExpireHours) { active, activatedAt, hours ->
        DeepFlowState(active = active, activatedAt = activatedAt, expireHours = hours)
    }

/** [status] null: off. */
private class DeepFlowControl(
    val status: String?,
    val set: (Boolean) -> Unit,
)

@Composable
private fun rememberDeepFlow(): DeepFlowControl {
    val context = LocalContext.current
    val preferences = remember { localServerEntryPoint(context).playerPreferences() }
    val scope = rememberCoroutineScope()
    val state by remember(preferences) { preferences.deepFlowState() }.collectAsStateWithLifecycle(initialValue = DeepFlowState())
    return DeepFlowControl(deepFlowStatus(state)) { on -> scope.launch { preferences.setDeepFlowActive(on) } }
}

/** Deep Flow switch row. */
@Composable
internal fun DeepFlowRow() {
    val deepFlow = rememberDeepFlow()
    val on = deepFlow.status != null
    ListItem(
        headlineContent = { Text(stringResource(R.string.remote_deep_flow)) },
        supportingContent = { Text(deepFlow.status ?: stringResource(R.string.deep_flow_mode_subtitle)) },
        leadingContent = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(value = on, role = Role.Switch, onValueChange = deepFlow.set),
    )
}

/** Top-bar mark, active only; tap: off. */
@Composable
internal fun DeepFlowBadge() {
    val deepFlow = rememberDeepFlow()
    val status = deepFlow.status ?: return
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = true,
        onClick = { deepFlow.set(false) },
        label = {
            Icon(
                Icons.Outlined.VisibilityOff,
                contentDescription = stringResource(R.string.remote_deep_flow),
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = colors.primary,
                selectedLabelColor = colors.onPrimary,
            ),
        modifier = Modifier.padding(end = 8.dp).semantics { stateDescription = status },
    )
}
