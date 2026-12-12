package com.taskbartouch.app

/** Politique unique pour le bandeau favori, les lignes et les numéros d'écran.
 * Sans dépendance Android, testable avec kotlinc sur JVM.
 */
object TaskbarActionPolicy {
    // « minimize » décrit le dernier instantané pour les tests historiques ; depuis R9.9,
    // l'action réelle est décidée côté PC sur le focus relu, et non sur cette valeur.
    data class Decision(val destination: String, val minimize: Boolean)

    fun decide(window: TaskWindow, explicitMonitor: String?, favoriteMonitor: String?,
               primaryMonitor: String?, maximize: Boolean): Decision {
        val destination = explicitMonitor?.takeIf { it.isNotBlank() }
            ?: favoriteMonitor?.takeIf { it.isNotBlank() }
            ?: primaryMonitor?.takeIf { it.isNotBlank() }
            ?: window.monitorId
        // Pas de réduction via un numéro d'écran : cet appui est toujours un déplacement/une activation.
        val minimize = explicitMonitor == null && !maximize && window.foreground &&
            window.monitorId == destination
        return Decision(destination, minimize)
    }
}
