package com.taskbartouch.app

import kotlin.math.max
import kotlin.math.min

/** Mise à l'échelle UNIFORME : un moniteur portrait reste plus haut que large.
 * Les coordonnées Windows peuvent être négatives et les écrans disposés au-dessus.
 */
data class MonitorMapRect(val id: String, val left: Float, val top: Float,
                          val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
}

object MonitorMapGeometry {
    fun layout(displays: List<TaskDisplay>, viewportWidth: Int, viewportHeight: Int,
               paddingPx: Int): List<MonitorMapRect> {
        val shown = displays.take(5)
        if (shown.isEmpty() || viewportWidth <= 0 || viewportHeight <= 0) return emptyList()
        val minX = shown.minOf { it.x.toLong() }
        val minY = shown.minOf { it.y.toLong() }
        val maxX = shown.maxOf { it.x.toLong() + max(1, it.width) }
        val maxY = shown.maxOf { it.y.toLong() + max(1, it.height) }
        val spanW = max(1L, maxX - minX).toDouble()
        val spanH = max(1L, maxY - minY).toDouble()
        val availableW = max(1, viewportWidth - 2 * paddingPx)
        val availableH = max(1, viewportHeight - 2 * paddingPx)
        val scale = min(availableW / spanW, availableH / spanH)
        val offsetX = (viewportWidth - spanW * scale) / 2.0
        val offsetY = (viewportHeight - spanH * scale) / 2.0
        return shown.map { screen ->
            val x = offsetX + (screen.x.toLong() - minX) * scale
            val y = offsetY + (screen.y.toLong() - minY) * scale
            MonitorMapRect(screen.id, x.toFloat(), y.toFloat(),
                (x + max(1, screen.width) * scale).toFloat(),
                (y + max(1, screen.height) * scale).toFloat())
        }
    }
}
