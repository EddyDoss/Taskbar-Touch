package com.taskbartouch.app

/** Régression exacte reproduite par la photo utilisateur : null (10) et apps Windows faussement PWA. */
fun main() {
    check(AppIdentity.optionalText(null) == null)
    check(AppIdentity.optionalText("") == null)
    check(AppIdentity.optionalText("null") == null)
    check(AppIdentity.optionalText(" NULL ") == null)
    check(AppIdentity.optionalText("undefined") == null)
    check(AppIdentity.optionalText(" ChatGPT ") == "ChatGPT")

    // En R9.1 le JSON nullable natif produisait littéralement "null" pour les trois champs.
    // Même si une ancienne version de l'APK fournissait encore ces textes, la politique ne
    // doit plus les considérer comme un AppUserModelID ou un nom de PWA.
    val ordinary = listOf(
        TaskWindow("1", "cmd.exe", "cmd", "monitor1", pwaId="null", pwaName="null", pwaBrowser="null"),
        TaskWindow("2", "CARTER CASH.xlsx", "EXCEL", "monitor5", pwaId="null", pwaName="null", pwaBrowser="null"),
        TaskWindow("3", "Explorateur de fichiers", "explorer", "monitor3", pwaId="null", pwaName="null", pwaBrowser="null"),
        TaskWindow("4", "Outlook", "olk", "monitor5", pwaId="null", pwaName="null", pwaBrowser="null"),
        TaskWindow("5", "spacedesk", "spacedesk", "monitor5", pwaId="null", pwaName="null", pwaBrowser="null")
    )
    val expected = listOf("cmd", "excel", "explorer", "outlook", "spacedesk")
    check(ordinary.map { it.groupKey } == expected) { ordinary.map { it.groupKey } }
    check(ordinary.none { it.isVerifiedNativePwa })
    check(ordinary.map { it.appName } == listOf("Cmd", "Excel", "Explorateur", "Outlook", "Spacedesk"))
    check(ordinary.none { it.subtitleName.startsWith("PWA") })
    val rows = TaskbarLogic.rows(ordinary, emptySet(), emptyList())
    check(rows.size == ordinary.size)
    check(rows.none { it.isGroup })
    check(rows.none { it.groupName.equals("null", true) })

    val validId = "Chrome._crx_" + "a".repeat(32)
    val validEdgeId = "MSEdge._crx_" + "b".repeat(32)
    val chatgpt = TaskWindow("6", "ChatGPT", "chrome", "monitor2", pwaId=validId, pwaName="ChatGPT", pwaBrowser="chrome")
    val sameApp = TaskWindow("7", "ChatGPT autre discussion", "chrome", "monitor3", pwaId=validId, pwaName="ChatGPT", pwaBrowser="chrome")
    val onEdge = TaskWindow("8", "ChatGPT", "msedge", "monitor4", pwaId=validEdgeId, pwaName="ChatGPT", pwaBrowser="edge")
    check(chatgpt.isVerifiedNativePwa)
    check(chatgpt.appName == "ChatGPT")
    check(chatgpt.groupKey == sameApp.groupKey)
    check(onEdge.isVerifiedNativePwa)
    check(onEdge.groupKey != chatgpt.groupKey)
    val appRows = TaskbarLogic.rows(ordinary + listOf(chatgpt, sameApp, onEdge), emptySet(), emptyList())
    check(appRows.any { it.isGroup && it.groupName == "ChatGPT" && it.count == 2 })
    check(appRows.any { it.item?.id == "8" })
    check(appRows.none { it.isGroup && it.groupName.equals("null", true) })

    // AUMID éventuellement valide sur le mauvais processus ou navigateur : rejet.
    check(!TaskWindow("9", "Cmd", "cmd", "m1", pwaId=validId, pwaName="ChatGPT", pwaBrowser="chrome").isVerifiedNativePwa)
    check(!TaskWindow("10", "Chrome", "chrome", "m1", pwaId=validId, pwaName="ChatGPT", pwaBrowser="edge").isVerifiedNativePwa)
    check(!TaskWindow("11", "Chrome", "chrome", "m1", pwaId="null", pwaName="ChatGPT", pwaBrowser="chrome").isVerifiedNativePwa)
    check(!AppIdentity.isPwa("pwa|chrome|null"))
    check(AppIdentity.groupKey("pwa|chrome|null") == "chrome")
    check(AppIdentity.groupKey("pwa|edge|null") == "edge")
    check(AppIdentity.isPwa("pwa|chrome|ChatGPT"))
    check(AppIdentity.displayName("pwa|chrome|ChatGPT") == "ChatGPT")
    println("R9.2 PWA NULL REGRESSION: ALL ASSERTIONS OK")
}
