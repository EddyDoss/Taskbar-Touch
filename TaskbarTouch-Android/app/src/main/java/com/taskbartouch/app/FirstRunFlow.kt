package com.taskbartouch.app

import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.widget.*
import android.view.View

/** Assistant de première association, affiché UNE SEULE FOIS avant le kiosque.
 * Aucune fenêtre simulée et aucune permission Android demandée sans nécessité. */
internal class FirstRunFlow(private val host: Activity, private val style: UiStyle,
                            private val callbacks: Actions) {
    interface Actions {
        fun goTo(step: Int)
        fun choose(pc: FoundPc)
        fun manual()
        fun retryDiscovery()
        fun finish()
    }
    private var results: LinearLayout? = null
    private var feedback: TextView? = null
    private fun d(n: Float) = style.dp(n)
    private fun txt(s: String, size: Float = 15f, strong: Boolean = false, color: Int = style.text) =
        style.label(UiText.legacy(s), size, strong, color)
    private fun gap(n: Float) = View(host).apply {
        layoutParams = LinearLayout.LayoutParams(1, d(n))
    }
    private fun LinearLayout.addStepTitle(n: Int, heading: String) {
        addView(txt("ÉTAPE ${n + 1} / 5", 12f, true, style.accentText))
        addView(gap(12f))
        addView(txt(heading, 23f, true))
        addView(gap(15f))
    }
    fun render(container: LinearLayout, step: Int, candidates: Collection<FoundPc>) {
        results = null; feedback = null
        val scroll = ScrollView(host).apply { isFillViewport = true }
        container.addView(scroll, LinearLayout.LayoutParams(-1, -1))
        val content = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(20f), d(24f), d(20f), d(20f))
        }
        scroll.addView(content)
        val branding = LinearLayout(host).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(16f), d(16f), d(16f), d(16f))
            background = style.panel(style.surfaceRaised, 20f, style.outlineSoft)
        }
        val mark = ImageView(host).apply { setImageResource(R.drawable.taskbar_touch_icon) }
        branding.addView(mark, LinearLayout.LayoutParams(d(56f), d(56f)))
        val logoText = txt("Taskbar Touch", 24f, true).apply { setPadding(d(12f), 0, 0, 0) }
        branding.addView(logoText)
        content.addView(branding)
        content.addView(gap(40f))
        when (step) {
            0 -> {
                content.addStepTitle(0, "Vos fenêtres, au bout du doigt")
                content.addView(txt("Retrouvez les fenêtres de Windows sur le téléphone, puis touchez un écran pour les y placer. Aucun écran secondaire, aucune saisie au quotidien."))
                content.addView(gap(24f))
                content.addView(style.glassButton("Commencer") { callbacks.goTo(1) })
            }
            1 -> {
                content.addStepTitle(1, "Installer l'agent Windows")
                content.addView(txt("1. Sur votre PC, ouvrez le dossier TaskbarTouch-Windows-VisualStudio.\n2. Publiez puis lancez TaskbarTouch.Agent.exe.\n3. Retrouvez l'icône TT près de l'horloge Windows.\n4. Clic droit sur TT → Ouvrir Taskbar Touch pour voir le code d'association."))
                content.addView(gap(12f))
                content.addView(txt("L'agent est portable : aucun runtime .NET à installer sur le PC cible. Le PC et le téléphone doivent pouvoir communiquer sur le même réseau local.", 13f, color = style.secondary))
                content.addView(gap(22f))
                content.addView(style.glassButton("L'agent est lancé") { callbacks.goTo(2) })
            }
            2 -> {
                content.addStepTitle(2, "Trouver votre PC")
                content.addView(txt("Découverte automatique Wi-Fi. Si votre réseau bloque les échanges entre appareils, utilisez la saisie d'adresse IP ci-dessous.", 14f))
                content.addView(gap(16f))
                feedback = txt("Recherche des PC…", 13f, color = style.secondary)
                content.addView(feedback)
                results = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
                content.addView(results)
                updateCandidates(candidates)
                content.addView(gap(16f))
                content.addView(style.glassButton("Entrer l'adresse IP / port") { callbacks.manual() })
                content.addView(gap(8f))
                content.addView(style.button("Relancer la recherche") { callbacks.retryDiscovery() })
            }
            3 -> {
                content.addStepTitle(3, "Associer une seule fois")
                content.addView(txt("Sur le PC, vérifiez l'empreinte du certificat dans la fenêtre de l'agent. Confirmez la même empreinte sur le téléphone et saisissez le code PIN affiché côté Windows."))
                content.addView(gap(12f))
                content.addView(txt("L'association est enregistrée. Les prochaines connexions seront automatiques, même après changement de l'adresse IP locale.", 13f, color = style.secondary))
                content.addView(gap(20f))
                content.addView(style.button("Revenir aux PC trouvés") { callbacks.goTo(2) })
            }
            else -> {
                content.addStepTitle(4, "Connexion configurée")
                content.addView(txt("Le PC et le téléphone sont associés. Dès que l'agent est actif et joignable en Wi-Fi, la liste des fenêtres apparaît automatiquement."))
                content.addView(gap(24f))
                content.addView(style.glassButton("Ouvrir ma barre des tâches") { callbacks.finish() })
            }
        }
    }
    fun updateCandidates(candidates: Collection<FoundPc>) {
        val list = results ?: return
        list.removeAllViews()
        if (candidates.isEmpty()) {
            feedback?.text = UiText.legacy("Recherche en cours…")
            list.addView(gap(12f))
            list.addView(txt("Aucun PC trouvé pour l'instant.", 13f, color = style.secondary))
            return
        }
        feedback?.text = UiText.legacy("PC détectés sur le réseau :")
        candidates.take(12).forEach { found ->
            list.addView(gap(9f))
            list.addView(style.glassButton("▣  ${found.advertisedName}   ·   ${found.host}") { callbacks.choose(found) })
        }
    }
    fun showDiscoveryMessage(message: String) { feedback?.text = message }
}
