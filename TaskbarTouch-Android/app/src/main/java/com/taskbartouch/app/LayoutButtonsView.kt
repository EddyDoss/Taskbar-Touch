package com.taskbartouch.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.LinearLayout

/** A recognizable half-window pictogram, rather than an ambiguous arrow; the whole 44/48dp cell is touchable. */
internal class LayoutButtonsView(context: Context, style: UiStyle, cell: Int,
                                 callback: (String) -> Unit): LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        listOf("left", "right", "maximize").forEach { layout ->
            val button = object : View(context) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(canvas: Canvas) {
                    super.onDraw(canvas)
                    val l=width*.28f; val r=width*.72f; val t=height*.28f; val b=height*.72f
                    paint.color=style.text; paint.style=Paint.Style.STROKE; paint.strokeWidth=style.dp(1.5f).toFloat()
                    canvas.drawRoundRect(l,t,r,b,style.dp(2f).toFloat(),style.dp(2f).toFloat(),paint)
                    if(layout != "maximize") {
                        paint.style=Paint.Style.FILL; paint.color=style.accent
                        val mid=(l+r)/2
                        canvas.drawRect(if(layout=="left") l+3 else mid,t+3,if(layout=="left") mid else r-3,b-3,paint)
                    }
                }
            }.apply {
                background=style.interactive(style.surfaceRaised,10f,style.outlineSoft)
                contentDescription=UiText.get(context,when(layout){"left"->R.string.r10_left;"right"->R.string.r10_right;else->R.string.r10_maximize})
                setOnClickListener { callback(layout) }
            }
            addView(button,LayoutParams(style.dp(cell.toFloat()),style.dp(cell.toFloat())))
        }
    }
}
