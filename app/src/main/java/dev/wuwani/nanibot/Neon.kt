package dev.wuwani.nanibot

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The faint background grid. */
fun Modifier.neonGrid(): Modifier = drawWithCache {
    val step = 40.dp.toPx()
    val w = 1.dp.toPx()
    onDrawBehind {
        var x = 0f
        while (x < size.width) { drawLine(GridLine, Offset(x, 0f), Offset(x, size.height), w); x += step }
        var y = 0f
        while (y < size.height) { drawLine(GridLine, Offset(0f, y), Offset(size.width, y), w); y += step }
    }
}

/** One line that gets drawn smaller when it is too wide, instead of being cut off. */
fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val scale = if (p.width > constraints.maxWidth) constraints.maxWidth.toFloat() / p.width else 1f
    layout(constraints.constrainWidth(p.width), p.height) {
        if (scale == 1f) p.place(0, 0)
        else p.placeWithLayer(0, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0.5f) }
    }
}

/** A fixed width that grows with the phone's text size. */
@Composable
fun Dp.withText(): Dp = this * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/** Orbitron heading with the magenta slashes. */
@Composable
fun NeonTitle(text: String, modifier: Modifier = Modifier, size: TextUnit = 22.sp) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = Magenta)) { append("//\u00A0") }
        append(text.uppercase())
    }, modifier = if (' ' in text) modifier else modifier.shrinkToFit(), color = Accent, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold,
        fontSize = size, lineHeight = size * 1.25f, letterSpacing = 1.5.sp)
}

/**
 * Big angled button with a breathing glow: [Good] for Start, [Bad] for Stop.
 * [glowing] off = no glow at all. The glow is only redrawn (no recomposition), and stands still when Android's animations are off.
 */
@Composable
fun NeonButton(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, glowing: Boolean = true) {
    val glow = if (enabled && glowing) rememberInfiniteTransition(label = "glow").animateFloat(
        initialValue = 0.35f, targetValue = 1f, label = "glow",
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse)) else null
    val ink = if (enabled) OnAccent else Muted
    Row(
        modifier
            .drawBehind {
                val g = glow?.value ?: return@drawBehind
                val outline = Angled.createOutline(size, layoutDirection, this)
                for (i in 1..6) drawOutline(outline, color, alpha = 0.10f * g, style = Stroke(width = (i * 4).dp.toPx()))
            }
            .heightIn(min = 48.dp)
            .clip(Angled)
            .background(if (enabled) color else Surface2)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(8.dp)) }
        Text(text.uppercase(), color = ink, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
            letterSpacing = 1.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = if (' ' in text) Modifier else Modifier.shrinkToFit())  // one word never breaks in half
    }
}

/** Option chip: magenta outline when picked. */
@Composable
fun NeonChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean = true) {
    FilterChip(selected = selected, onClick = onClick, label = label, enabled = enabled, shape = Sharp,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = Muted, selectedContainerColor = MagentaSoft, selectedLabelColor = MagentaText),
        border = FilterChipDefaults.filterChipBorder(enabled = enabled, selected = selected,
            borderColor = LineControl, selectedBorderColor = Magenta,
            disabledBorderColor = Line, disabledSelectedBorderColor = Magenta.copy(alpha = 0.4f),
            borderWidth = 1.dp, selectedBorderWidth = 1.dp))
}

/** HUD tile: small label, big Orbitron number, thin bar ([bar] 0..1, null = no bar). */
@Composable
fun HudTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, bar: Float? = null) {
    Column(modifier.background(Surface1).border(1.dp, Line).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label.uppercase(), color = Muted, fontSize = 12.sp, letterSpacing = 2.sp, maxLines = 1, modifier = Modifier.shrinkToFit())
        Text(value, color = color, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1,
            modifier = Modifier.shrinkToFit())
        if (bar != null) {
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).background(Surface2)) {
                Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).fillMaxHeight().background(color))
            }
        }
    }
}

/** Two HUD tiles side by side, equally wide and tall. */
@Composable
fun HudPair(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        left(Modifier.weight(1f).fillMaxHeight())
        right(Modifier.weight(1f).fillMaxHeight())
    }
}

/** The smaller numbers under the HUD tiles. */
@Composable
fun SmallStat(label: String, value: String, modifier: Modifier = Modifier, color: Color = Ink) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = color, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

class Stat(val label: String, val value: String, val color: Color = Ink)

/** Small stats in 3 equal columns, or 2 on a narrow screen or with large text. */
@Composable
fun StatGrid(stats: List<Stat>, modifier: Modifier = Modifier) {
    val columns = if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 330f) 2 else 3
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in stats.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in row) SmallStat(s.label, s.value, Modifier.weight(1f), s.color)
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Small spaced-out section heading with a line running to the edge. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(48.dp).height(1.dp).background(LineBright))
    }
}

