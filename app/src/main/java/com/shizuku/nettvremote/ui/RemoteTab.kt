package com.shizuku.nettvremote.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.TvApp
import com.shizuku.nettvremote.TvKey

private val Gap = 10.dp

@Composable
fun RemoteTab(model: RemoteViewModel, modifier: Modifier, wide: Boolean, typing: Boolean, onType: () -> Unit) {
    var moreOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val height = maxHeight
        val width = maxWidth
        when {
            // The phone's keyboard is open: only the arrows still fit.
            typing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DirectionPad(min(width, height - 8.dp).coerceIn(120.dp, 260.dp), model)
            }
            wide -> Row(
                Modifier.fillMaxSize().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DirectionPad(min(width * 0.45f, height - 8.dp).coerceIn(150.dp, 320.dp), model)
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Gap, Alignment.CenterVertically),
                ) {
                    PinnedApps(model)
                    PlaybackKeys(model) { moreOpen = true }
                    MainKeys(model, onType)
                }
            }
            else -> Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                PinnedApps(model)
                // The rows around the ring need about 250 dp; the ring gets the rest. Room left
                // over goes above it, which keeps it where the thumb is.
                val ring = min(width - 24.dp, height - 250.dp).coerceIn(190.dp, 330.dp)
                Column(
                    Modifier.padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Gap),
                ) {
                    DirectionPad(ring, model, Modifier.padding(vertical = ((height - ring - 250.dp) / 3).coerceIn(2.dp, 28.dp)))
                    PlaybackKeys(model) { moreOpen = true }
                    MainKeys(model, onType)
                }
            }
        }
    }
    if (moreOpen) MoreSheet(model) { moreOpen = false }
}

/** Back, Home and the keyboard: at the same place on the remote and on the touchpad. */
@Composable
fun MainKeys(model: RemoteViewModel, onType: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) { MainKeys(model, onType) { Modifier.weight(1f) } }
}

@Composable
fun MainKeys(model: RemoteViewModel, onType: () -> Unit, size: () -> Modifier) {
    LabelledKey(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size()) {
        model.press(TvKey.Back)
    }
    LabelledKey(Icons.Rounded.Home, "Home", size()) { model.press(TvKey.Home) }
    LabelledKey(Icons.Rounded.Keyboard, "Keyboard", size(), onPress = onType)
}

@Composable
private fun PlaybackKeys(model: RemoteViewModel, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap)) {
        VolumeKey(model, Modifier.weight(1f))
        TvButton("Play or pause", { model.press(TvKey.PlayPause) }, Modifier.size(72.dp, 64.dp)) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, Modifier.size(30.dp))
        }
        TvButton("More keys", onMore, Modifier.size(72.dp, 64.dp)) {
            Icon(Icons.Rounded.MoreHoriz, contentDescription = null)
        }
    }
}

@Composable
private fun PinnedApps(model: RemoteViewModel) {
    val pinned = model.pinned
    if (pinned.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().then(
            if (pinned.size > 2) Modifier.horizontalScroll(rememberScrollState()) else Modifier,
        ),
        horizontalArrangement = Arrangement.spacedBy(Gap),
    ) {
        for (app in pinned) {
            PinnedApp(model, app, if (pinned.size > 2) Modifier.widthIn(min = 140.dp, max = 200.dp) else Modifier.weight(1f))
        }
    }
}

/** Opens on lifting the finger, unlike the keys, so that the row can be scrolled and held. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinnedApp(model: RemoteViewModel, app: TvApp, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(KeyShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClickLabel = "open on the TV",
                onLongClickLabel = "unpin",
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    model.togglePin(app)
                },
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                model.launch(app)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val text = if (model.opening == app.packageName) "Opening…" else app.label
        AppIcon(model.icons[app.packageName], app.label, 40.dp)
        FitText(text, MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun AppIcon(icon: ImageBitmap?, label: String, size: Dp) {
    if (icon != null) {
        Image(icon, contentDescription = null, Modifier.size(size).clip(RoundedCornerShape(size / 4)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size / 4))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.take(1).uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** Everything that is only needed now and then. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(model: RemoteViewModel, onClose: () -> Unit) {
    var askPower by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        MoreKeys(model, onPower = { askPower = true })
    }
    if (askPower) {
        AlertDialog(
            onDismissRequest = { askPower = false },
            title = { Text("Turn the TV box off?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text("A box that is off may leave the Wi-Fi. Then only its own remote can turn it back on.")
            },
            confirmButton = {
                TextButton(onClick = {
                    askPower = false
                    onClose()
                    model.press(TvKey.Power)
                }) { Text("Turn off") }
            },
            dismissButton = { TextButton(onClick = { askPower = false }) { Text("Cancel") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
fun MoreKeys(model: RemoteViewModel, onPower: () -> Unit) {
    @Composable
    fun Line(content: @Composable RowScope.() -> Unit) =
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

    @Composable
    fun RowScope.Digit(number: Int) = TvButton(
        "$number", { model.press(TvKey.digit(number)) }, Modifier.weight(1f).height(56.dp),
    ) { Text("$number", style = MaterialTheme.typography.titleLarge) }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Line {
            LabelledKey(Icons.AutoMirrored.Rounded.VolumeOff, "Mute", Modifier.weight(1f)) { model.press(TvKey.Mute) }
            LabelledKey(Icons.Rounded.FastRewind, "Rewind", Modifier.weight(1f), { model.repeat(TvKey.Rewind) }) {
                model.press(TvKey.Rewind)
            }
            LabelledKey(Icons.Rounded.FastForward, "Forward", Modifier.weight(1f), { model.repeat(TvKey.FastForward) }) {
                model.press(TvKey.FastForward)
            }
            LabelledKey(Icons.Rounded.Menu, "Menu", Modifier.weight(1f)) { model.press(TvKey.Menu) }
        }
        Line {
            LabelledKey(Icons.Rounded.KeyboardArrowDown, "Channel −", Modifier.weight(1f), { model.repeat(TvKey.ChannelDown) }) {
                model.press(TvKey.ChannelDown)
            }
            LabelledKey(Icons.Rounded.KeyboardArrowUp, "Channel +", Modifier.weight(1f), { model.repeat(TvKey.ChannelUp) }) {
                model.press(TvKey.ChannelUp)
            }
            LabelledKey(Icons.Rounded.Tune, "TV settings", Modifier.weight(1f), onPress = model::openTvSettings)
            LabelledKey(Icons.Rounded.PowerSettingsNew, "Power", Modifier.weight(1f), onPress = onPower)
        }
        Box(Modifier.height(4.dp))
        for (numbers in listOf(1..3, 4..6, 7..9)) Line { numbers.forEach { Digit(it) } }
        Line {
            TvButton("Delete", { model.press(TvKey.Backspace) }, Modifier.weight(1f).height(56.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null)
            }
            Digit(0)
            TvButton("OK", { model.press(TvKey.Ok) }, Modifier.weight(1f).height(56.dp)) {
                Text("OK", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
