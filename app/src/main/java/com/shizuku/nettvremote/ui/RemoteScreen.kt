package com.shizuku.nettvremote.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.Installing
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status
import com.shizuku.nettvremote.TvApp
import com.shizuku.nettvremote.TvKey
import com.shizuku.nettvremote.findNettv

/** The YouTube app for TV boxes that the NETTV guide recommends. */
private const val SMARTTUBE_PAGE = "https://github.com/yuliskov/SmartTubeNext/releases"

private enum class Tab(val label: String, val icon: ImageVector) {
    Remote("Remote", Icons.Rounded.Gamepad),
    Apps("Apps", Icons.Rounded.Apps),
    Type("Type", Icons.Rounded.Keyboard),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteScreen(model: RemoteViewModel, status: Status.Connected) {
    var tab by rememberSaveable { mutableStateOf(Tab.Remote) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.messages.collect {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it)
        }
    }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { file ->
        if (file != null) {
            tab = Tab.Apps
            model.install(file)
        }
    }
    fun chooseApk() {
        try {
            apkPicker.launch("application/vnd.android.package-archive")
        } catch (_: ActivityNotFoundException) {
            // A phone without any file picker; nothing to show.
        }
    }
    if (model.youTubeMissing) {
        YouTubeMissingDialog(onDismiss = model::dismissYouTubeMissing, onChooseApk = ::chooseApk)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF4CC38A)))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(status.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                status.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Refresh app list") },
                            onClick = { menuOpen = false; model.refreshApps() },
                        )
                        DropdownMenuItem(
                            text = { Text("Use another box") },
                            onClick = { menuOpen = false; model.disconnect() },
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (tab == Tab.Apps && model.installing == null) {
                ExtendedFloatingActionButton(
                    text = { Text("Install APK") },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    onClick = ::chooseApk,
                )
            }
        },
    ) { padding ->
        when (tab) {
            Tab.Remote -> RemoteTab(model, padding)
            Tab.Apps -> Column(Modifier.padding(padding)) {
                model.installing?.let { InstallProgress(it) }
                AppsTab(model)
            }
            Tab.Type -> TypeTab(model, padding)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoteTab(model: RemoteViewModel, padding: PaddingValues) {
    var askPower by remember { mutableStateOf(false) }
    var showNumbers by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        // Everything except the arrow ring needs about 420 dp; the ring gets the rest.
        val padSize = minOf(maxWidth - 72.dp, maxHeight - 420.dp).coerceIn(190.dp, 300.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            ButtonRow {
                LabelledButton(Icons.Rounded.PowerSettingsNew, "Power") { askPower = true }
                LabelledButton(Icons.Rounded.Dialpad, "Numbers") { showNumbers = true }
                LabelledButton(Icons.Rounded.Settings, "Settings", onPress = model::openSettings)
            }
            Spacer(Modifier.height(8.dp))
            DirectionPad(padSize, model::press)
            Spacer(Modifier.height(8.dp))
            ButtonRow {
                LabelledButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { model.press(TvKey.Back) }
                LabelledButton(Icons.Rounded.Home, "Home") { model.press(TvKey.Home) }
                LabelledButton(Icons.Rounded.Menu, "Menu") { model.press(TvKey.Menu) }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Rocker(
                    "VOL", "Volume up", "Volume down",
                    { model.press(TvKey.VolumeUp) }, { model.press(TvKey.VolumeDown) },
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaButton(Icons.Rounded.FastRewind, "Rewind", repeats = true) { model.press(TvKey.Rewind) }
                        MediaButton(Icons.Rounded.PlayArrow, "Play or pause") { model.press(TvKey.PlayPause) }
                        MediaButton(Icons.Rounded.FastForward, "Fast forward", repeats = true) {
                            model.press(TvKey.FastForward)
                        }
                    }
                    MediaButton(Icons.AutoMirrored.Rounded.VolumeOff, "Mute") { model.press(TvKey.Mute) }
                }
                Rocker(
                    "CH", "Channel up", "Channel down",
                    { model.press(TvKey.ChannelUp) }, { model.press(TvKey.ChannelDown) },
                    Icons.Rounded.KeyboardArrowUp, Icons.Rounded.KeyboardArrowDown,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppShortcut("YouTube", Icons.Rounded.PlayArrow, YouTubeRed, Modifier.weight(1f), model::openYouTube)
                model.apps?.findNettv()?.let { app ->
                    AppShortcut(
                        "NETTV", Icons.Rounded.LiveTv, MaterialTheme.colorScheme.surfaceContainerHigh,
                        Modifier.weight(1f),
                    ) { model.launch(app) }
                }
            }
        }
    }

    if (askPower) {
        AlertDialog(
            onDismissRequest = { askPower = false },
            title = { Text("Turn the box off?") },
            text = {
                Text(
                    "Many boxes leave the Wi-Fi when they are off. If yours does, only its own remote " +
                        "can turn it back on.",
                )
            },
            confirmButton = {
                Button(onClick = { askPower = false; model.press(TvKey.Power) }) { Text("Press power") }
            },
            dismissButton = { TextButton(onClick = { askPower = false }) { Text("Cancel") } },
        )
    }
    if (showNumbers) {
        ModalBottomSheet(onDismissRequest = { showNumbers = false }) { NumberPad(model::press) }
    }
}

@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { content() }
}

