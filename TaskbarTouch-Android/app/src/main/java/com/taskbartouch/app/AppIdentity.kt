package com.taskbartouch.app

/** Identité UI des programmes Windows, sans dépendance Android. Compatible extensions Chromium. */
object AppIdentity {
    /** Un champ JSON facultatif peut arriver sous la chaîne littérale "null".
     *  Ne jamais traiter ce texte comme une identité de fenêtre ou une PWA. */
    fun optionalText(raw: String?): String? = raw?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", true) && !it.equals("undefined", true)
    }

    private fun pwaParts(raw: String): List<String>? {
        val parts = raw.trim().split("|", limit = 3)
        if (parts.size != 3 || !parts[0].equals("pwa", true)) return null
        val browser = parts[1].trim().lowercase()
        val label = optionalText(parts[2]) ?: return null
        if (browser !in setOf("chrome", "edge", "msedge")) return null
        if (label.equals("Application Chrome", true) || label.equals("Application Edge", true)) return null
        return listOf("pwa", if (browser == "msedge") "edge" else browser, label)
    }

    /** Identifiant Windows confirmé d'une PWA Chromium ; pas une valeur nullable mal désérialisée. */
    // L'agent Windows transmet pwaId SEULEMENT après preuve native HWND/AppUserModelID.
    // Ne pas réappliquer ici une regex plus étroite que celle de Chromium : un canal
    // ou une installation peut insérer des composants dans le BaseAppId.
    // En revanche, les champs nuls/incomplets et les navigateurs incohérents sont refusés.
    private val chromiumPwaId = Regex("^[^|\\r\\n\\u0000]{8,128}$")

    fun verifiedNativePwa(executable: String, appId: String?, browser: String?): Boolean {
        val id = optionalText(appId) ?: return false
        val fromWire = optionalText(browser)?.lowercase() ?: return false
        if (fromWire !in setOf("chrome", "edge")) return false
        if (groupKey(executable) != fromWire || !chromiumPwaId.matches(id)) return false
        // Id explicite non générique, certifié par l'agent ; pas un nom de processus.
        if (!id.contains('.')) return false
        val idIsEdge = id.startsWith("MSEdge", true) || id.startsWith("MicrosoftEdge", true)
        val idIsChrome = id.startsWith("Chrome", true) || id.startsWith("Chromium", true)
        return if (fromWire == "edge") idIsEdge else idIsChrome
    }
    fun isPwa(raw: String?): Boolean = raw?.let { pwaParts(it) != null } == true
    fun pwaBrowser(raw: String?): String? = raw?.let { pwaParts(it)?.getOrNull(1)?.lowercase() }
    fun pwaName(raw: String?): String? = raw?.let { pwaParts(it)?.getOrNull(2)?.trim()?.takeIf(String::isNotEmpty) }

    fun groupKey(raw: String): String {
        pwaParts(raw)?.let {
            val browser = when (it[1].trim().lowercase()) { "edge", "msedge" -> "edge" else -> "chrome" }
            val label = it[2].trim().lowercase()
            return "pwa|$browser|$label"
        }
        // Une popup sans vraie identité conserve son navigateur, pas un groupe "null".
        if (raw.trim().startsWith("pwa|", true)) {
            return when (raw.trim().split("|", limit = 3).getOrNull(1)?.lowercase()) {
                "edge", "msedge" -> "edge"
                else -> "chrome"
            }
        }
        return when (raw.trim().lowercase()) {
            "chrome", "google chrome", "chromium" -> "chrome"
            "msedge", "edge", "microsoft edge" -> "edge"
            "winword", "word", "microsoft word" -> "word"
            "excel", "microsoft excel" -> "excel"
            "outlook", "olk", "microsoft outlook" -> "outlook"
            "ms-teams", "teams", "msteams", "microsoft teams" -> "teams"
            "explorer", "explorateur", "explorateur windows" -> "explorer"
            "powerpnt", "powerpoint", "microsoft powerpoint" -> "powerpoint"
            else -> raw.trim().lowercase()
        }
    }

    /** Jamais d'icône d'une fenêtre PWA pour l'en-tête du navigateur. */
    fun fixedGroupBrand(key: String?): String? = when (key?.let(::groupKey)) {
        "chrome" -> "chrome"
        "edge" -> "edge"
        else -> null
    }

    fun displayName(raw: String): String {
        pwaName(raw)?.let { return it }
        return when (groupKey(raw)) {
            "chrome" -> "Google Chrome"
            "edge" -> "Microsoft Edge"
            "word" -> "Word"
            "excel" -> "Excel"
            "outlook" -> "Outlook"
            "teams" -> "Microsoft Teams"
            "explorer" -> "Explorateur"
            "powerpoint" -> "PowerPoint"
            else -> raw.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    fun secondaryLabel(raw: String): String = when {
        isPwa(raw) -> "PWA · " + when (pwaBrowser(raw)) {
            "edge" -> "Edge"
            else -> "Chrome"
        }
        else -> displayName(raw)
    }
}
