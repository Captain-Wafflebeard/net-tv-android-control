package com.shizuku.nettvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.TvKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val HOLD_DELAY_MS = 400L
private const val REPEAT_MS = 110L

/**
 * A button that acts the moment it is touched, like a real remote. With [repeats], holding it
 * keeps pressing.
 */
@Composable
fun RemoteButton(
    description: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    repeats: Boolean = false,
    shape: Shape = CircleShape,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    pressedColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnPress by rememberUpdatedState(onPress)
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(shape)
            .background(if (pressed) pressedColor else color)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                onClick { currentOnPress(); true }
            }
            .pointerInput(repeats) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnPress()
                    val repeating = if (repeats) {
                        scope.launch {
                            delay(HOLD_DELAY_MS)
                            while (isActive) {
                                currentOnPress()
                                delay(REPEAT_MS)
                            }
                        }
                    } else {
                        null
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        repeating?.cancel()
                        pressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor, content = content)
    }
}

/** A round icon button with its name underneath. */
@Composable
fun LabelledButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onPress: () -> Unit) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RemoteButton(label, onPress, Modifier.size(56.dp)) { Icon(icon, contentDescription = null) }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The arrow ring with OK in the middle. */
@Composable
fun DirectionPad(size: Dp, onKey: (TvKey) -> Unit) {
    val arrow = size * 0.31f
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        @Composable
        fun Arrow(key: TvKey, icon: ImageVector, description: String, side: Alignment, wide: Boolean) {
            RemoteButton(
                description,
                { onKey(key) },
                Modifier.align(side).then(if (wide) Modifier.size(size * 0.6f, arrow) else Modifier.size(arrow, size * 0.6f)),
                repeats = true,
                color = Color.Transparent,
            ) { Icon(icon, contentDescription = null, Modifier.size(40.dp)) }
        }
        Arrow(TvKey.Up, Icons.Rounded.KeyboardArrowUp, "Up", Alignment.TopCenter, wide = true)
        Arrow(TvKey.Down, Icons.Rounded.KeyboardArrowDown, "Down", Alignment.BottomCenter, wide = true)
        Arrow(TvKey.Left, Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", Alignment.CenterStart, wide = false)
        Arrow(TvKey.Right, Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", Alignment.CenterEnd, wide = false)
        RemoteButton(
            "OK",
            { onKey(TvKey.Ok) },
            Modifier.align(Alignment.Center).size(size * 0.36f),
            color = MaterialTheme.colorScheme.primary,
            pressedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text("OK", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** A tall plus/minus button, for volume and channel. */
@Composable
fun Rocker(
    label: String,
    increase: String,
    decrease: String,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    increaseIcon: ImageVector = Icons.Rounded.Add,
    decreaseIcon: ImageVector = Icons.Rounded.Remove,
) {
    Box(
        Modifier.width(72.dp).height(148.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.fillMaxSize()) {
            RemoteButton(
                increase, onIncrease, Modifier.weight(1f).fillMaxWidth(),
                repeats = true, color = Color.Transparent,
            ) { Icon(increaseIcon, contentDescription = null) }
            RemoteButton(
                decrease, onDecrease, Modifier.weight(1f).fillMaxWidth(),
                repeats = true, color = Color.Transparent,
            ) { Icon(decreaseIcon, contentDescription = null) }
        }
        Text(
            label,
            Modifier.align(Alignment.Center),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
