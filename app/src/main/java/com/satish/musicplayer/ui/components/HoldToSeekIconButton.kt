package com.satish.musicplayer.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Icon button supporting:
 * - Single tap: executes [onTap] (e.g., Next or Previous track)
 * - Press & hold: triggers subtle haptic feedback and continuously calls [onHoldStep]
 *   every [stepIntervalMs] until the user lifts or cancels their finger.
 */
@Composable
fun HoldToSeekIconButton(
    enabled: Boolean,
    onTap: () -> Unit,
    onHoldStep: () -> Unit,
    modifier: Modifier = Modifier,
    touchSize: Dp = 48.dp,
    stepIntervalMs: Long = 300L,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnHoldStep by rememberUpdatedState(onHoldStep)
    val interactionSource = remember { MutableInteractionSource() }
    var isHolding by remember { mutableStateOf(false) }

    LaunchedEffect(isHolding, enabled) {
        if (isHolding && enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            while (isActive) {
                currentOnHoldStep()
                delay(stepIntervalMs)
            }
        }
    }

    val tint = if (enabled) {
        LocalContentColor.current
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Box(
        modifier = modifier
            .size(touchSize)
            .clip(CircleShape)
            .indication(interactionSource, ripple(bounded = false, radius = touchSize / 2))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)

                    var timedOutWhilePressed = false
                    val upOrCancel = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation()
                    } ?: run {
                        if (currentEvent.changes.any { it.pressed }) {
                            timedOutWhilePressed = true
                        }
                        null
                    }

                    if (upOrCancel != null) {
                        interactionSource.tryEmit(PressInteraction.Release(press))
                        currentOnTap()
                    } else if (timedOutWhilePressed) {
                        isHolding = true
                        val endEvent = waitForUpOrCancellation()
                        isHolding = false
                        if (endEvent != null) {
                            interactionSource.tryEmit(PressInteraction.Release(press))
                        } else {
                            interactionSource.tryEmit(PressInteraction.Cancel(press))
                        }
                    } else {
                        interactionSource.tryEmit(PressInteraction.Cancel(press))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides tint) {
            content()
        }
    }
}
