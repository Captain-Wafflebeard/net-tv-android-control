package com.shizuku.nettvremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.Status

private val ADDRESS = Regex("""\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?""")

@Composable
fun ConnectScreen(model: RemoteViewModel, status: Status) {
    Surface(Modifier.fillMaxSize()) {
        when (status) {
            is Status.Connecting -> Waiting(
                title = "Connecting to ${status.address}",
                detail = null,
                onCancel = model::cancelConnecting,
            )
            is Status.WaitingForTv -> Waiting(
                title = "Now look at your TV",
                detail = "It asks “Allow USB debugging?”. Using the box's own remote or a USB mouse, " +
                    "tick “Always allow from this computer”, then choose OK.\n\n" +
                    "You only need to do this once.",
                onCancel = model::cancelConnecting,
            )
            else -> ChooseBox(model, (status as? Status.Disconnected)?.problem)
        }
    }
}

@Composable
private fun Waiting(title: String, detail: String?, onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(32.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (detail != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onCancel) { Text("Cancel") }
    }
}

@Composable
private fun ChooseBox(model: RemoteViewModel, problem: String?) {
    var typed by rememberSaveable { mutableStateOf(model.savedAddress.orEmpty()) }
    val address = typed.trim()
    val valid = ADDRESS.matches(address)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Connect to your NETTV box", style = MaterialTheme.typography.headlineMedium)
        if (problem != null) {
            Text(problem, color = MaterialTheme.colorScheme.error)
        }

        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Found on your Wi-Fi", Modifier.weight(1f))
            if (model.isSearching) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = model::search) { Text("Search again") }
            }
        }
        val found = model.foundBoxes.orEmpty()
        found.forEach { FoundBox(it) { model.connect(it) } }
        if (found.isEmpty()) {
            Hint(
                if (model.isSearching) {
                    "Searching…"
                } else {
                    "Nothing found. Is USB debugging enabled on the box, and is this phone on the same Wi-Fi?"
                },
            )
        }

        SectionTitle("Or enter its IP address", Modifier.padding(top = 12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("192.168.1.238") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { if (valid) model.connect(address) }),
            )
            Spacer(Modifier.width(12.dp))
            Button(onClick = { model.connect(address) }, enabled = valid) { Text("Connect") }
        }
        Hint("On the TV: Settings → Ethernet or Wi-Fi.")

        SectionTitle("First time?", Modifier.padding(top = 12.dp))
        Hint(
            "1. Plug a USB mouse into the box and open the system settings.\n" +
                "2. Open Developer options and turn on USB debugging.\n" +
                "3. Come back here and choose your box.",
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FoundBox(address: String, onClick: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tv, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Text(address, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("Connect", color = MaterialTheme.colorScheme.primary)
        }
    }
}
