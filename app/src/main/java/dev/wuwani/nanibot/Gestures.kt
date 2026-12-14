package dev.wuwani.nanibot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize

/** Point in a box -> fraction (0..1) of a picture drawn with ContentScale.Fit, or null outside it. */
fun fitFraction(p: Offset, box: IntSize, imgW: Int, imgH: Int, clamp: Boolean = false): Pair<Float, Float>? {
    if (imgW <= 0 || imgH <= 0 || box.width <= 0 || box.height <= 0) return null
    val scale = minOf(box.width.toFloat() / imgW, box.height.toFloat() / imgH)
    val left = (box.width - imgW * scale) / 2f
    val top = (box.height - imgH * scale) / 2f
    var fx = (p.x - left) / (imgW * scale)
    var fy = (p.y - top) / (imgH * scale)
    if (clamp) { fx = fx.coerceIn(0f, 1f); fy = fy.coerceIn(0f, 1f) }
    return if (fx in 0f..1f && fy in 0f..1f) fx to fy else null
}
