package com.personal.limitmonitor

import android.graphics.*
import kotlin.math.*

private fun rgb(value: Int) = value or Color.BLACK
private fun Canvas.label(text: String, x: Float, y: Float, size: Float, max: Float,
                         bold: Boolean = false, color: Int = Color.WHITE) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        textAlign = Paint.Align.CENTER
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    p.textSize *= min(1f, max / p.measureText(text).coerceAtLeast(1f))
    drawText(text, x, y - (p.ascent() + p.descent()) / 2, p)
}
fun Canvas.ring(x: Float, y: Float, d: Float, width: Float, w: Window,
                weekly: Boolean, s: Style, font: Float, widget: Boolean = false) {
    val stroke = min(d * .15f, width)
    val r = (d - stroke) / 2
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = rgb(0x486586)
    }
    drawCircle(x, y, r, paint)
    val p = w.percent
    if (p != null && p > 0) {
        paint.color = rgb(tone(p, weekly, s))
        val gap = 2 * PI * r * (100 - p) / 100
        paint.strokeCap = if (gap < stroke * 1.2) Paint.Cap.BUTT else Paint.Cap.ROUND
        if (p == 100) drawCircle(x, y, r, paint)
        else drawArc(x-r, y-r, x+r, y+r, -90f, sweep(p), false, paint)
    }
    if (!widget) {
        label((p?.toString() ?: "--") + "%", x, y, min(font, d*.32f), d - 2.65f*stroke, true)
        return
    }
    val suffix = if (s.showPercent) "%" else ""
    val value = p?.let { "$it$suffix" } ?: "--"
    val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        color = Color.WHITE
        fontFeatureSettings = "tnum"
        textSize = min(font * 1.25f, d * .35f)
        // Size against the longest reading so the digits stay stable across refreshes.
        textSize *= min(1f, (d - 2.8f * stroke) / measureText("100$suffix"))
    }
    val bounds = Rect()
    number.getTextBounds(value, 0, value.length, bounds)
    drawText(value, x - bounds.exactCenterX(), y - bounds.exactCenterY(), number)
}
fun face(width: Int, height: Int, density: Float, s: Style, data: Usage, badge: String): Bitmap {
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val half = width / 2f
    val h = height.toFloat()
    val dp = density
    val radius = s.radius*dp
    with(Canvas(image)) {
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        pen.color = rgb(s.bg)
        pen.alpha = (s.alpha * 2.55f).roundToInt()
        drawRoundRect(0f, 0f, width.toFloat(), h, radius, radius, pen)
        pen.color = 0x55FFFFFF
        pen.strokeWidth = max(1f, dp * .45f)
        if (s.divider) drawLine(half, h*.1f, half, h*.9f, pen)
        val top = if (s.dates) h*.70f else h
        val d = minOf(52*dp, top*.87f, half*.37f)
        val gap = d * .20f
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.RIGHT
            textSize = min(14*dp,d*.31f) * .90f
        }
        val labels = listOf("5 Hours", "Weekly")
        val longest = labels.maxOf { title.measureText(it) }
        val available = half * (if (badge.isEmpty()) .90f else .76f) - d - gap
        title.textSize *= min(1f, available / longest)
        val dx = (labels.maxOf { title.measureText(it) } + gap) / 2
        val cap = Rect()
        title.getTextBounds("H", 0, 1, cap)
        for ((i,w) in listOf(data.h, data.week).withIndex()) {
            val mid = half*(i+.5f)
            drawText(labels[i], mid+dx-d/2-gap, top*.51f-cap.exactCenterY(), title)
            ring(mid+dx, top*.51f, d, s.stroke*dp, w, i==1, s, s.number*dp, widget=true)
            if(s.dates) label(date(w.reset,true),mid,h*.835f,min(s.time*dp,h*.212f)*.90f,
                half*.90f, color=if(w.state(System.currentTimeMillis())==Status.DUE && badge!="演示") rgb(s.orange) else Color.WHITE)
        }
        if (badge.isNotEmpty()) {
            pen.color = rgb(0x923D09)
            val a = min(14*dp,half*.11f)
            drawRoundRect(half-a, h*.34f, half+a, h*.62f, 4*dp,4*dp,pen)
            label(badge,half,h*.475f,min(10*dp,h*.19f),a*1.8f,true)
        }
    }
    return image
}
