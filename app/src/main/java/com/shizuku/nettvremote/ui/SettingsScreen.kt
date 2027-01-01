package com.shizuku.nettvremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.BuildConfig
import com.shizuku.nettvremote.Mouse
import com.shizuku.nettvremote.MouseMethod
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status
import java.util.Locale

/** An IPv4 address, with a port if it isn't the usual one. */
fun isBoxAddress(text: String): Boolean {
    val parts = text.substringBefore(':').split('.')
    val port = text.substringAfter(':', "5555").toIntOrNull()
    return parts.size == 4 && parts.all { part -> part.length in 1..3 && part.all(Char::isDigit) && part.toInt() <= 255 } &&
        port != null && port in 1..65535
}

@Composable
fun SettingsScreen(model: RemoteViewModel, status: Status, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = ContentWidth).fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Settings", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
        Column(
            Modifier.widthIn(max = ContentWidth).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("TV box") {
                Note(
                    when (status) {
                        is Status.Connected -> "Connected to ${status.name} at ${model.address}."
                        is Status.Connecting -> "Connecting to ${model.address}…"
                        else -> "Not connected."
                    } + " The address is kept until you change it.",
                )
                AddressEditor(model, model.address.orEmpty(), "Save and connect")
            }
            Section("Touchpad") {
                Text("Pointer speed", style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val speed = "%.1f×".format(Locale.ROOT, model.pointerSpeed)
                    Slider(
                        value = model.pointerSpeed,
                        onValueChange = model::changePointerSpeed,
                        modifier = Modifier.weight(1f).semantics {
                            contentDescription = "Pointer speed"
                            stateDescription = speed
                        },
                        valueRange = 0.4f..3f,
                        colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                    Text(speed, style = MaterialTheme.typography.titleMedium)
                }
                Text("How the pointer works", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
                Note(
                    when (val mouse = model.mouse) {
                        is Mouse.Ready -> "In use now: ${nameOf(mouse.method)}."
                        Mouse.Unavailable -> "The chosen way didn't work on this box."
                        else -> "If the pointer doesn't move, try another one."
                    },
                )
                for (method in listOf(null) + MouseMethod.entries.filter { it.hasPointer }) {
                    Option(nameOf(method), describe(method), model.mouseMethod == method) { model.chooseMouseMethod(method) }
                }
            }
            Section("Keyboard") {
                Row(
                    Modifier.fillMaxWidth().clip(KeyShape)
                        .toggleable(model.liveTyping, role = Role.Switch, onValueChange = model::chooseLiveTyping),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Type live", style = MaterialTheme.typography.bodyLarge)
                        Note("Letters appear on the TV as you type. Off: write everything first, then send it.")
                    }
                    Switch(
                        model.liveTyping, onCheckedChange = null,
                        colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                }
            }
            Note(
                "NETTV Remote ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                    "Font: Lexend, SIL Open Font License 1.1",
                Modifier.padding(8.dp),
            )
        }
    }
}

private fun nameOf(method: MouseMethod?): String = when (method) {
    null -> "Automatic"
    MouseMethod.Virtual -> "Virtual mouse"
    MouseMethod.BuiltIn -> "The box's own input device"
    MouseMethod.Drawn -> "Drawn pointer"
    MouseMethod.Invisible -> "No visible pointer"
}

private fun describe(method: MouseMethod?): String = when (method) {
    null -> "Uses the first one that works."
    MouseMethod.Virtual -> "Best, but many boxes don't allow it."
    MouseMethod.BuiltIn -> "Needs a device that can move and click."
    MouseMethod.Drawn -> "The app draws the pointer itself."
    MouseMethod.Invisible -> ""
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        content()
    }
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Option(title: String, text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(KeyShape).selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected, onClick = null, Modifier.padding(start = 4.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Note(text)
        }
    }
}

/** Typing the address or letting the phone look for the box. */
@Composable
fun AddressEditor(model: RemoteViewModel, start: String, action: String) {
    val focus = LocalFocusManager.current
    var typed by rememberSaveable(start) { mutableStateOf(start) }
    val address = typed.trim()
    val valid = isBoxAddress(address)
    fun save() {
        if (!valid) return
        focus.clearFocus()
        model.changeAddress(address)
    }
    Text("IP address", style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "IP address of the TV box" },
        placeholder = { Text("192.168.1.135") },
        supportingText = if (address.isNotEmpty() && !valid) {
            { Text("Four numbers with dots, like 192.168.1.135") }
        } else {
            null
        },
        isError = address.isNotEmpty() && !valid,
        singleLine = true,
        shape = KeyShape,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MainButton(action, enabled = valid, onClick = ::save)
        if (model.isSearching) {
            CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp), strokeWidth = 3.dp)
        } else {
            TextButton(onClick = model::search) { Text("Find it for me") }
        }
    }
    val found = model.foundBoxes
    if (found != null && !model.isSearching) {
        if (found.isEmpty()) {
            Note("No box found on this Wi-Fi. Is it on, with USB debugging enabled?")
        }
        for (box in found) {
            Row(
                Modifier.fillMaxWidth().clip(KeyShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        typed = box
                        model.changeAddress(box)
                    }
                    .heightIn(min = 56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(box, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Box { Text("Use", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}
