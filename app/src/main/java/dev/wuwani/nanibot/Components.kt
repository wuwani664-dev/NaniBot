package dev.wuwani.nanibot

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Little coloured dot + text. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    val c by animateColorAsState(color, label = "pill")
    Surface(shape = Sharp, color = Surface1, border = BorderStroke(1.dp, c.copy(alpha = 0.7f)), modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Box(Modifier.size(8.dp).background(c, Sharp))
            Spacer(Modifier.width(8.dp))
            Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, maxLines = 1)
        }
    }
}

/** Secondary button: outlined in [tone], no fill. */
@Composable
fun ActionButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, tone: Color = Accent, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, shape = Sharp,
        border = BorderStroke(1.dp, if (enabled) tone.copy(alpha = 0.65f) else Line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Surface1, contentColor = tone,
            disabledContainerColor = Surface1, disabledContentColor = Muted.copy(alpha = 0.6f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 15.sp, maxLines = 1)
    }
}

/**
 * Live keyboard: every letter you type is sent right away (deleting sends Backspace).
 * Special keys below. With [modifiers] on, Ctrl/Alt/Shift/Win can be held for the next key.
 */
@Composable
fun LiveKeyboard(
    onText: (String) -> Unit,
    onKey: (String, List<String>) -> Unit,
    keys: List<Pair<String, String>>,
    modifiers: Boolean,
    focus: FocusRequester = remember { FocusRequester() },
) {
    var value by remember { mutableStateOf("") }
    val held = remember { mutableStateOf(setOf<String>()) }

    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = { new ->
                    val old = value
                    if (held.value.isNotEmpty() && new.length == old.length + 1 && new.startsWith(old)) {
                        onKey(new.last().toString(), held.value.toList())  // e.g. Ctrl + c
                        held.value = emptySet()
                    } else if (new.startsWith(old)) {
                        val added = new.substring(old.length)
                        if (added.isNotEmpty()) onText(added)
                    } else if (old.startsWith(new)) {
                        repeat(old.length - new.length) { onKey("backspace", emptyList()) }
                    } else {
                        val common = old.commonPrefixWith(new)
                        repeat(old.length - common.length) { onKey("backspace", emptyList()) }
                        val added = new.substring(common.length)
                        if (added.isNotEmpty()) onText(added)
                    }
                    value = if (new.length > 40) "" else new
                },
                placeholder = { Text("Type here - it goes straight to the laptop") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None, autoCorrect = false,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { onKey("enter", emptyList()); value = "" }),
                shape = Sharp,
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            IconButton(onClick = { onKey("backspace", emptyList()) }) { Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace") }
            IconButton(onClick = { onKey("enter", emptyList()); value = "" }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardReturn, "Enter")
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (modifiers) {
                for (m in listOf("ctrl", "alt", "shift", "win")) {
                    NeonChip(selected = m in held.value, onClick = {
                        held.value = if (m in held.value) held.value - m else held.value + m
                    }, label = { Text(m.replaceFirstChar { it.uppercase() }) })
                }
            }
            for ((label, k) in keys) {
                NeonChip(selected = false, onClick = {
                    val parts = k.split("+")
                    onKey(parts.last(), held.value.toList() + parts.dropLast(1))
                    held.value = emptySet()
                }, label = { Text(label) })
            }
        }
    }
}
