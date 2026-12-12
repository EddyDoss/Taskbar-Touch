package com.taskbartouch.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

/** Bandeau kiosque : destinations dynamiques + mini-carte + état Wi-Fi + roue dentée.
 * Pas de titre, champ de recherche, compteur ou navigation mobile. */
internal class KioskHeaderView(private val context: Context, private val style: UiStyle) {
    private fun dp(n: Float) = style.dp(n)
    fun render(bar: LinearLayout, screens: List<TaskDisplay>, favorite: String?, statusColor: Int,
        onFavorite: (String) -> Unit, onLayout: () -> Unit, onStatus: () -> Unit,
        onSettings: () -> Unit): View {
        bar.removeAllViews()
        bar.setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
        bar.background = style.panel(style.surface, 18f, style.outlineSoft)
        val visible = screens.take(5)
        val destinations = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
        }
        if (visible.size == 1) {
            destinations.addView(style.label("▣",22f,color=style.secondary).apply {
                contentDescription=UiText.get(context,R.string.r10_none_favorite)
                setOnClickListener { onLayout() }
            })
        } else if (visible.isEmpty()) {
            destinations.addView(style.label("…", 18f, color = style.secondary))
        } else {
            val widthDp = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density
            // Priorité aux 5 numéros sur S8 : les outils à droite sont resserrés.
            // Les destinations peuvent défiler seulement si l'écran est vraiment trop étroit.
            val available = (widthDp - 132f) / visible.size - 3f
            val size = available.coerceIn(35f, 46f)
            visible.forEachIndexed { i, screen ->
                val selected = screen.id == favorite
                val chip = style.label("${i + 1}", 15f,true,
                    if (selected) style.onAccent else style.text).apply {
                    gravity = Gravity.CENTER
                    background = style.interactive(if (selected) style.accent else style.surfaceRaised, 12f,
                        if (selected) style.accent else style.outlineSoft)
                    contentDescription = "Écran ${i+1}${if (selected) ", favori" else ""}"
                    setOnClickListener { onFavorite(screen.id) }
                }
                destinations.addView(chip,LinearLayout.LayoutParams(dp(size),dp(44f)).apply { rightMargin = dp(3f) })
            }
        }
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(destinations)
        }
        bar.addView(scroll, LinearLayout.LayoutParams(0, dp(47f),1f))
        bar.addView(style.iconButton(R.drawable.ui_monitor,UiText.legacy("Voir la disposition réelle des moniteurs"),onLayout),
            LinearLayout.LayoutParams(dp(34f),dp(44f)).apply {leftMargin=dp(3f)})
        val hitTarget = FrameLayout(context).apply {
            contentDescription = UiText.legacy("État de connexion au PC")
            background = style.interactive(style.surfaceRaised, 12f, style.outlineSoft)
            setOnClickListener { onStatus() }
        }
        val dot = View(context).apply { background = style.round(statusColor,10f) }
        hitTarget.addView(dot,FrameLayout.LayoutParams(dp(12f),dp(12f),Gravity.CENTER))
        bar.addView(hitTarget,LinearLayout.LayoutParams(dp(32f),dp(44f)).apply { leftMargin = dp(3f) })
        bar.addView(style.iconButton(R.drawable.ui_settings,UiText.legacy("Ouvrir les paramètres"),onSettings),
            LinearLayout.LayoutParams(dp(36f),dp(44f)).apply { leftMargin = dp(3f) })
        return dot
    }
}
