package com.taskbartouch.app

/** R9.3 : ID unique par navigateur et installation, jamais par titre ou icône. */
fun main() {
    val idChrome = "Chrome._crx_" + "a".repeat(32)
    val idEdge = "MSEdge._crx_" + "b".repeat(32)
    val chat = TaskWindow("chat", "ChatGPT", "chrome", "ecran4", pwaId=idChrome,
        pwaName="ChatGPT", pwaBrowser="chrome")
    val chatOther = chat.copy(id="chat2", monitorId="ecran2")
    val odoo = TaskWindow("odoo", "Odoo", "chrome", "ecran5",
        pwaId="Chrome._crx_" + "c".repeat(32), pwaName="Odoo", pwaBrowser="chrome")
    val edge = TaskWindow("edge", "ChatGPT", "msedge", "ecran1",
        pwaId=idEdge, pwaName="ChatGPT", pwaBrowser="edge")
    check(chat.isVerifiedNativePwa && odoo.isVerifiedNativePwa && edge.isVerifiedNativePwa)
    check(chat.groupKey == chatOther.groupKey)
    check(chat.groupKey != odoo.groupKey)
    check(chat.groupKey != edge.groupKey)
    check(TaskbarLogic.rows(listOf(chat, chatOther, odoo, edge), emptySet(), emptyList())
        .count { it.isGroup && it.groupName == "ChatGPT" } == 1)
    val profile = chat.copy(id="profile", pwaId=idChrome + ".Profile 1")
    check(profile.isVerifiedNativePwa) // Profil Windows Chrome, même si son nom contient un espace.
    val alternate = chat.copy(id="alternate", pwaId="Chrome.CustomAppWithShortcut123")
    check(alternate.isVerifiedNativePwa) // L'agent doit confirmer le raccourci --app-id avant l'envoi.
    val customChannel = chat.copy(id="custom", pwaId="Chrome.UserLevel._crx_" + "d".repeat(32))
    check(customChannel.isVerifiedNativePwa) // Préfixe d'installation Chromium plus long, identité validée par Windows.
    val typedChrome = chat.copy(id="chromium", application="chromium")
    check(typedChrome.isVerifiedNativePwa)
    val chromeTab = chat.copy(id="tab", pwaId=null, pwaName="ChatGPT", pwaBrowser=null)
    check(!chromeTab.isVerifiedNativePwa && chromeTab.groupKey == "chrome")
    val fake = chat.copy(id="fake", pwaId="null", pwaName="null")
    check(!fake.isVerifiedNativePwa && fake.groupKey == "chrome")
    check(!TaskWindow("cmd", "Invite de commandes", "cmd", "ecran1", pwaId=idChrome,
        pwaBrowser="chrome", pwaName="ChatGPT").isVerifiedNativePwa)
    check(!chat.copy(pwaBrowser="edge").isVerifiedNativePwa)
    println("R9.3 PWA IDENTITY / REGROUPING SAFETY TEST: ALL ASSERTIONS OK")
}
