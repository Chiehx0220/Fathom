@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.aedev.flow.localserver.remote

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ButtonGroup rows: shared width, press expansion, equal height.

/** Page volume step per volume-key press (0..1). */
internal const val VOLUME_STEP = 0.1f

/** Per-key haptic tick. */
@Composable
internal fun rememberKeyTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { haptic.performHapticFeedback(HapticFeedbackType.VirtualKey) } }
}

/** Key icon with scale transition on change. */
@Composable
internal fun KeyIcon(
    icon: ImageVector,
    size: Dp,
    description: String? = null,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = icon,
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec<Float>()) + scaleIn(motion.fastSpatialSpec<Float>(), initialScale = 0.4f)) togetherWith
                (fadeOut(motion.defaultEffectsSpec<Float>()) + scaleOut(motion.fastSpatialSpec<Float>(), targetScale = 0.4f))
        },
        label = "keyIcon",
    ) { shown ->
        Icon(shown, contentDescription = description, modifier = Modifier.size(size))
    }
}

internal val KeyHeight = 52.dp
internal val ShortcutHeight = 60.dp
internal val TransportHeight = 80.dp

/** Wide key, icon beside label. */
internal fun ButtonGroupScope.wideKey(
    icon: ImageVector,
    label: Int,
    onClick: () -> Unit,
) = labelledKey(KeyHeight, PaddingValues(horizontal = 12.dp), onClick) {
    KeyIcon(icon, 20.dp)
    Spacer(Modifier.width(8.dp))
    Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Key, icon over short label (four per row). */
internal fun ButtonGroupScope.shortcutKey(
    icon: ImageVector,
    label: Int,
    onClick: () -> Unit,
) = labelledKey(ShortcutHeight, PaddingValues(horizontal = 4.dp, vertical = 6.dp), onClick) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        KeyIcon(icon, 22.dp)
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Tonal key of one row share: tick, pressed-width animation. */
private fun ButtonGroupScope.labelledKey(
    height: Dp,
    contentPadding: PaddingValues,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) = customItem({
    val interaction = remember { MutableInteractionSource() }
    val tick = rememberKeyTick()
    FilledTonalButton(
        onClick = {
            tick()
            onClick()
        },
        shapes = ButtonDefaults.shapes(),
        interactionSource = interaction,
        modifier = Modifier.weight(1f).height(height).animateWidth(interaction),
        contentPadding = contentPadding,
        content = content,
    )
}) {}

/** Icon tool: key or toggle ([toggled]). */
internal fun ButtonGroupScope.toolKey(
    icon: ImageVector,
    description: Int,
    toggled: Boolean? = null,
    weight: Float = 1f,
    onClick: () -> Unit,
) = customItem({
    val interaction = remember { MutableInteractionSource() }
    val tick = rememberKeyTick()
    val modifier = Modifier.weight(weight).height(KeyHeight).animateWidth(interaction)
    if (toggled == null) {
        FilledTonalIconButton(onClick = {
            tick()
            onClick()
        }, shapes = IconButtonDefaults.shapes(), interactionSource = interaction, modifier = modifier) {
            KeyIcon(icon, 24.dp, stringResource(description))
        }
    } else {
        FilledIconToggleButton(
            checked = toggled,
            onCheckedChange = {
                tick()
                onClick()
            },
            shapes = IconButtonDefaults.toggleableShapes(),
            colors =
                IconButtonDefaults.filledIconToggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            interactionSource = interaction,
            modifier = modifier,
        ) {
            KeyIcon(icon, 24.dp, stringResource(description))
        }
    }
}) {}

/** Transport key: [weight] row share, [strong] filled. */
internal fun ButtonGroupScope.transportKey(
    icon: ImageVector,
    description: Int,
    weight: Float,
    iconSize: Dp,
    strong: Boolean = false,
    onClick: () -> Unit,
) = customItem({
    val interaction = remember { MutableInteractionSource() }
    val tick = rememberKeyTick()
    val modifier = Modifier.weight(weight).height(TransportHeight).animateWidth(interaction)
    val content: @Composable () -> Unit = {
        KeyIcon(icon, iconSize, stringResource(description))
    }
    if (strong) {
        FilledIconButton(onClick = {
            tick()
            onClick()
        }, shapes = IconButtonDefaults.shapes(), interactionSource = interaction, modifier = modifier, content = content)
    } else {
        FilledTonalIconButton(onClick = {
            tick()
            onClick()
        }, shapes = IconButtonDefaults.shapes(), interactionSource = interaction, modifier = modifier, content = content)
    }
}) {}
