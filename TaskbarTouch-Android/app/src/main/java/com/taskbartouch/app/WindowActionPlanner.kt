package com.taskbartouch.app

/** Choisit la commande unique : le double-tap écran est exclusif (pas de premier move).
 *  Pour un agrandissement, la commande MOVE est indispensable même sur l'écran courant. */
object WindowActionPlanner {
    enum class Command { ACTIVATE_WINDOW, MOVE_WINDOW, ACTIVATE_TAB, MOVE_TAB }
    fun plan(window: TaskWindow, destination: String, maximize: Boolean): Command = when {
        window.kind == "tab" && window.monitorId == destination && !maximize -> Command.ACTIVATE_TAB
        window.kind != "tab" && window.monitorId == destination && !maximize -> Command.ACTIVATE_WINDOW
        window.kind == "tab" -> Command.MOVE_TAB
        else -> Command.MOVE_WINDOW
    }
}
