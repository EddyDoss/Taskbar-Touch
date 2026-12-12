package com.taskbartouch.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.roundToInt

/** Une mini-carte compacte, cliquable cellule par cellule (sans contrôle Windows local). */
internal class ScreenTargetsView(
    context: Context,
    private val style: UiStyle,
    private val screens: List<TaskDisplay>,
    private val window: TaskWindow,
    private val accent: Int,
    private val spatial: Boolean,
    private val cellDp: Int,
    private val dispatch: (TaskDisplay, Boolean) -> Unit
) : ViewGroup(context) {
    private var currentPlan = ScreenTargetLayout.plan(screens,
        ScreenTargetLayout.CELL_DP * 3, spatial, cellDp)
    private fun dp(v: Int) = style.dp(v.toFloat())

    init {
        for ((index, screen) in screens.withIndex()) {
            val current = screen.id == window.monitorId
            // Le cadre invisible occupe la cellule entière. Le bouton visible
            // a 2dp de marge de chaque côté : boutons rapprochés, tap plus grand.
            val touchArea = FrameLayout(context).apply {
                contentDescription = "${window.title}, écran ${index + 1}${if (screen.height > screen.width) ", portrait" else ""} ; toucher pour afficher, double toucher pour agrandir"
                isFocusable = true
                // Les cellules 44dp (48dp en Confort) reçoivent réellement le toucher,
                // pas uniquement la surface colorée du numéro.
                foreground = style.interactive(Color.TRANSPARENT, 10f)
            }
            val label = style.label("${index + 1}", 15f, true,
                if (current) style.onAccent else style.text).apply {
                gravity = Gravity.CENTER
                background = style.round(if (current) accent else style.surfaceRaised, 9f,
                    if (current) accent else style.outlineSoft)
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val visualSize = dp(cellDp - 2 * ScreenTargetLayout.BUTTON_INSET_DP)
            touchArea.addView(label, FrameLayout.LayoutParams(visualSize, visualSize, Gravity.CENTER))
            // Le double tap ne doit PAS d'abord détacher un onglet dans une
            // nouvelle fenêtre puis envoyer une commande avec un parent obsolète.
            // Simple = déplacer + mettre devant. Double = déplacer + agrandir + devant.
            KioskTouchGestures.install(touchArea, "screen:${window.id}:${screen.id}",
                single = {
                    touchArea.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dispatch(screen, false)
                },
                double = {
                    touchArea.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dispatch(screen, true)
                })
            addView(touchArea)
        }
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val availableWidth = MeasureSpec.getSize(wSpec)
        val availableDp = if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED)
            ScreenTargetLayout.CELL_DP * 3
        else (availableWidth / resources.displayMetrics.density).roundToInt().coerceAtLeast(cellDp)
        currentPlan = ScreenTargetLayout.plan(screens, availableDp, spatial, cellDp)
        val touchSpec = MeasureSpec.makeMeasureSpec(dp(cellDp), MeasureSpec.EXACTLY)
        repeat(childCount) { getChildAt(it).measure(touchSpec, touchSpec) }
        setMeasuredDimension(resolveSize(dp(currentPlan.widthDp), wSpec),
            resolveSize(dp(currentPlan.heightDp), hSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val positions = currentPlan.slots.associateBy { it.id }
        for ((index, display) in screens.withIndex()) {
            val slot = positions[display.id] ?: continue
            val x = dp(slot.x)
            val y = dp(slot.y)
            getChildAt(index).layout(x, y, x + dp(cellDp), y + dp(cellDp))
        }
    }
}