/** Square outlined icon button. */
@Composable
fun NeonIconButton(icon: ImageVector, description: String, tone: Color = Accent, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).padding(2.dp).background(Surface2).border(1.dp, tone.copy(alpha = 0.65f))
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(22.dp), tint = tone)
    }
}

/** Tabs: the open one is cyan with a magenta underline. */
@Composable
fun NeonTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Surface1).border(1.dp, Line)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(Modifier.weight(1f).height(48.dp)
                .background(if (on) AccentSoft else Color.Transparent)
                .drawBehind {
                    val h = 2.dp.toPx()
                    if (on) drawRect(Magenta, Offset(0f, size.height - h), Size(size.width, h))
                }
                .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }), contentAlignment = Alignment.Center) {
                Text(label.uppercase(), color = if (on) Accent else Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp).shrinkToFit())
            }
        }
    }
}

private val logTime = Regex("""^\s*\[?(\d{4}-\d\d-\d\d[ T])?\d{1,2}:\d\d(:\d\d)?([.,]\d+)?\]?""")
private val logBadLine = Regex("""\b(error|exception|traceback|failed|critical)\b""", RegexOption.IGNORE_CASE)
private val logNotBad = Regex("""\b(no|0|without) (errors?|exceptions?|failed)\b""", RegexOption.IGNORE_CASE)
private val logWords = listOf(
    Regex("""\b(won|wins?|victory|cleared|success(ful)?|done)\b""", RegexOption.IGNORE_CASE) to Good,
    Regex("""\b(lost|loss(es)?|defeat(ed)?|stuck)\b""", RegexOption.IGNORE_CASE) to Bad,
    Regex("""\b(warn(ing)?|paused|retry(ing)?|timed? ?out)\b""", RegexOption.IGNORE_CASE) to Warn,
)

/** Terminal colours for log text: dim time, red error lines, green / red / yellow key words. The text itself is unchanged. */
fun terminalText(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    var at = 0
    for (line in text.split('\n')) {
        if (logBadLine.containsMatchIn(line) && !logNotBad.containsMatchIn(line)) addStyle(SpanStyle(color = Bad), at, at + line.length)
        else for ((words, color) in logWords) for (m in words.findAll(line))
            addStyle(SpanStyle(color = color), at + m.range.first, at + m.range.last + 1)
        logTime.find(line)?.let { addStyle(SpanStyle(color = Muted), at, at + it.range.last + 1) }
        at += line.length + 1
    }
}

/** One block of terminal text. */
@Composable
fun TerminalText(text: String, modifier: Modifier = Modifier, size: TextUnit = 12.sp) {
    Text(remember(text) { terminalText(text) }, modifier = modifier, color = Ink, fontFamily = Mono, fontSize = size, lineHeight = size * 1.4f)
}

/** Terminal window: a title bar with a prompt, then [content] on black. */
@Composable
fun TerminalPanel(title: String, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Bg).border(1.dp, LineBright)) {
        Row(Modifier.fillMaxWidth().background(Surface2).heightIn(min = 36.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Magenta)) { append("> ") }
                append(title)
            }, color = Accent, fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Muted) }
        }
        Column(Modifier.padding(12.dp), content = content)
    }
}


/** Text box: dark inset, cyan when focused, magenta cursor. */
@Composable
fun NeonField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    mono: Boolean = false,
    prompt: Boolean = false,
    leadingIcon: ImageVector? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val style = if (mono) TextStyle(fontFamily = Mono, fontSize = 14.sp) else MaterialTheme.typography.bodyLarge
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled, singleLine = true, shape = Sharp,
        textStyle = style,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        prefix = if (prompt) ({ Text("> ", color = Magenta, style = style) }) else null,
        leadingIcon = leadingIcon?.let { { Icon(it, null) } },
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Ink, unfocusedTextColor = Ink, disabledTextColor = Muted,
            focusedContainerColor = Bg, unfocusedContainerColor = Bg, disabledContainerColor = Surface1,
            cursorColor = Magenta,
            focusedBorderColor = Accent, unfocusedBorderColor = LineControl, disabledBorderColor = Line,
            focusedLabelColor = Accent, unfocusedLabelColor = Muted, disabledLabelColor = Muted,
            focusedLeadingIconColor = Accent, unfocusedLeadingIconColor = Muted,
            focusedPlaceholderColor = Muted, unfocusedPlaceholderColor = Muted, disabledPlaceholderColor = Muted))
}

