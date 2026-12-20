package com.neya.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun roundedBg(color: Int, radiusPx: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
    }

/** Navigation bar icon drawn with Canvas (no image assets, no extra RAM). type: 0=back 1=home 2=recent */
class NavIcon(ctx: Context, private val type: Int) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = context.dp(8).toFloat()
        when (type) {
            0 -> {
                paint.style = Paint.Style.FILL
                path.reset()
                path.moveTo(cx + r * 0.7f, cy - r)
                path.lineTo(cx - r * 0.8f, cy)
                path.lineTo(cx + r * 0.7f, cy + r)
                path.close()
                canvas.drawPath(path, paint)
            }
            1 -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(2).toFloat()
                canvas.drawCircle(cx, cy, r, paint)
            }
            else -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(2).toFloat()
                canvas.drawRoundRect(cx - r * 0.9f, cy - r * 0.9f, cx + r * 0.9f, cy + r * 0.9f, 6f, 6f, paint)
            }
        }
    }
}
