package com.shizuku.nettvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.shizuku.nettvremote.RemoteViewModel
import com.shizuku.nettvremote.TvKey
import com.shizuku.nettvremote.input.readyToSend

/** Typing on the TV, below the arrows or the touchpad and above the phone's own keyboard. */
@Composable
fun KeyboardPanel(model: RemoteViewModel, onClose: () -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue()) }
    val focus = remember { FocusRequester() }
    val live = model.liveTyping
    LaunchedEffect(Unit) {
        model.startNewText()
        focus.requestFocus()
    }

    fun enter() {
        if (live) {
            model.typeLive(field.text)
            model.typeEnter()
        } else if (field.text.isNotEmpty()) {
            model.typeWhole(field.text)
        } else {
            model.typeEnter()
        }
        field = TextFieldValue()
    }

    Column(
        Modifier
            .widthIn(max = ContentWidth)
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = field,
                onValueChange = {
                    field = it
                    if (live) {
                        val composing = it.composition?.let { range -> range.min until range.max }
                        model.typeLive(readyToSend(it.text, composing))
                    }
                },
                modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent {
                    // With nothing left on the phone, Backspace goes on deleting on the TV.
                    val deleting = it.key == Key.Backspace && it.type == KeyEventType.KeyDown && field.text.isEmpty()
                    if (deleting) model.typeBackspace()
                    deleting
                },
                placeholder = { Text(if (live) "Type on the TV" else "Write, then send") },
                singleLine = true,
                shape = KeyShape,
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = if (live) ImeAction.Go else ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onAny = { enter() }),
            )
            TvButton(
                if (live || field.text.isEmpty()) "Enter" else "Send to the TV", ::enter, Modifier.size(56.dp),
                color = MaterialTheme.colorScheme.primary,
                litColor = MaterialTheme.colorScheme.onPrimaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    if (live || field.text.isEmpty()) Icons.AutoMirrored.Rounded.KeyboardReturn else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Choice(
                listOf(true, false), live, { if (it) "As I type" else "All at once" },
                {
                    model.chooseLiveTyping(it)
                    field = TextFieldValue()
                },
                Modifier.weight(1f),
            )
            TvButton("Delete on the TV", { model.press(TvKey.Backspace) }, Modifier.size(56.dp), { model.repeat(TvKey.Backspace) }) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null)
            }
            TvButton("Close the keyboard", onClose, Modifier.size(56.dp)) {
                Icon(Icons.Rounded.KeyboardHide, contentDescription = null)
            }
        }
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
)
