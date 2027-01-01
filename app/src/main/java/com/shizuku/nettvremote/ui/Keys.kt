package com.shizuku.nettvremote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.TvKey
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val HOLD_DELAY_MS = 400L
private const val REPEAT_MS = 110L

/** What the keys need, so that they don't depend on the whole view model. */
interface KeyPresses {
    fun press(key: TvKey)

    /** Called again and again while a key is held down. */
    fun repeat(key: TvKey)
}

/** Calls [onDown] the moment a finger lands, [onRepeat] while it stays and [onUp] when it lifts. */
private suspend fun PointerInputScope.detectPresses(
    scope: CoroutineScope,
    onDown: (Offset) -> Unit,
    onRepeat: (() -> Unit)?,
    onUp: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    onDown(down.position)
    val repeating = if (onRepeat == null) {
        null
    } else {
        scope.launch {
            delay(HOLD_DELAY_MS)
            while (isActive) {
                onRepeat()
                delay(REPEAT_MS)
            }
        }
    }
    try {
        waitForUpOrCancellation()
    } finally {
        repeating?.cancel()
        onUp()
    }
}

/** Lights up at once and fades out slowly, so that quick taps are still seen. */
@Composable
private fun litColor(pressed: Boolean, normal: Color, lit: Color): Color {
    val color by animateColorAsState(
        if (pressed) lit else normal,
        if (pressed) snap() else tween(220),
        label = "press",
    )
    return color
}

private fun Modifier.fill(color: Color) = drawBehind { drawRect(color) }

/**
 * A key that acts the moment it is touched, like a real remote, rather than when it is let go.
 * With [onRepeat], holding it keeps pressing.
 */
@Composable
fun TvButton(
    description: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    onRepeat: (() -> Unit)? = null,
    shape: Shape = KeyShape,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    litColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRepeat by rememberUpdatedState(onRepeat)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.96f else 1f, spring(stiffness = Spring.StiffnessHigh), label = "scale",
    )
    val background = litColor(pressed, color, litColor)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .fill(background)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = description
                onClick { currentOnPress(); true }
            }
            .pointerInput(onRepeat != null) {
                detectPresses(
                    scope,
                    onDown = {
                        pressed = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnPress()
                    },
                    onRepeat = if (onRepeat == null) null else ({ currentOnRepeat?.invoke() }),
                    onUp = { pressed = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor, content = content)
    }
}

/** One line that gets smaller before it gets cut off: on a narrow key "Keyboard" beats "Keybo…". */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    Text(
        text,
        modifier,
        color = color,
        style = style.copy(fontSize = style.fontSize * scale),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if ((it.hasVisualOverflow || it.isLineEllipsized(0)) && scale > 0.55f) scale *= 0.92f },
    )
}

