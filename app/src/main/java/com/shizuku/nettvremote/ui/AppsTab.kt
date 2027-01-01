package com.shizuku.nettvremote.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.Installing
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status
import com.shizuku.nettvremote.TvApp
import com.shizuku.nettvremote.findYouTube

private const val SMARTTUBE_PAGE = "https://github.com/yuliskov/SmartTube/releases/latest"

@Composable
fun AppsTab(model: RemoteViewModel, status: Status, modifier: Modifier) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { file: Uri? ->
        if (file != null) model.install(file)
    }
    fun install() {
        try {
            picker.launch("application/vnd.android.package-archive")
        } catch (_: ActivityNotFoundException) {
            // A phone without any file picker; there is nothing to open.
        }
    }

    val apps = model.apps
    val pinned = model.pinned
    val others = apps.orEmpty().filter { it !in pinned }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(100.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fun line(key: String, content: @Composable () -> Unit) =
            item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

        line("title") {
            Row(Modifier.padding(start = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Apps", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                IconButton(onClick = { model.refreshApps() }, enabled = status is Status.Connected) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Read the apps again")
                }
                TextButton(onClick = ::install) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("Install APK", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        model.installing?.let { line("installing") { InstallProgress(it) } }
        when {
            apps == null -> line("loading") { Waiting(status) }
            apps.isEmpty() -> line("empty") {
                Message("No apps found", "The box didn't list any apps. Try reading them again.")
            }
            else -> {
                if (apps.findYouTube() == null) line("youtube") { YouTubeMissing(::install) }
                if (pinned.isNotEmpty()) {
                    line("pinned") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pinned.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { PinnedApp(model, it, Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                line("hint") {
                    Text(
                        "Hold an app to pin or unpin it.",
                        Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(others, key = { it.packageName }, contentType = { "app" }) { AppTile(model, it) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(model: RemoteViewModel, app: TvApp) {
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .clip(KeyShape)
            .combinedClickable(
                onClickLabel = "open on the TV",
                onLongClickLabel = "pin",
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    model.togglePin(app)
                },
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                model.launch(app)
            }
            .heightIn(min = 112.dp)
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppIcon(model.icons[app.packageName], app.label, 60.dp)
        Text(
            if (model.opening == app.packageName) "Opening…" else app.label,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Waiting(status: Status) {
    if (status is Status.Failed) {
        Message("No apps yet", "They appear here once the TV box has been reached.")
        return
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text("Reading the apps on your box…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An empty place, and what will fill it. */
@Composable
fun Message(title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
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
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun InstallProgress(installing: Installing) = Card {
    val progress = installing.progress
    Text(
        if (progress != null) "Copying to the box…" else "Installing…",
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        installing.fileName,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    if (progress != null) {
        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), trackColor = track, drawStopIndicator = {})
    } else {
        LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = track)
    }
}

@Composable
private fun YouTubeMissing(onInstall: () -> Unit) = Card {
    val links = LocalUriHandler.current
    Text("YouTube isn't on the box yet", style = MaterialTheme.typography.titleMedium)
    Text(
        "SmartTube is a YouTube app made for TV boxes. Download its APK on this phone, then install it on the box.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.offset(x = (-12).dp)) { // Lines up the words, not the buttons' invisible edges.
        TextButton(onClick = { runCatching { links.openUri(SMARTTUBE_PAGE) } }) { Text("Download page") }
        TextButton(onClick = onInstall) { Text("Choose the APK") }
    }
}
