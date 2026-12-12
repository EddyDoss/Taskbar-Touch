package com.taskbartouch.app

/** Métadonnées de session seulement : aucune fausse fenêtre maintenue à l'écran.
 * Une déconnexion très brève de l'extension ne doit pas effacer les épingles ni l'ordre.
 * Horloge monotone injectée, sans dépendance Android. */
class SessionPresence(private val graceMs: Long = 30_000L) {
    private val seen = linkedMapOf<String, Long>()
    fun update(present: Set<String>, nowMs: Long): Set<String> {
        for (id in present) seen[id] = nowMs
        seen.entries.removeAll { (id, last) -> id !in present && nowMs - last >= graceMs }
        return seen.keys.toSet()
    }
    fun clear() = seen.clear()
}
