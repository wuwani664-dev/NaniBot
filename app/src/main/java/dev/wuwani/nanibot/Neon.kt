package dev.wuwani.nanibot

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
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

/** Orbitron heading with the magenta slashes. */
@Composable
fun NeonTitle(text: String, modifier: Modifier = Modifier, size: TextUnit = 22.sp) {
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = Magenta)) { append("// ") }
        append(text.uppercase())
    }, modifier = modifier, color = Accent, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold,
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
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = ink); Spacer(Modifier.width(8.dp)) }
        Text(text.uppercase(), color = ink, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
            letterSpacing = 1.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Option chip: magenta outline when picked. */
@Composable
fun NeonChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, enabled: Boolean = true) {
    FilterChip(selected = selected, onClick = onClick, label = label, enabled = enabled, shape = Sharp,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = Muted, selectedContainerColor = MagentaSoft, selectedLabelColor = MagentaText),
        border = FilterChipDefaults.filterChipBorder(enabled = enabled, selected = selected,
            borderColor = LineBright, selectedBorderColor = Magenta,
            disabledBorderColor = Line, disabledSelectedBorderColor = Magenta.copy(alpha = 0.4f),
            borderWidth = 1.dp, selectedBorderWidth = 1.dp))
}

/** HUD tile: small label, big Orbitron number, thin bar ([bar] 0..1, null = no bar). */
@Composable
fun HudTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, bar: Float? = null) {
    Column(modifier.background(Surface1).border(1.dp, Line).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label.uppercase(), color = Muted, fontSize = 12.sp, letterSpacing = 2.sp, maxLines = 1)
        Text(value, color = color, fontFamily = Orbitron, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1)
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
                    letterSpacing = 1.5.sp, maxLines = 1)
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
