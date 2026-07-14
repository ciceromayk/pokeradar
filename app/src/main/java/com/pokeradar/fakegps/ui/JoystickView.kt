package com.pokeradar.fakegps.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Simple analog joystick. Reports a normalized direction vector (both
 * components in [-1, 1], magnitude <= 1) through [listener] while the user
 * drags the knob, and (0, 0) once released.
 */
class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    fun interface Listener {
        fun onDirectionChanged(dx: Float, dy: Float)
    }

    var listener: Listener? = null

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private var centerX = 0f
    private var centerY = 0f
    private var baseRadius = 0f
    private var knobRadius = 0f
    private var knobX = 0f
    private var knobY = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        baseRadius = min(w, h) / 2f
        knobRadius = baseRadius / 2.5f
        knobX = centerX
        knobY = centerY
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawCircle(centerX, centerY, baseRadius, basePaint)
        canvas.drawCircle(knobX, knobY, knobRadius, knobPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                updateKnob(event.x, event.y)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                knobX = centerX
                knobY = centerY
                invalidate()
                listener?.onDirectionChanged(0f, 0f)
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            else -> return false
        }
        return true
    }

    private fun updateKnob(touchX: Float, touchY: Float) {
        val dx = touchX - centerX
        val dy = touchY - centerY
        val distance = sqrt(dx * dx + dy * dy)
        val maxDistance = baseRadius - knobRadius

        if (distance <= maxDistance) {
            knobX = touchX
            knobY = touchY
        } else {
            val scale = maxDistance / distance
            knobX = centerX + dx * scale
            knobY = centerY + dy * scale
        }
        invalidate()

        val normalizedX = ((knobX - centerX) / maxDistance).coerceIn(-1f, 1f)
        val normalizedY = ((knobY - centerY) / maxDistance).coerceIn(-1f, 1f)
        listener?.onDirectionChanged(normalizedX, normalizedY)
    }
}
