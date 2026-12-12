package com.taskbartouch.app

/** Non-régression métier : hauteur, regroupement, favoris, ordre inchangé après activation. */
fun main() {
    val chrome = listOf(
        TaskWindow("tab1", "Odoo", "chrome", "screen2", kind="tab", windowId="bw_27"),
        TaskWindow("tab2", "Gmail", "chrome", "screen2", kind="tab", windowId="bw_27"),
        TaskWindow("tab3", "ChatGPT", "chrome", "screen2", kind="tab", windowId="bw_27")
    )
    val others = listOf(
        TaskWindow("excel", "Classeur", "EXCEL", "screen5"),
        TaskWindow("explorer", "Documents", "explorer", "screen5")
    )
    val all = chrome + others
    val before = TaskbarLogic.rows(all, emptySet(), emptyList())
    val foregroundChanged = all.map { if (it.id == "excel") it.copy(foreground=true, lastActive=1_000_000) else it }
    val after = TaskbarLogic.rows(foregroundChanged, emptySet(), emptyList())
    check(before.map { it.groupKey ?: it.item?.id } == after.map { it.groupKey ?: it.item?.id })
    check(TaskbarLogic.groupHeightDp(100, 2) == 100)
    check(TaskbarLogic.groupHeightDp(100, 30) == 100)
    val expanded = TaskbarLogic.rows(all, emptySet(), listOf("chrome"))
    check(expanded.first().groupKey == "chrome")
    check(expanded.drop(1).take(3).map { it.item?.id } == listOf("tab1","tab2","tab3"))
    val expandedAfter = TaskbarLogic.rows(foregroundChanged, emptySet(), listOf("chrome"))
    check(expanded.map { it.item?.id ?: "group" } == expandedAfter.map { it.item?.id ?: "group" })
    val pinned = TaskbarLogic.rows(all, linkedSetOf("tab2"), listOf("chrome"))
    check(pinned.first().favorite && pinned.first().item?.windowId == "bw_27")
    check(pinned.count { it.item?.id == "tab2" } == 1)
    check(pinned.first { it.groupKey == "chrome" }.count == 2)
    check(TaskbarActionPolicy.decide(chrome[0],null,"screen5","screen1",false).destination == "screen5")
    println("R9.7 STABLE ROWS : hauteur homogène, groupes et onglets favoris OK")
}
