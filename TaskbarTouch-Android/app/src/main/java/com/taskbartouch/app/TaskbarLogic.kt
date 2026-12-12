package com.taskbartouch.app

import kotlin.math.max
import kotlin.math.min

/** Sans dépendances Android : ces règles sont testables sur la JVM. */
data class TaskWindow(
    val id: String,
    val title: String,
    val application: String,
    val monitorId: String,
    val kind: String = "window",
    val windowId: String? = null,
    val iconPngBase64: String? = null,
    val minimized: Boolean = false,
    val foreground: Boolean = false,
    val lastActive: Long = 0L,
    val pwaId: String? = null,
    val pwaName: String? = null,
    val pwaBrowser: String? = null
) {
    /** Seules les fenêtres Chromium avec AppUserModelID confirmé deviennent des PWA natives.
     *  Un pwaId "null" (texte issu d'un JSON null) ne peut jamais regrouper cmd/Excel/etc. */
    val isVerifiedNativePwa: Boolean get() = AppIdentity.verifiedNativePwa(application, pwaId, pwaBrowser)
    val groupKey: String get() = if (isVerifiedNativePwa)
        "pwa|${AppIdentity.optionalText(pwaBrowser)!!.lowercase()}|${AppIdentity.optionalText(pwaId)!!.lowercase()}"
        else AppIdentity.groupKey(application)
    val appName: String get() = if (isVerifiedNativePwa)
        AppIdentity.optionalText(pwaName) ?: title.take(80)
        else AppIdentity.displayName(application)
    val subtitleName: String get() = if (isVerifiedNativePwa)
        "PWA · ${if (pwaBrowser.equals("edge", true)) "Edge" else "Chrome"}"
        else AppIdentity.secondaryLabel(application)
}

data class TaskDisplay(
    val id: String,
    val label: String,
    val primary: Boolean = false,
    val x: Int = 0,
    val y: Int = 0,
    val width: Int = 1920,
    val height: Int = 1080
)

data class TaskRow(
    val item: TaskWindow? = null,
    val groupKey: String? = null,
    val groupName: String = "",
    val count: Int = 0,
    val favorite: Boolean = false,
    val expanded: Boolean = false,
    val child: Boolean = false,
    val groupRepresentative: TaskWindow? = null,
    val parentKey: String? = null,
    val sectionEnds: Int = 0
) {
    val isGroup: Boolean get() = groupKey != null
}

object TaskbarLogic {
    /** Aucune action sur Windows : seuls les éléments de la barre déportée sont filtrés. */
    fun visible(windows: List<TaskWindow>, hiddenSession: Set<String>, hiddenApps: Set<String>): List<TaskWindow> =
        windows.filterNot { it.id in hiddenSession || it.groupKey in hiddenApps }

    /** Groupe complet : les favoris restent dans leur application d'origine.
     * Le dialogue R9.8 indique explicitement si la fermeture inclut des favoris. */
    fun groupMembers(windows: List<TaskWindow>, key: String): List<TaskWindow> =
        windows.filter { it.groupKey == key }.distinctBy { it.id }

    /** Hauteur calculée pour le mini-plan placé À CÔTÉ du titre (R7). */
    fun rowHeightDp(availableDp: Int, visibleCount: Int, density: String = "auto",
                    monitorCount: Int = 5, monitorRows: Int = 1,
                    monitorCellDp: Int = ScreenTargetLayout.CELL_DP): Int {
        // R9.6 : prévoir aussi les marges externes (6dp) et le padding de carte (10dp),
        // sinon la deuxième rangée des numéros est parfois rognée sur S8.
        val verticalInsets = if (monitorCellDp >= ScreenTargetLayout.ERGONOMIC_CELL_DP) 18 else 10
        val minHeight = max(66, if (monitorCount == 0) 0 else monitorRows.coerceAtLeast(1) * monitorCellDp + verticalInsets)
        val maxHeight = minHeight + if (density == "confort") 18 else 10
        if (visibleCount <= 0) return maxHeight
        return (availableDp / visibleCount.coerceAtLeast(1)).coerceIn(minHeight, maxHeight)
    }

    /** R9.7 : le groupe et les lignes d'application ont STRICTEMENT la même hauteur. */
    fun groupHeightDp(rowHeight: Int, visibleCount: Int): Int = rowHeight

    /**
     * Un favori est une ligne indépendante dans Taskbar Touch, jamais un autre onglet
     * ou une nouvelle fenêtre Windows. Les onglets épinglés restent dans leur parent.
     * L'ID original de l'onglet est conservé pour toutes les actions tactiles.
     *
     * Les favoris sont ordonnés par ordre d'épinglage, non par ordre de rafraîchissement
     * de Windows. Les groupes comptent uniquement les entrées non épinglées ; un
     * dernier onglet restant redevient une ligne directe, sans groupe à un élément.
     */
    fun rows(windows: List<TaskWindow>, pinned: Set<String>, openGroupOrder: List<String>): List<TaskRow> {
        val items = windows.distinctBy { it.id }
        val byId = items.associateBy { it.id }
        val byKey = linkedMapOf<String, MutableList<TaskWindow>>()
        items.forEach { byKey.getOrPut(it.groupKey) { mutableListOf() }.add(it) }
        val result = mutableListOf<TaskRow>()
        val consumed = mutableSetOf<String>()
        for (id in pinned) {
            val window = byId[id] ?: continue
            result.add(TaskRow(item = window, favorite = true))
            consumed.add(id)
        }
        fun remaining(key: String): List<TaskWindow> = byKey[key].orEmpty().filterNot { it.id in consumed }
        // Un groupe n'est dépliable que s'il contient AU MOINS 2 éléments non épinglés.
        val openGroups = openGroupOrder.distinct().filter { remaining(it).size > 1 }
        for (key in openGroups) {
            val windowsInGroup = remaining(key)
            if (windowsInGroup.size < 2) continue
            result.add(TaskRow(groupKey = key, groupName = windowsInGroup.first().appName,
                count = windowsInGroup.size, expanded = true, groupRepresentative = windowsInGroup.first()))
            // Ne jamais déplacer les enfants à chaque activation : ordre d'ouverture stable.
            windowsInGroup.forEach { w ->
                result.add(TaskRow(item = w, child = true))
                consumed.add(w.id)
            }
        }
        for ((key, _) in byKey) {
            val windowsInGroup = remaining(key)
            when (windowsInGroup.size) {
                0 -> Unit
                1 -> {
                    result.add(TaskRow(item = windowsInGroup.single()))
                    consumed.add(windowsInGroup.single().id)
                }
                else -> result.add(TaskRow(groupKey = key, groupName = windowsInGroup.first().appName,
                    count = windowsInGroup.size, expanded = false, groupRepresentative = windowsInGroup.first()))
            }
        }
        return result
    }

    /** R9.7 : hauteur visuelle homogène, pas de pondération en fonction du type de ligne. */
    fun rowHeightForRowsDp(availableDp: Int, rows: List<TaskRow>, density: String,
                           monitorCount: Int, monitorRows: Int = 1,
                           monitorCellDp: Int = ScreenTargetLayout.CELL_DP): Int {
        return rowHeightDp(availableDp, rows.size,
            density, monitorCount, monitorRows, monitorCellDp)
    }
}
