package com.taskbartouch.app

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * R7 : mini-plan d'écrans, sans étirer la géométrie sur toute la largeur de la ligne.
 * La cellule tactile mesure 40dp (48dp en mode Confort) ; le bouton visible a
 * 4dp de moins pour conserver un intervalle visuel de 4dp.
 * Les positions gauche/droite et les bandes haut/bas viennent de Windows.
 * Lorsque cinq écrans sont alignés et qu'il manque de place, le plan se replie
 * en plusieurs bandes compactes : aucun écran n'est perdu ou rogné.
 */
data class ScreenTargetSlot(val id: String, val x: Int, val y: Int)
data class ScreenTargetPlan(
    val slots: List<ScreenTargetSlot>,
    val lanes: Int,
    val widthDp: Int,
    val heightDp: Int
)

object ScreenTargetLayout {
    const val CELL_DP = 40 // minimal layout compatibility
    const val ERGONOMIC_CELL_DP = 44 // R9.6 tactile S8 standard
    const val COMFORT_CELL_DP = 48
    const val BUTTON_INSET_DP = 2
    private const val MAX_SPATIAL_COLUMNS = 3
    private const val MAX_ALIGNED_COLUMNS = 5
    private const val RESERVED_TEXT_DP = 136

    /** Même réserve de texte pour le calcul de hauteur et le rendu de la ligne. */
    fun widthBudgetDp(rowWidthDp: Int): Int = (rowWidthDp - RESERVED_TEXT_DP).coerceAtLeast(CELL_DP)

    private fun centerX(display: TaskDisplay): Double = display.x + display.width / 2.0

    private fun groups(displays: List<TaskDisplay>, spatial: Boolean): List<List<TaskDisplay>> {
        if (displays.isEmpty()) return emptyList()
        if (!spatial) return listOf(displays)
        val medianHeight = displays.map { max(1, it.height) }.sorted()[displays.size / 2]
        // Même tolérance que la R6 pour les moniteurs portrait alignés.
        val threshold = max(500f, medianHeight * 0.56f)
        val ordered = displays.sortedBy { it.y + it.height / 2f }
        val bands = mutableListOf<MutableList<TaskDisplay>>()
        var previousCenter = Float.NaN
        for (display in ordered) {
            val cy = display.y + display.height / 2f
            if (bands.isEmpty() || cy - previousCenter > threshold) bands.add(mutableListOf())
            bands.last().add(display)
            previousCenter = cy
        }
        return bands
    }

    fun lanes(displays: List<TaskDisplay>, spatial: Boolean = true,
              widthDp: Int = Int.MAX_VALUE, cellDp: Int = CELL_DP): Int =
        plan(displays, widthDp, spatial, cellDp).lanes

    fun plan(displays: List<TaskDisplay>, widthDp: Int, spatial: Boolean = true,
             cellDp: Int = CELL_DP): ScreenTargetPlan {
        require(cellDp >= 36) { "Cible tactile trop petite" }
        if (displays.isEmpty()) return ScreenTargetPlan(emptyList(), 1, 0, 0)
        val allowedColumns = min(if (spatial) MAX_SPATIAL_COLUMNS else MAX_ALIGNED_COLUMNS,
            max(1, widthDp / cellDp))
        // Une bande physique peut être repliée lorsque le téléphone est étroit.
        val bands = groups(displays, spatial).flatMap { band ->
            (if (spatial) band.sortedBy(::centerX) else band).chunked(allowedColumns)
        }
        val actualColumns = bands.maxOf { it.size }
        val compactWidth = actualColumns * cellDp
        val minCx = displays.minOf(::centerX)
        val maxCx = displays.maxOf(::centerX)
        val span = max(1.0, maxCx - minCx)
        val slots = mutableListOf<ScreenTargetSlot>()
        for ((line, band) in bands.withIndex()) {
            val midCx = (centerX(band.first()) + centerX(band.last())) / 2.0
            val targetCenter = if (maxCx == minCx) (compactWidth - cellDp) / 2.0
                               else (midCx - minCx) / span * (compactWidth - cellDp)
            val start = (targetCenter - (band.size - 1) * cellDp / 2.0).roundToInt()
                .coerceIn(0, compactWidth - band.size * cellDp)
            band.forEachIndexed { column, display ->
                slots.add(ScreenTargetSlot(display.id, start + column * cellDp, line * cellDp))
            }
        }
        return ScreenTargetPlan(slots, bands.size, compactWidth, bands.size * cellDp)
    }
}
