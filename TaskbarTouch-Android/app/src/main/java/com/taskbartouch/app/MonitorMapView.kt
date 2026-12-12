package com.taskbartouch.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/** Aperçu de la géométrie réelle avec dimensions/portrait corrects, centré dans le dialogue. */
internal class MonitorMapView(
    context: Context,
    private val style: UiStyle,
    private val screens: List<TaskDisplay>,
    private val favorite: String?,
    private val chooseFavorite: (TaskDisplay) -> Unit
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var boxes = emptyList<MonitorMapRect>()
    private fun dp(value: Float): Float = style.dp(value).toFloat()

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        background = style.panel(style.surface, 18f, style.outlineSoft)
        isClickable = true
        isFocusable = true
        contentDescription = "Carte des écrans Windows. Touchez un moniteur pour le rendre favori"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val padding = dp(18f).toInt()
        boxes = MonitorMapGeometry.layout(screens, width, height, padding)
        boxes.forEachIndexed { i, box ->
            val selected = box.id == favorite
            val bounds = RectF(box.left, box.top, box.right, box.bottom)
            paint.style = Paint.Style.FILL
            paint.color = if (selected) style.accent else style.surfaceRaised
            paint.setShadowLayer(dp(3f), 0f, dp(2f), Color.argb(80, 0, 0, 0))
            canvas.drawRoundRect(bounds, dp(7f), dp(7f), paint)
            paint.clearShadowLayer()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.5f)
            paint.color = if (selected) Color.WHITE else style.outline
            canvas.drawRoundRect(bounds, dp(7f), dp(7f), paint)
            paint.style = Paint.Style.FILL
            paint.color = if (selected) style.onAccent else style.text
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(15f)
            paint.isFakeBoldText = true
            val textY = (box.top + box.bottom) / 2f - (paint.ascent() + paint.descent()) / 2f
            canvas.drawText("${i + 1}", (box.left + box.right) / 2f, textY, paint)
            paint.isFakeBoldText = false
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val target = boxes.indexOfFirst { it.contains(event.x, event.y) }
                if (target >= 0) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    chooseFavorite(screens[target])
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
