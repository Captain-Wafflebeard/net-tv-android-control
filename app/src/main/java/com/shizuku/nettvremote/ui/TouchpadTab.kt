package com.shizuku.nettvremote.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.Mouse
import com.shizuku.nettvremote.PadMode
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status
import com.shizuku.nettvremote.TvKey
import com.shizuku.nettvremote.input.PadGestures
import com.shizuku.nettvremote.input.PointerGestures
import com.shizuku.nettvremote.input.SwipeGestures

@Composable
fun TouchpadTab(
    model: RemoteViewModel,
    status: Status,
    modifier: Modifier,
    wide: Boolean,
    typing: Boolean,
    onType: () -> Unit,
) {
    val connected = status is Status.Connected
    LaunchedEffect(connected, model.padMode, model.mouse) {
        if (connected && model.padMode == PadMode.Pointer && model.mouse == Mouse.Off) model.startMouse()
    }

    @Composable
    fun ModeChoice(modifier: Modifier) = Choice(
        PadMode.entries, model.padMode, { if (it == PadMode.Pointer) "Pointer" else "Swipe" },
        model::choosePadMode, modifier,
    )

    if (wide) {
        Row(
            modifier.fillMaxSize().padding(start = 8.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Pad(model, connected, Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(184.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            ) {
                ModeChoice(Modifier.fillMaxWidth())
                if (!typing) MainKeys(model, onType) { Modifier.fillMaxWidth() }
            }
        }
    } else {
        Column(
            modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!typing) ModeChoice(Modifier.fillMaxWidth())
            Pad(model, connected, Modifier.weight(1f).fillMaxWidth())
            if (!typing) MainKeys(model, onType)
        }
    }
}

@Composable
private fun Pad(model: RemoteViewModel, connected: Boolean, modifier: Modifier) {
    val swipe = model.padMode == PadMode.Swipe
    val mouse = model.mouse
    val usable = swipe || mouse is Mouse.Ready
    var finger by remember { mutableStateOf<Offset?>(null) }
    var lastFinger by remember { mutableStateOf(Offset.Zero) }
    var used by rememberSaveable { mutableStateOf(false) }
    val glow by animateFloatAsState(if (finger != null) 1f else 0f, label = "glow")
    val light = MaterialTheme.colorScheme.primary
    val dots = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .drawBehind {
                // A quiet grid, so that the surface doesn't look switched off.
                val step = 26.dp.toPx()
                val columns = (size.width / step).toInt()
                val rows = (size.height / step).toInt()
                val left = (size.width - (columns - 1) * step) / 2
                val top = (size.height - (rows - 1) * step) / 2
                for (column in 0 until columns) {
                    for (row in 0 until rows) {
                        drawCircle(dots, 1.dp.toPx(), Offset(left + column * step, top + row * step))
                    }
                }
                if (glow > 0f) {
                    val place = finger ?: lastFinger
                    val radius = 110.dp.toPx()
                    drawCircle(
                        Brush.radialGradient(listOf(light.copy(alpha = 0.20f * glow), Color.Transparent), place, radius),
                        radius, place,
                    )
                }
            }
            .then(
                if (!usable) Modifier else Modifier.padGestures(model, swipe) {
                    finger = it
                    if (it != null) {
                        lastFinger = it
                        used = true
                    }
                },
            )
            .semantics {
                contentDescription = if (swipe) "Swipe area" else "Touchpad"
                // Drawing on glass doesn't work with TalkBack, so offer the same things as actions.
                customActions = listOf(
                    CustomAccessibilityAction(if (swipe) "OK" else "Click") {
                        if (swipe) model.press(TvKey.Ok) else { model.mouseButton(true); model.mouseButton(false) }
                        true
                    },
                    CustomAccessibilityAction("Up") { model.press(TvKey.Up); true },
                    CustomAccessibilityAction("Down") { model.press(TvKey.Down); true },
                    CustomAccessibilityAction("Left") { model.press(TvKey.Left); true },
                    CustomAccessibilityAction("Right") { model.press(TvKey.Right); true },
                    CustomAccessibilityAction("Back") { model.press(TvKey.Back); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            swipe -> Hint(
                "Swipe, and tap for OK",
                "Keep your finger down to go on moving. Hold for a long OK. Tap with two fingers for Back.",
                used,
            )
            !connected -> Hint("Waiting for the TV box", "The pointer appears once it's connected.", faded = false)
            mouse is Mouse.Ready && mouse.method.hasPointer -> Hint(
                "Move, and tap to click",
                "Two fingers scroll. A tap with two fingers is Back. Hold, then move, to drag.",
                used,
            )
            mouse is Mouse.Ready -> Hint(
                "The pointer is invisible here",
                "Clicks and scrolling still reach the TV, but you can't see where. Swipe mode is easier.",
                faded = false,
            )
            mouse == Mouse.Unavailable -> Column(
                Modifier.padding(16.dp).widthIn(max = 320.dp).clip(KeyShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(rememberScrollState()).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("No pointer on this box", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(
                    "None of the ways to add a mouse worked. Swipe mode uses the arrow keys and works everywhere.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                MainButton("Use swipe mode") { model.choosePadMode(PadMode.Swipe) }
                TextButton(onClick = model::retryMouse) { Text("Try the pointer again") }
            }
            else -> Hint("Starting the pointer…", "This takes a few seconds the first time.", faded = false)
        }
    }
}

/** Steps into the background once the pad has been used, but stays readable. */
@Composable
private fun Hint(title: String, text: String, faded: Boolean) {
    val alpha by animateFloatAsState(if (faded) 0f else 1f, label = "hint")
    if (alpha == 0f) return
    Column(
        Modifier.padding(16.dp).widthIn(max = 300.dp).alpha(alpha).clip(KeyShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Modifier.padGestures(model: RemoteViewModel, swipe: Boolean, onFinger: (Offset?) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    return pointerInput(model, swipe) {
        fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        fun back() {
            tick()
            model.press(TvKey.Back)
        }
        val gestures: PadGestures = if (swipe) {
            SwipeGestures(
                key = {
                    tick()
                    model.press(
                        when (it) {
                            SwipeGestures.Arrow.Up -> TvKey.Up
                            SwipeGestures.Arrow.Down -> TvKey.Down
                            SwipeGestures.Arrow.Left -> TvKey.Left
                            SwipeGestures.Arrow.Right -> TvKey.Right
                        },
                    )
                },
                ok = { tick(); model.press(TvKey.Ok) },
                longOk = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    model.longPress(TvKey.Ok)
                },
                back = ::back,
            )
        } else {
            PointerGestures(
                move = model::movePointer,
                button = { down ->
                    if (down) tick()
                    model.mouseButton(down)
                },
                scroll = model::scroll,
                back = ::back,
            )
        }
        try {
            awaitPointerEventScope {
                while (true) {
                    val wait = gestures.nextTime()?.let { (it - SystemClock.uptimeMillis()).coerceAtLeast(1) }
                    val event = if (wait == null) awaitPointerEvent() else withTimeoutOrNull(wait) { awaitPointerEvent() }
                    if (event == null) {
                        gestures.onTime(SystemClock.uptimeMillis())
                        continue
                    }
                    for (change in event.changes) {
                        val id = change.id.value
                        val x = change.position.x / density
                        val y = change.position.y / density
                        when {
                            change.changedToDownIgnoreConsumed() -> gestures.onDown(id, x, y, change.uptimeMillis)
                            change.changedToUpIgnoreConsumed() ->
                                // Already consumed = the system took the touch away; don't click.
                                if (change.isConsumed) gestures.onCancel() else gestures.onUp(id, change.uptimeMillis)
                            change.positionChangedIgnoreConsumed() -> gestures.onMove(id, x, y, change.uptimeMillis)
                        }
                        change.consume()
                    }
                    onFinger(event.changes.firstOrNull { it.pressed }?.position)
                }
            }
        } finally {
            gestures.onCancel()
            onFinger(null)
        }
    }
}
