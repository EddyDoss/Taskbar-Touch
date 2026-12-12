package com.taskbartouch.app

/** R9.8 : la fermeture d'un groupe doit cibler ses membres réels, y compris les favoris. */
fun main() {
    val a = TaskWindow("tab_a", "Odoo", "chrome", "screen2", kind = "tab", windowId = "bw_25")
    val b = TaskWindow("tab_b", "Gmail", "chrome", "screen2", kind = "tab", windowId = "bw_25")
    val c = TaskWindow("browser", "Autre profil", "chrome", "screen3", kind = "window")
    val d = TaskWindow("excel", "Classeur", "EXCEL", "screen5")
    val windows = listOf(a, b, c, d)
    val pinned = linkedSetOf("tab_b")
    val rows = TaskbarLogic.rows(windows, pinned, emptyList())
    check(rows.first().favorite && rows.first().item?.id == "tab_b")
    check(rows.first { it.groupKey == "chrome" }.count == 2)
    val group = TaskbarLogic.groupMembers(windows, "chrome")
    check(group.map { it.id } == listOf("tab_a", "tab_b", "browser"))
    check(group.count { it.id in pinned } == 1)
    check(TaskbarLogic.groupMembers(windows, "excel").single().id == "excel")
    check(TaskbarLogic.groupMembers(windows + a, "chrome").size == 3)
    println("R9.8 GROUP CLOSE : cibles exactes, onglets et favoris conservés avant confirmation")
}
