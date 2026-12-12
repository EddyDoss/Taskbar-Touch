package com.taskbartouch.app

/** Les épingles concernent uniquement la liste Android, jamais le conteneur Chromium. */
fun main() {
    fun tab(id: String, title: String, parent: String = "chrome-window-27") =
        TaskWindow(id, title, "chrome", "monitor5", kind="tab", windowId=parent)
    val chrome = listOf(tab("t1", "Odoo - Commandes"), tab("t2", "Gmail"),
        tab("t3", "Extranet SAV"), tab("t4", "ChatGPT"))
    val other = TaskWindow("e1", "Explorateur de fichiers", "explorer", "monitor1")
    val all = chrome + other

    val rows = TaskbarLogic.rows(all, linkedSetOf("t1", "t3"), emptyList())
    check(rows.take(2).map { it.item?.id } == listOf("t1", "t3")) { "Favoris en tête et ordre d'épinglage conservé" }
    check(rows.take(2).all { it.favorite && !it.isGroup && it.item?.kind == "tab" })
    check(rows.take(2).all { it.item?.windowId == "chrome-window-27" })
    check(rows.count { it.item?.id == "t1" } == 1 && rows.count { it.item?.id == "t3" } == 1)
    check(rows.single { it.groupKey == "chrome" }.count == 2)

    val open = TaskbarLogic.rows(all, linkedSetOf("t1", "t3"), listOf("chrome"))
    check(open.take(2).all { it.favorite })
    check(open[2].isGroup && open[2].expanded && open[2].count == 2)
    check(open.count { it.item?.id == "t1" } == 1 && open.count { it.item?.id == "t3" } == 1)
    check(open.filter { it.child }.mapNotNull { it.item?.id }.toSet() == setOf("t2", "t4"))

    val almostAll = TaskbarLogic.rows(all, setOf("t1", "t2", "t3"), listOf("chrome"))
    check(almostAll.none { it.isGroup && it.groupKey == "chrome" })
    check(almostAll.count { it.item?.id == "t4" } == 1)
    check(almostAll.single { it.item?.id == "t4" }.let { !it.isGroup && !it.child })

    val allPinned = TaskbarLogic.rows(all, setOf("t1", "t2", "t3", "t4"), listOf("chrome"))
    check(allPinned.none { it.isGroup && it.groupKey == "chrome" })
    check(allPinned.count { it.item?.kind == "tab" } == 4)

    val unpinned = TaskbarLogic.rows(all, emptySet(), emptyList())
    check(unpinned.single { it.groupKey == "chrome" }.count == 4)

    val favourite = chrome[0].copy(foreground=false)
    val decide = TaskbarActionPolicy.decide(favourite, null, "monitor2", "monitor1", false)
    check(decide.destination == "monitor2" && !decide.minimize)
    check(WindowActionPlanner.plan(favourite, decide.destination, false) == WindowActionPlanner.Command.MOVE_TAB)
    check(favourite.windowId == "chrome-window-27") // Aucune action de pin ne crée un HWND ou un autre parent.

    val sameScreen = favourite.copy(monitorId="monitor2", foreground=true)
    val minimize = TaskbarActionPolicy.decide(sameScreen, null, "monitor2", "monitor1", false)
    check(minimize.minimize) // Deuxième appui : minimise le parent de l'onglet.
    val maximize = TaskbarActionPolicy.decide(sameScreen, null, "monitor2", "monitor1", true)
    check(!maximize.minimize && maximize.destination == "monitor2")
    println("R9.4 PINNED TABS: ALL TESTS PASSED")
}
