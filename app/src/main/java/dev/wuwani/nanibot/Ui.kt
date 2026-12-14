package dev.wuwani.nanibot

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.TextView

object Ui {
    fun dp(ctx: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    fun title(ctx: Context, s: String) = TextView(ctx).apply {
        text = s; textSize = 22f; setTypeface(typeface, Typeface.BOLD)
        setTextColor(ctx.getColor(R.color.text)); setPadding(0, 0, 0, dp(ctx, 8))
    }

    fun label(ctx: Context, s: String) = TextView(ctx).apply {
        text = s; textSize = 13f; setTextColor(ctx.getColor(R.color.muted)); setPadding(0, dp(ctx, 14), 0, 0)
    }

    fun muted(ctx: Context, s: String) = TextView(ctx).apply {
        text = s; textSize = 14f; setTextColor(ctx.getColor(R.color.muted)); setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
    }
}