/** A wide key with an icon and its name. */
@Composable
fun LabelledKey(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onRepeat: (() -> Unit)? = null,
    onPress: () -> Unit,
) {
    TvButton(label, onPress, modifier.heightIn(min = 64.dp), onRepeat) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 8.dp).clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, contentDescription = null)
            FitText(label, MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One long key: quieter on the left, louder on the right. */
@Composable
fun VolumeKey(keys: KeyPresses, modifier: Modifier = Modifier) {
    Box(modifier.height(64.dp).clip(KeyShape).fill(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxSize()) {
            TvButton(
                "Volume down", { keys.press(TvKey.VolumeDown) },
                Modifier.weight(1f).fillMaxHeight(), { keys.repeat(TvKey.VolumeDown) },
            ) { Icon(Icons.Rounded.Remove, contentDescription = null, Modifier.padding(end = 20.dp)) }
            TvButton(
                "Volume up", { keys.press(TvKey.VolumeUp) },
                Modifier.weight(1f).fillMaxHeight(), { keys.repeat(TvKey.VolumeUp) },
            ) { Icon(Icons.Rounded.Add, contentDescription = null, Modifier.padding(start = 20.dp)) }
        }
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            Modifier.align(Alignment.Center).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private enum class Part(val key: TvKey, val icon: ImageVector?, val startAngle: Float) {
    Up(TvKey.Up, Icons.Rounded.KeyboardArrowUp, 225f),
    Down(TvKey.Down, Icons.Rounded.KeyboardArrowDown, 45f),
    Left(TvKey.Left, Icons.AutoMirrored.Rounded.KeyboardArrowLeft, 135f),
    Right(TvKey.Right, Icons.AutoMirrored.Rounded.KeyboardArrowRight, 315f),
    Ok(TvKey.Ok, null, 0f),
}

/** The width of the OK button compared to the whole ring. */
private const val OK_SIZE = 0.4f

/**
 * The arrow ring with OK in the middle. Every point of it belongs to a key, up to the corners
 * around the ring, so that it can be used without looking.
 */
@Composable
fun DirectionPad(size: Dp, keys: KeyPresses, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentKeys by rememberUpdatedState(keys)
    var pressed by remember { mutableStateOf<Part?>(null) }
    val ring = MaterialTheme.colorScheme.surfaceContainerHigh
    val lit = MaterialTheme.colorScheme.surfaceContainerHighest
    val gap = MaterialTheme.colorScheme.background
    val arrows = Part.entries.filter { it != Part.Ok }.associateWith { litColor(pressed == it, ring, lit) }
    val ok = litColor(
        pressed == Part.Ok, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimaryContainer,
    )
    val okScale by animateFloatAsState(
        if (pressed == Part.Ok) 0.94f else 1f, spring(stiffness = Spring.StiffnessHigh), label = "ok",
    )

    Box(
        modifier.size(size).pointerInput(Unit) {
            val width = this.size.width
            detectPresses(
                scope,
                onDown = { place ->
                    val x = place.x - width / 2f
                    val y = place.y - width / 2f
                    val part = when {
                        hypot(x, y) < width * (OK_SIZE / 2 + 0.02f) -> Part.Ok
                        abs(x) > abs(y) -> if (x > 0) Part.Right else Part.Left
                        else -> if (y > 0) Part.Down else Part.Up
                    }
                    pressed = part
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentKeys.press(part.key)
                },
                onRepeat = { pressed?.takeIf { it != Part.Ok }?.let { currentKeys.repeat(it.key) } },
                onUp = { pressed = null },
            )
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val width = this.size.width
            drawCircle(ring)
            for ((part, color) in arrows) {
                if (color != ring) drawArc(color, part.startAngle, 90f, useCenter = true)
            }
            drawCircle(gap, width * (OK_SIZE / 2 + 0.025f))
            drawCircle(ok, width * OK_SIZE / 2 * okScale)
        }
        for (part in Part.entries) {
            val side = when (part) {
                Part.Up -> Alignment.TopCenter
                Part.Down -> Alignment.BottomCenter
                Part.Left -> Alignment.CenterStart
                Part.Right -> Alignment.CenterEnd
                Part.Ok -> Alignment.Center
            }
            // Touches go to the whole ring above; these places are what TalkBack finds.
            Box(
                Modifier.align(side).size(size * if (part == Part.Ok) OK_SIZE else 0.28f).clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = if (part == Part.Ok) "OK" else part.name
                    onClick { currentKeys.press(part.key); true }
                },
                contentAlignment = Alignment.Center,
            ) {
                if (part.icon != null) {
                    Icon(part.icon, contentDescription = null, Modifier.size(38.dp))
                } else {
                    Text(
                        "OK",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Two or more choices side by side, one of them active. */
@Composable
fun <T> Choice(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
) {
    Row(
        modifier.clip(KeyShape).fill(MaterialTheme.colorScheme.surfaceContainerLow).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (option in options) {
            ChoiceItem(label(option), option == selected, enabled(option), Modifier.weight(1f)) { onSelect(option) }
        }
    }
}

@Composable
private fun ChoiceItem(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        tween(160),
        label = "choice",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .fill(background)
            .selectable(selected, enabled, Role.RadioButton) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        FitText(
            text,
            MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> MaterialTheme.colorScheme.outline
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
