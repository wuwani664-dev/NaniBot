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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
 * The glow is only redrawn (no recomposition), and stands still when Android's animations are off.
 */
@Composable
fun NeonButton(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val glow = if (enabled) rememberInfiniteTransition(label = "glow").animateFloat(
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
