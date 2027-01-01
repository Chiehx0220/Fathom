@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.aedev.flow.localserver.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import io.github.aedev.flow.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

// Swipe travel per step (dp).
private const val SWIPE_STEP_DP = 40f

// Held-direction repeat: first interval, shrink per step, floor.
private const val REPEAT_FIRST_MS = 220L
private const val REPEAT_SHRINK_MS = 15L
private const val REPEAT_FLOOR_MS = 90L

internal fun repeatDelayMs(step: Int): Long = (REPEAT_FIRST_MS - step * REPEAT_SHRINK_MS).coerceAtLeast(REPEAT_FLOOR_MS)

private enum class WheelKey(
    name: String,
    val unit: Offset,
) {
    UP("up", Offset(0f, -1f)),
    DOWN("down", Offset(0f, 1f)),
    LEFT("left", Offset(-1f, 0f)),
    RIGHT("right", Offset(1f, 0f)),
    ;

    val command = "key:$name"
    val hold = "hold:$name"
}

/** Eyes-free wheel: tap, accelerating hold, swipe steps; centre OK, held: options. */
@Composable
internal fun DirectionWheel(
    send: (String) -> Unit,
    wheelSize: Dp,
) {
    val okSize = wheelSize * 0.4f
    val haptic = LocalHapticFeedback.current
    val tick = rememberKeyTick()

    Box(
        modifier =
            Modifier
                .size(wheelSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .pointerInput(Unit) { wheelGestures(haptic, tick, send) },
    ) {
        Arrow(Icons.Default.KeyboardArrowUp, R.string.remote_up, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        Arrow(Icons.Default.KeyboardArrowDown, R.string.remote_down, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        Arrow(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            R.string.remote_left,
            Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
        )
        Arrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, R.string.remote_right, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
        OkKey(send, okSize, Modifier.align(Alignment.Center))
    }
}

/** Tap, hold or swipe: mutually exclusive per touch. */
private suspend fun PointerInputScope.wheelGestures(
    haptic: HapticFeedback,
    tick: () -> Unit,
    send: (String) -> Unit,
) = coroutineScope {
    val slop = viewConfiguration.touchSlop
    val step = SWIPE_STEP_DP.dp.toPx()
    awaitEachGesture {
        val touched = wheelKeyAt(awaitFirstDown().position - size.center.toOffset())
        var held = false
        val repeat =
            launch {
                delay(viewConfiguration.longPressTimeoutMillis)
                held = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                var steps = 0
                while (true) {
                    send(touched.hold)
                    delay(repeatDelayMs(steps++))
                }
            }
        var travelled = 0f
        var pending = Offset.Zero
        try {
            while (true) {
                val change = awaitPointerEvent().changes.first()
                if (!change.pressed) {
                    if (travelled <= slop && !held) {
                        tick()
                        send(touched.command)
                    }
                    break
                }
                if (held) continue
                val move = change.positionChange()
                travelled += abs(move.x) + abs(move.y)
                if (travelled <= slop) continue
                repeat.cancel()
                change.consume()
                pending += move
                while (max(abs(pending.x), abs(pending.y)) >= step) {
                    val key = wheelKeyAt(pending)
                    pending -= key.unit * step
                    tick()
                    send(key.command)
                }
            }
        } finally {
            repeat.cancel()
        }
    }
}

/** Dominant direction. */
private fun wheelKeyAt(fromCentre: Offset): WheelKey =
    when {
        abs(fromCentre.x) > abs(fromCentre.y) -> if (fromCentre.x > 0) WheelKey.RIGHT else WheelKey.LEFT
        else -> if (fromCentre.y > 0) WheelKey.DOWN else WheelKey.UP
    }

/** Static direction mark. */
@Composable
private fun Arrow(
    icon: ImageVector,
    description: Int,
    modifier: Modifier,
) {
    Icon(
        icon,
        contentDescription = stringResource(description),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.size(40.dp),
    )
}

/** OK button: scalloped disc morphing on press; held: options. */
@Composable
private fun OkKey(
    send: (String) -> Unit,
    size: Dp,
    modifier: Modifier,
) {
    val tick = rememberKeyTick()
    val haptic = LocalHapticFeedback.current
    val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val interaction = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(interaction) {
        interaction.interactions.collectLatest {
            if (it !is PressInteraction.Press) return@collectLatest
            held = false
            delay(holdMs)
            held = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            send("key:menu")
        }
    }
    FilledIconButton(
        onClick = {
            if (!held) {
                tick()
                send("key:ok")
            }
        },
        interactionSource = interaction,
        modifier = modifier.size(size),
        shapes = IconButtonDefaults.shapes(shape = MaterialShapes.Cookie9Sided.toShape(), pressedShape = CircleShape),
    ) {
        Text(stringResource(R.string.remote_ok), style = MaterialTheme.typography.titleLarge)
    }
}
