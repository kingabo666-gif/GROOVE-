package com.groove.music

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class MusicVisualizerView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var mode: Int = 0
        set(value) {
            field = value.coerceIn(0, 9)
            invalidate()
        }
    var accent: Int = 0xfff42d46.toInt()
        set(value) {
            field = value
            invalidate()
        }
    var isPlaying: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val centerX = w / 2f
        val centerY = h / 2f
        val time = if (isPlaying) System.currentTimeMillis() / 180.0 else 0.0
        paint.color = accent
        paint.strokeWidth = 3f
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.FILL

        when (mode) {
            0, 4 -> {
                val count = if (mode == 0) 24 else 42
                val gap = w / (count + 1)
                repeat(count) { i ->
                    val wave = abs(sin(time + i * 0.42))
                    val barHeight = (h * (0.12 + wave * 0.72)).toFloat()
                    val x = gap * (i + 1)
                    canvas.drawRoundRect(
                        x - gap * 0.28f, centerY - barHeight / 2,
                        x + gap * 0.28f, centerY + barHeight / 2,
                        gap * 0.25f, gap * 0.25f, paint
                    )
                }
            }
            1 -> {
                paint.style = Paint.Style.STROKE
                val path = android.graphics.Path()
                repeat(100) { i ->
                    val x = w * i / 99f
                    val y = centerY + (sin(i * 0.15 + time) * h * 0.34).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                canvas.drawPath(path, paint)
            }
            8 -> {
                repeat(18) { i ->
                    val x = w * (i + 1) / 19f
                    val y = centerY + (sin(time * 0.8 + i * 0.55) * h * 0.4).toFloat()
                    canvas.drawLine(x, centerY, x, y, paint)
                }
            }
            2, 5 -> {
                val pulse = if (isPlaying) abs(sin(time * 0.6)).toFloat() else 0f
                paint.style = Paint.Style.STROKE
                repeat(if (mode == 2) 4 else 2) { i ->
                    val radius = h * (0.12f + i * 0.12f + pulse * 0.12f)
                    canvas.drawCircle(centerX, centerY, radius, paint)
                }
            }
            3, 9 -> {
                val count = if (mode == 3) 12 else 28
                repeat(count) { i ->
                    val angle = (2 * Math.PI * i / count + time * 0.15).toFloat()
                    val inner = h * 0.12f
                    val outer = h * (0.25f + abs(sin(time + i)) * 0.25f).toFloat()
                    canvas.drawLine(
                        centerX + cos(angle) * inner,
                        centerY + sin(angle) * inner,
                        centerX + cos(angle) * outer,
                        centerY + sin(angle) * outer,
                        paint
                    )
                    if (mode == 3) {
                        canvas.drawCircle(
                            centerX + cos(angle) * outer,
                            centerY + sin(angle) * outer, 3f, paint
                        )
                    }
                }
            }
            6 -> {
                repeat(36) { i ->
                    val x = w * i / 36f
                    val y = centerY + (sin(time + i * 0.38) * h * 0.32).toFloat()
                    canvas.drawCircle(x, y, 3.5f, paint)
                }
            }
            7 -> {
                repeat(16) { i ->
                    val x = w * (i + 0.5f) / 16f
                    val height = (h * (0.1 + abs(sin(time + i * 0.5)) * 0.35)).toFloat()
                    canvas.drawLine(x, centerY, x, centerY - height, paint)
                    canvas.drawLine(x, centerY, x, centerY + height, paint)
                }
            }
        }
        if (isPlaying) postInvalidateDelayed(80)
    }

    private fun abs(value: Double): Double = kotlin.math.abs(value)
}
