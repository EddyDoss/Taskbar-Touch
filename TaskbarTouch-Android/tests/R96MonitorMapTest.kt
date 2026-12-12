package com.taskbartouch.app

import kotlin.math.abs

fun main() {
    val screens = listOf(
        TaskDisplay("one", "1", x = -1920, y = 0, width = 1920, height = 1080),
        TaskDisplay("two", "2", x = 0, y = 0, width = 2560, height = 1440),
        TaskDisplay("portrait", "3", x = 2560, y = -580, width = 1080, height = 1920),
        TaskDisplay("four", "4", x = 0, y = 1440, width = 1920, height = 1080),
        TaskDisplay("five", "5", x = 1920, y = 1440, width = 1920, height = 1080)
    )
    val rects = MonitorMapGeometry.layout(screens, 348, 238, 18)
    check(rects.size == 5)
    val portrait = rects.first { it.id == "portrait" }
    check(portrait.height > portrait.width) { "Portrait tourné en paysage" }
    val landscape = rects.first { it.id == "two" }
    check(landscape.width > landscape.height)
    check(rects.all { it.left >= 0f && it.top >= 0f && it.right <= 348.01f && it.bottom <= 238.01f })
    val minX = rects.minOf { it.left }
    val maxX = rects.maxOf { it.right }
    val minY = rects.minOf { it.top }
    val maxY = rects.maxOf { it.bottom }
    check(abs((minX + maxX) / 2 - 348f / 2) < 0.5f) { "Carte non centrée horizontalement" }
    check(abs((minY + maxY) / 2 - 238f / 2) < 0.5f) { "Carte non centrée verticalement" }
    check(rects[2].top < rects[1].top) { "Ecran supérieur perdu" }
    println("R9.6 MONITOR MAP : portrait, centrage et positions réelles OK")
}
