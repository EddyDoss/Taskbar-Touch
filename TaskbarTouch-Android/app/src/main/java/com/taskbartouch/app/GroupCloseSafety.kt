package com.taskbartouch.app

/** La fenêtre native Chrome n'a pas forcément de parent commun prouvé avec les onglets.
 * Ne pas la fermer en plus des onglets lors d'une fermeture collective : cela pourrait
 * fermer un onglet masqué ou non visible pour l'extension. Une fermeture explicite de
 * CETTE fenêtre reste disponible sur sa ligne. */
object GroupCloseSafety {
    data class Plan(val targets: List<TaskWindow>, val skippedNative: Int)
    fun plan(all: List<TaskWindow>, selected: List<TaskWindow>): Plan {
        val browsersWithTabs = all.filter { it.kind == "tab" && !it.isVerifiedNativePwa }
            .map { AppIdentity.groupKey(it.application) }.toSet()
        val safe = selected.distinctBy { it.id }.filterNot {
            it.kind != "tab" && !it.isVerifiedNativePwa &&
                AppIdentity.groupKey(it.application) in browsersWithTabs
        }
        return Plan(safe, selected.distinctBy { it.id }.size - safe.size)
    }
}