@Composable
private fun MediaButton(icon: ImageVector, description: String, repeats: Boolean = false, onPress: () -> Unit) {
    RemoteButton(description, onPress, Modifier.size(48.dp), repeats) { Icon(icon, contentDescription = null) }
}

@Composable
private fun AppShortcut(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    onPress: () -> Unit,
) {
    RemoteButton(
        "Open $label", onPress, modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        color = color,
        pressedColor = color.copy(alpha = 0.7f),
        contentColor = Color.White,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NumberPad(onKey: (TvKey) -> Unit) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        @Composable
        fun Digit(number: Int) = RemoteButton("$number", { onKey(TvKey.digit(number)) }, Modifier.size(72.dp)) {
            Text("$number", style = MaterialTheme.typography.headlineSmall)
        }
        for (row in listOf(1..3, 4..6, 7..9)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { Digit(it) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            RemoteButton("Delete", { onKey(TvKey.Backspace) }, Modifier.size(72.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null)
            }
            Digit(0)
            RemoteButton("OK", { onKey(TvKey.Ok) }, Modifier.size(72.dp)) {
                Text("OK", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AppsTab(model: RemoteViewModel) {
    val apps = model.apps
    if (apps.isNullOrEmpty()) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (apps == null) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Reading the apps on your box…")
            } else {
                Text("No apps found on the box.")
                TextButton(onClick = model::refreshApps) { Text("Try again") }
            }
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = Modifier.fillMaxSize(),
        // Extra room at the end so the Install button never covers the last row.
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(apps, key = { it.packageName }) { app ->
            AppTile(app, model.icons[app.packageName]) { model.launch(app) }
        }
    }
}

@Composable
private fun InstallProgress(installing: Installing) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
        val progress = installing.progress
        Text(
            if (progress != null) "Copying ${installing.fileName} to the box…" else "Installing ${installing.fileName}…",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun YouTubeMissingDialog(onDismiss: () -> Unit, onChooseApk: () -> Unit) {
    val links = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("YouTube isn't on the box yet") },
        text = {
            Text(
                "SmartTube is a YouTube app made for TV boxes. Download its APK on this phone, " +
                    "then choose the file here to install it on the box.",
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onChooseApk() }) { Text("Choose APK") }
        },
        dismissButton = {
            TextButton(onClick = { runCatching { links.openUri(SMARTTUBE_PAGE) } }) { Text("Download") }
        },
    )
}

@Composable
private fun AppTile(app: TvApp, icon: ImageBitmap?, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Open on TV", onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, Modifier.size(56.dp))
        } else {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
            }
        }
        Text(
            app.label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TypeTab(model: RemoteViewModel, padding: PaddingValues) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() {
        model.type(text)
        text = ""
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Type on the TV", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Open a search box on the TV first, then write here.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.replace('\n', ' ') },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Text to send") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        Button(onClick = ::send, enabled = text.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Send to TV")
        }
        ButtonRow {
            LabelledButton(Icons.AutoMirrored.Rounded.Backspace, "Delete") { model.press(TvKey.Backspace) }
            LabelledButton(Icons.AutoMirrored.Rounded.KeyboardReturn, "Enter") { model.press(TvKey.Enter) }
            LabelledButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { model.press(TvKey.Back) }
        }
    }
}
