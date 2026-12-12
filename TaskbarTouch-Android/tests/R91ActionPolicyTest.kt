package com.taskbartouch.app

fun main() {
    val window = TaskWindow("id1", "Mon application", "chrome", "screen2", foreground = false)
    val active = window.copy(foreground = true)
    fun policy(w: TaskWindow, number: String? = null, fav: String? = "screen1", max: Boolean = false) =
        TaskbarActionPolicy.decide(w, number, fav, "screen2", max)

    check(policy(window).destination == "screen1") // Ligne -> favori, même si app inactive.
    check(!policy(window).minimize)
    check(policy(active).destination == "screen1") // Actif sur autre écran => déplacement, pas réduction.
    check(!policy(active).minimize)
    check(policy(active.copy(monitorId = "screen1")).minimize) // Second appui actif sur favori => réduction.
    check(!policy(active, number = "screen2").minimize) // Bouton explicite ne minimise jamais.
    check(policy(active, number = "screen2").destination == "screen2")
    check(!policy(active.copy(monitorId = "screen1"), max = true).minimize) // Double => maximiser.
    check(policy(active.copy(monitorId = "screen1"), max = true).destination == "screen1")
    check(policy(window, fav = null).destination == "screen2") // Repli principal si aucun favori.
    println("R9.1 ACTION POLICY OK — 10 assertions")
}
