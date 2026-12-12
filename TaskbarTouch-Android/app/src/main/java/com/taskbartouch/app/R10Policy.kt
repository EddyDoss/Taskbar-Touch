package com.taskbartouch.app

/** Pure R10 rules. Empty destination means CURRENT monitor, resolved at execution by Windows/Chrome. */
object R10Policy {
    fun destination(explicit: String?, storedFavorite: String?, screens: List<TaskDisplay>): String {
        explicit?.takeIf { it.isNotBlank() }?.let { return it }
        if (storedFavorite.isNullOrBlank()) return ""
        if (screens.any { it.id == storedFavorite }) return storedFavorite
        return screens.firstOrNull { it.primary }?.id ?: screens.firstOrNull()?.id.orEmpty()
    }
    fun select(current: String?, touched: String): String? = if (current == touched) null else touched
    fun computerKey(fingerprint: String): String = fingerprint.filter { it.isLetterOrDigit() }.lowercase()
    fun windowGroup(parent: String) = "browser-window:$parent"
    fun parent(key: String): String? = key.takeIf { it.startsWith("browser-window:") }?.removePrefix("browser-window:")
    const val PIN_GROUP = "windows-pinned-closed"
}
