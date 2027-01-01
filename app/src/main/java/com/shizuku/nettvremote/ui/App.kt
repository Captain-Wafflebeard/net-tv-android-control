package com.shizuku.nettvremote.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shizuku.nettvremote.Problem
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status
import com.shizuku.nettvremote.Tab

/** Wide phones and tablets: lines and keys stop growing here. */
val ContentWidth = 560.dp

@Composable
fun RemoteApp(model: RemoteViewModel) {
    val status by model.status.collectAsStateWithLifecycle()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.messages.collect {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Box {
            when {
                status == Status.NoAddress -> SetupScreen(model)
                status == Status.WaitingForTv -> WaitingScreen(model)
                settingsOpen -> SettingsScreen(model, status) { settingsOpen = false }
                else -> MainScreen(model, status) { settingsOpen = true }
            }
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 72.dp).widthIn(max = ContentWidth),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainScreen(model: RemoteViewModel, status: Status, onOpenSettings: () -> Unit) {
    var typing by rememberSaveable { mutableStateOf(false) }
    val keyboardOpen = typing && (model.tab == Tab.Remote || model.tab == Tab.Touchpad)
    BackHandler(enabled = keyboardOpen) { typing = false }
    BackHandler(enabled = !keyboardOpen && model.tab != Tab.Remote) { model.tab = Tab.Remote }

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth > maxHeight && maxHeight < 560.dp && !WindowInsets.isImeVisible
        // The phone's own keyboard needs the room more than the navigation does.
        val showNavigation = !keyboardOpen && !WindowInsets.isImeVisible

        @Composable
        fun Content(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.TopCenter) {
            val width = if (wide) Modifier else Modifier.widthIn(max = ContentWidth)
            when (model.tab) {
                Tab.Remote -> RemoteTab(model, width, wide, keyboardOpen) { typing = true }
                Tab.Touchpad -> TouchpadTab(model, status, width, wide, keyboardOpen) { typing = true }
                Tab.Apps -> AppsTab(model, status, width)
                Tab.Search -> SearchTab(model, width)
            }
        }

        if (wide) {
            Row(Modifier.fillMaxSize()) {
                if (showNavigation) Navigation(model.tab, vertical = true) { model.tab = it }
                Column(Modifier.weight(1f)) {
                    Header(status, onOpenSettings, minHeight = 44.dp)
                    ProblemCard(model, status, onOpenSettings)
                    Content(Modifier.weight(1f).fillMaxWidth())
                    if (keyboardOpen) KeyboardPanel(model) { typing = false }
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Header(status, onOpenSettings, minHeight = 56.dp)
                ProblemCard(model, status, onOpenSettings)
                Content(Modifier.weight(1f).fillMaxWidth())
                if (keyboardOpen) KeyboardPanel(model) { typing = false }
                if (showNavigation) Navigation(model.tab, vertical = false) { model.tab = it }
            }
        }
    }
}

@Composable
private fun Header(status: Status, onOpenSettings: () -> Unit, minHeight: Dp) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight).padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(status)
        Text(
            when (status) {
                is Status.Connected -> "Connected"
                is Status.Connecting -> if (status.again) "Reconnecting…" else "Connecting…"
                else -> "Not connected"
            },
            Modifier.weight(1f).padding(start = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Rounded.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusDot(status: Status) {
    val color by animateColorAsState(
        when (status) {
            is Status.Connected -> ConnectedGreen
            is Status.Failed -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        label = "status",
    )
    val dim = if (status is Status.Connecting) {
        val pulse = rememberInfiniteTransition(label = "pulse")
        pulse.animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse").value
    } else {
        1f
    }
    Box(Modifier.size(9.dp).alpha(dim).clip(CircleShape).background(color))
}

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.Remote -> Icons.Rounded.SettingsRemote
        Tab.Touchpad -> Icons.Rounded.TouchApp
        Tab.Apps -> Icons.Rounded.GridView
        Tab.Search -> Icons.Rounded.Search
    }

@Composable
private fun Navigation(selected: Tab, vertical: Boolean, onSelect: (Tab) -> Unit) {
    if (vertical) {
        Column(
            Modifier.fillMaxHeight().padding(vertical = 8.dp).selectableGroup(),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Tab.entries.forEach { NavigationItem(it, it == selected, Modifier.widthIn(min = 88.dp)) { onSelect(it) } }
        }
    } else {
        Row(
            Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                .selectableGroup(),
        ) {
            Tab.entries.forEach { NavigationItem(it, it == selected, Modifier.weight(1f)) { onSelect(it) } }
        }
    }
}

@Composable
private fun NavigationItem(tab: Tab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pill by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        tween(160),
        label = "tab",
    )
    Column(
        modifier.clip(KeyShape).selectable(selected, role = Role.Tab, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.clip(CircleShape).background(pill).padding(horizontal = 20.dp, vertical = 5.dp)) {
            Icon(
                tab.icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            tab.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What is wrong and what to do about it. Takes no room while everything works. */
@Composable
private fun ProblemCard(model: RemoteViewModel, status: Status, onOpenSettings: () -> Unit) {
    val problem = (status as? Status.Failed)?.problem ?: return
    val context = LocalContext.current
    val (title, advice) = when (problem) {
        Problem.NoWifi -> "Your phone isn't on Wi-Fi" to "Join the Wi-Fi that the TV box uses."
        Problem.Unreachable -> "Can't reach the TV box" to
            "Nothing answers at ${model.address}. Is the box switched on and on the same Wi-Fi? " +
            "If its address has changed, enter the new one."
        Problem.DebuggingOff -> "The TV box says no" to
            "It's on, but USB debugging is off. On the TV, open Settings → Developer options and turn it on."
        Problem.NotAnswering -> "The TV box is stuck" to
            "It can be reached, but its adb service doesn't answer. Unplug the box, wait ten seconds and " +
            "plug it back in. The app connects again by itself."
        Problem.NotAllowed -> "The TV hasn't allowed this phone" to
            "Try again, then choose OK on the TV with the box's own remote."
        Problem.Other -> "The connection failed" to "Try again. If it keeps failing, restart the TV box."
    }
    Column(
        Modifier
            .widthIn(max = ContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            advice,
            Modifier.padding(top = 4.dp, end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (problem == Problem.Unreachable) {
                TextButton(onClick = onOpenSettings) { Text("Change address") }
            } else if (problem == Problem.NoWifi) {
                TextButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } }) {
                    Text("Wi-Fi settings")
                }
            }
            TextButton(onClick = model::retry) { Text("Try again") }
        }
    }
}

/** The one main action of a page or card. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = KeyShape) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
