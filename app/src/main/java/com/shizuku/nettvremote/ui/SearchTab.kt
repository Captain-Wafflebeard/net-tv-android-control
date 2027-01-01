package com.shizuku.nettvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Sent
import com.shizuku.nettvremote.links.Target
import com.shizuku.nettvremote.links.TvLink
import com.shizuku.nettvremote.links.bestTarget
import com.shizuku.nettvremote.links.parseTvLink
import com.shizuku.nettvremote.links.urlFor

/** One box for everything that can be looked up or opened. It sits at the bottom, near the thumb. */
@Composable
fun SearchTab(model: RemoteViewModel, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val link = remember(model.draft) { parseTvLink(model.draft) }
    // The user's own choice only counts for what is in the box now.
    var chosen by remember(model.draft) { mutableStateOf<Target?>(null) }
    val target = chosen?.takeIf { link.urlFor(it) != null } ?: link.bestTarget

    fun send() {
        if (link.urlFor(target) == null) return
        focus.clearFocus()
        model.open(link, target)
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
        Row(Modifier.padding(start = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Search", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            if (model.history.isNotEmpty()) {
                TextButton(onClick = model::clearHistory) { Text("Clear history") }
            }
        }
        if (model.history.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Message(
                    "Find it here, watch it there",
                    "Write a search in any language, or paste a link. You can also share a link to NETTV Remote " +
                        "from YouTube or your browser.",
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(model.history, key = { it }) { HistoryLine(it) { model.draft = it } }
            }
        }
        model.sent?.let { SentCard(model, it) }
        if (link != TvLink.Empty) Destination(model, link, target) { chosen = it }
        Row(
            Modifier.padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchField(model, Modifier.weight(1f), ::send)
            TvButton(
                "Open on the TV", ::send, Modifier.size(56.dp),
                color = MaterialTheme.colorScheme.primary,
                litColor = MaterialTheme.colorScheme.onPrimaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null) }
        }
    }
}

@Composable
private fun SearchField(model: RemoteViewModel, modifier: Modifier, onSend: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    OutlinedTextField(
        value = model.draft,
        onValueChange = { model.draft = it },
        modifier = modifier,
        placeholder = { Text("Search or link", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        shape = KeyShape,
        colors = fieldColors(),
        trailingIcon = {
            if (model.draft.isEmpty()) {
                IconButton(onClick = { model.draft = clipboard.getText()?.text?.trim().orEmpty() }) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                }
            } else {
                IconButton(onClick = { model.draft = "" }) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear the text")
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onSend() }),
    )
}

/** What the text is and where it will open, before it is sent. */
@Composable
private fun Destination(model: RemoteViewModel, link: TvLink, target: Target, onChoose: (Target) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            when (link) {
                TvLink.NotAllowed -> "Only web links (http and https) can be opened on the TV."
                is TvLink.Web -> "Website: opens in Firefox"
                is TvLink.Search -> "Search: opens in ${model.nameOf(target)}"
                is TvLink.YouTube -> when (link.kind) {
                    TvLink.YouTube.Kind.Video -> if ("&t=" in link.url) "Video, from its start time" else "Video"
                    TvLink.YouTube.Kind.Playlist -> "Playlist"
                    TvLink.YouTube.Kind.Channel -> "Channel"
                    TvLink.YouTube.Kind.Home -> "YouTube"
                } + ": opens in ${model.nameOf(target)}"
                TvLink.Empty -> ""
            },
            Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (link == TvLink.NotAllowed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (link != TvLink.NotAllowed) {
            Choice(
                Target.entries, target, model::nameOf, onChoose, Modifier.fillMaxWidth(),
                enabled = { link.urlFor(it) != null },
            )
        }
    }
}

/** What became of the last one, and a way to send it to the other app after all. */
@Composable
private fun SentCard(model: RemoteViewModel, sent: Sent) {
    val other = Target.entries.first { it != sent.target }
    val name = model.nameOf(sent.target)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(KeyShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when (sent.state) {
                Sent.State.Sending -> "Opening in $name…"
                Sent.State.Opened -> "Opened in $name"
                Sent.State.Failed -> "Not opened"
            },
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (sent.state == Sent.State.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (sent.state == Sent.State.Failed) {
            TextButton(onClick = { model.open(sent.link, sent.target) }) { Text("Try again") }
        } else if (sent.link.urlFor(other) != null) {
            TextButton(onClick = { model.open(sent.link, other) }) { Text("Use ${model.nameOf(other)}") }
        }
    }
}

@Composable
private fun HistoryLine(text: String, onClick: () -> Unit) {
    val link = remember(text) { parseTvLink(text) }
    Row(
        Modifier.fillMaxWidth().clip(KeyShape).clickable(onClickLabel = "use again", onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            when (link) {
                is TvLink.YouTube -> Icons.Rounded.PlayArrow
                is TvLink.Web -> Icons.Rounded.Language
                else -> Icons.Rounded.History
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text.removePrefix("https://").removePrefix("www."),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
