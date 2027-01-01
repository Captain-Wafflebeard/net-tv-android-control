package com.shizuku.nettvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.RemoteViewModel

/** The very first start, if no address was built in. */
@Composable
fun SetupScreen(model: RemoteViewModel) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text("Set up once, then just open it", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Step(1, "Turn on USB debugging", "On the TV, open the system settings with a USB mouse. Under Developer options, turn on USB debugging.")
            Step(2, "Join the same Wi-Fi", "This phone and the TV box have to be on the same network.")
            Step(3, "Enter the box's address", "It's on the TV under Settings → Ethernet or Wi-Fi. The app remembers it.")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { AddressEditor(model, "", "Connect") }
        }
    }
}

@Composable
private fun Step(number: Int, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
            Note(text)
        }
    }
}

/** While the TV shows its question, this shows what to do there. */
@Composable
fun WaitingScreen(model: RemoteViewModel) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        TvQuestion()
        Text(
            "Now look at your TV",
            Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            "It asks “Allow USB debugging?”. With the box's own remote or a USB mouse, tick " +
                "“Always allow from this computer” and choose OK.",
            Modifier.widthIn(max = 380.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Note("You only have to do this once.")
        TextButton(onClick = model::stopWaiting) { Text("Cancel") }
    }
}

/** A small drawing of the question on the TV. */
@Composable
private fun TvQuestion() {
    val line = MaterialTheme.colorScheme.outline
    val light = MaterialTheme.colorScheme.primary
    Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.width(248.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(3.dp, line, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.width(158.dp).clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Line(110, MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(light), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Line(84, line)
                }
                Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp)).background(light).padding(horizontal = 14.dp, vertical = 3.dp)) {
                    Text("OK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        Box(Modifier.size(64.dp, 10.dp).background(line))
        Box(Modifier.size(120.dp, 4.dp).clip(CircleShape).background(line))
    }
}

@Composable
private fun Line(width: Int, color: Color) {
    Box(Modifier.width(width.dp).height(5.dp).clip(CircleShape).background(color))
}