/** Square switch: cyan when on. */
@Composable
fun NeonSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val x by animateDpAsState(if (checked) 26.dp else 4.dp, label = "switch")
    val tone = when { !enabled -> if (checked) Accent.copy(alpha = 0.45f) else LineBright; checked -> Accent; else -> LineControl }
    Box(Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
        .size(52.dp, 48.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(50.dp, 28.dp).background(if (checked) AccentSoft else Bg).border(1.dp, tone)) {
            Box(Modifier.offset(x = x, y = 4.dp).size(20.dp).background(if (checked || !enabled) tone else Muted))
        }
    }
}

/** Dialog with a neon frame. [tone] colours the frame and the confirm button: [Bad] when something gets stopped or closed. */
@Composable
fun NeonDialog(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    tone: Color = Accent,
    confirmEnabled: Boolean = true,
    text: (@Composable () -> Unit)? = null,
) {
    AlertDialog(onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, tone.copy(alpha = 0.75f)).drawWithContent {
            drawContent()
            drawRect(tone, size = Size(size.width, 3.dp.toPx()))
        },
        containerColor = Surface1, shape = Sharp, tonalElevation = 0.dp,
        title = { Text(title, color = Ink, style = MaterialTheme.typography.titleMedium, fontSize = 19.sp, lineHeight = 25.sp) },
        text = text,
        confirmButton = { NeonButton(confirm, tone, onClick = onConfirm, enabled = confirmEnabled, glowing = false) },
        dismissButton = {
            Box(Modifier.heightIn(min = 48.dp).border(1.dp, LineControl)
                .clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("Cancel", color = Ink, style = MaterialTheme.typography.labelLarge)
            }
        })
}

/** Button floating over a video picture. [on] = filled cyan. */
@Composable
fun OverlayButton(icon: ImageVector, description: String, on: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).background(if (on) Accent else Bg.copy(alpha = 0.7f)).border(1.dp, if (on) Accent else LineControl)
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, Modifier.size(24.dp), tint = if (on) OnAccent else Ink)
    }
}

/** The buttons over a video. Scrolls when the screen is too low for all of them (sideways, or with the keyboard open).
 *  The slim tab beside them tucks them away so they don't cover the picture. [marked] = cyan tab while hidden (touch is on). */
@Composable
fun OverlayTools(hidden: Boolean, onHidden: (Boolean) -> Unit, modifier: Modifier = Modifier, marked: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val lit = hidden && marked
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp, 56.dp).background(if (lit) Accent else Bg.copy(alpha = 0.7f)).border(1.dp, if (lit) Accent else LineControl)
            .clickable(role = Role.Button) { onHidden(!hidden) }, contentAlignment = Alignment.Center) {
            Icon(if (hidden) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, if (hidden) "Show buttons" else "Hide buttons",
                Modifier.size(24.dp), tint = if (lit) OnAccent else Ink)
        }
        AnimatedVisibility(!hidden, enter = expandHorizontally(), exit = shrinkHorizontally()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** Message in the middle of a video screen without a picture, in cyan corner brackets. */
@Composable
fun NoSignal(text: String, busy: Boolean, extra: (@Composable () -> Unit)? = null) {
    Column(Modifier.padding(horizontal = 72.dp).background(Bg.copy(alpha = 0.8f)).drawBehind {
        val l = 16.dp.toPx(); val w = 2.dp.toPx()
        for (cx in listOf(0f, size.width)) for (cy in listOf(0f, size.height)) {
            val dx = if (cx == 0f) l else -l; val dy = if (cy == 0f) l else -l
            drawLine(Accent, Offset(cx, cy), Offset(cx + dx, cy), w)
            drawLine(Accent, Offset(cx, cy), Offset(cx, cy + dy), w)
        }
    }.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Text(text, color = Ink, fontSize = 16.sp, textAlign = TextAlign.Center)
        extra?.invoke()
    }
}

/** One key of the on-screen key row. [held] = magenta, for Ctrl / Alt / Shift / Win. */
@Composable
fun KeyCap(label: String, held: Boolean? = null, onClick: () -> Unit) {
    val on = held == true
    Box(Modifier.heightIn(min = 44.dp).widthIn(min = 48.dp).background(if (on) MagentaSoft else Surface2)
        .border(1.dp, if (on) Magenta else LineControl)
        .then(if (held != null) Modifier.toggleable(value = on, role = Role.Checkbox, onValueChange = { onClick() })
              else Modifier.clickable(role = Role.Button, onClick = onClick))
        .padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (on) MagentaText else if (held != null) Accent else Ink, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp, maxLines = 1)
    }
}

/** Bordered panel for settings rows. */
@Composable
fun Section(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Surface1).border(1.dp, Line).padding(horizontal = 14.dp, vertical = 6.dp)) { content() }
}
