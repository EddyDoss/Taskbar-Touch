package com.taskbartouch.app

fun main() {
    fun ok(value: Boolean, message: String) { require(value) { message } }
    val initial = SampleData.windows()
    ok(initial.size == 20, "Fixtures de tests : 20 éléments")
    ok(SampleData.screens(5).count { it.width < it.height } == 1, "Ecran portrait simule")
    ok(AppIdentity.groupKey("WINWORD") == "word" && AppIdentity.groupKey("Microsoft Word") == "word",
        "Groupe Word cohérent malgré les noms de processus")
    ok(AppIdentity.groupKey("msedge") == "edge" && AppIdentity.groupKey("Microsoft Edge") == "edge",
        "Groupe Edge cohérent entre agent Windows et extension")
    val tab = initial.first { it.kind == "tab" }
    ok(WindowActionPlanner.plan(tab, tab.monitorId, false) == WindowActionPlanner.Command.ACTIVATE_TAB,
        "Onglet déjà sur l'écran : activation sans détachement")
    ok(WindowActionPlanner.plan(tab, "autre-écran", false) == WindowActionPlanner.Command.MOVE_TAB,
        "Déplacement d'onglet explicite uniquement si écran différent")
    ok(WindowActionPlanner.plan(tab, tab.monitorId, true) == WindowActionPlanner.Command.MOVE_TAB,
        "Double appui onglet sur écran courant : commande agrandissement, pas activation simple")
    val native = initial.first { it.kind != "tab" }
    ok(WindowActionPlanner.plan(native, native.monitorId, true) == WindowActionPlanner.Command.MOVE_WINDOW,
        "Double appui fenêtre native : commande maximisation sur l'écran courant")
    ok(WindowActionPlanner.plan(native, "autre-écran", true) == WindowActionPlanner.Command.MOVE_WINDOW,
        "Double appui fenêtre native : déplacement et maximisation combinés")
    ok(TaskbarLogic.rowHeightForRowsDp(720,
        List(5) { TaskRow(groupKey="g$it") }, "auto", 5) >= TaskbarLogic.rowHeightDp(720,5,"auto",5),
        "Groupes repliés utilisent intelligemment l'espace")
    val first = TaskbarLogic.rows(initial, emptySet(), emptyList())
    ok(first.size < initial.size, "Regroupement automatique effectif")
    val chrome = first.firstOrNull { it.groupKey == "chrome" }
    ok(chrome != null && chrome.count == 8, "Les onglets Chrome sont regroupes")
    val expanded = TaskbarLogic.rows(initial, emptySet(), listOf("chrome"))
    ok(expanded.first().groupKey == "chrome" && expanded.first().expanded, "Ouverture de groupe en tete")
    ok(expanded.take(9).count { it.child } == 8, "8 onglets visibles apres ouverture")
    val pins = setOf("a1", "a5")
    val f = TaskbarLogic.rows(initial, pins, emptyList())
    ok(f.take(2).all { it.favorite }, "Favoris en premier")
    ok(f.mapNotNull { it.item?.id }.distinct().size == f.mapNotNull { it.item?.id }.size,
        "Jamais de doublon de fenetre")
    val withExpanded = TaskbarLogic.rows(initial, setOf("t1"), listOf("chrome"))
    ok(withExpanded.first().item?.id == "t1" && withExpanded.first().favorite,
        "Favori Chrome reste en tête malgré le groupe ouvert")
    ok(withExpanded[1].groupKey == "chrome" && withExpanded[1].expanded,
        "Groupe actif juste sous les favoris")
    ok(withExpanded.count { it.item?.id == "t1" } == 1,
        "L'onglet favori n'est pas dupliqué dans le groupe")
    ok(withExpanded[1].count == 7, "Compteur du groupe exclut le favori déjà affiché")
    ok(TaskbarLogic.rowHeightDp(700, 3) > TaskbarLogic.rowHeightDp(700, 20), "Taille adaptative")
    ok(TaskbarLogic.rowHeightDp(700, 100, "dense", 2) >= 66, "Minimum en mini-plan une bande")
    ok(TaskbarLogic.rowHeightDp(700, 100, "dense", 5, 2) in 90..100, "Deux bandes de 40dp tiennent dans une ligne compacte")
    ok(TaskbarLogic.rowHeightDp(700, 100, "confort", 5, 2, 48) >= 106, "Option Confort conserve 48dp tactiles")
    ok(ScreenTargetLayout.CELL_DP == 40 && ScreenTargetLayout.COMFORT_CELL_DP == 48,
        "Cellules compactes ou confort sans confusion avec la taille visible")
    ok(TaskbarLogic.groupHeightDp(125, 3) == TaskbarLogic.groupHeightDp(125, 30),
        "R9.7 : groupes identiques en hauteur, quel que soit le nombre de fenêtres")
    ok(TaskbarLogic.groupHeightDp(106, 40) == 106, "Groupe a la même hauteur que la ligne de fenêtre")
    val nonce = "a".repeat(32)
    ok(DiscoveryWire.query(nonce) == "S8PC_DISCOVER_V1|$nonce", "Decouverte ancienne compatible")
    ok(DiscoveryWire.parseResponse("S8PC_HERE_V1|$nonce|PC-ATELIER|18766",nonce)?.port == 18766,
        "Annonce Wi-Fi valide")
    ok(DiscoveryWire.parseResponse("S8PC_HERE_V1|$nonce|PC-ATELIER|18766", "b".repeat(32)) == null,
        "Annonce avec mauvais nonce refusee")
    ok(ConnectionAddress.parse("192.168.1.11")?.port == 18766, "Fallback IP sans port")
    ok(ConnectionAddress.parse("192.168.1.11:18770")?.port == 18770, "Fallback IP avec port")
    // PWA ChatGPT première dans les résultats Chrome : le groupe reste Chrome,
    // chaque enfant garde en revanche sa propre icône.
    val mixedChrome = listOf(
        TaskWindow("pwa", "ChatGPT", "Google Chrome", "2", iconPngBase64="PWA_CHATGPT"),
        TaskWindow("browser", "Ticket SAV", "chrome", "5", iconPngBase64="CHROME")
    )
    val chromeRow = TaskbarLogic.rows(mixedChrome, emptySet(), emptyList()).single()
    ok(chromeRow.isGroup && AppIdentity.fixedGroupBrand(chromeRow.groupKey) == "chrome",
        "L'en-tête Chrome est indépendant de l'icône de la première PWA")
    ok(chromeRow.groupRepresentative?.iconPngBase64 == "PWA_CHATGPT",
        "Régression reproduite : premier représentant PWA")
    val expandedChrome = TaskbarLogic.rows(mixedChrome, emptySet(), listOf("chrome"))
    ok(expandedChrome.any { it.item?.iconPngBase64 == "PWA_CHATGPT" },
        "L'icône individuelle ChatGPT reste intacte")
    ok(AppIdentity.fixedGroupBrand("edge") == "edge" && AppIdentity.fixedGroupBrand("excel") == null,
        "Edge brandé et autres applications inchangées")

    val horizontal = SampleData.screens(5).map { it.copy(y = 0, height = 1080) }
    val flat = ScreenTargetLayout.plan(horizontal, 220)
    ok(flat.lanes == 2 && flat.widthDp == 120 && flat.heightDp == 80,
        "Cinq écrans côte à côte se replient en mini-plan 3+2 sans étirement")
    ok(flat.slots.size == 5 && flat.slots.all { it.x >= 0 && it.x + 40 <= flat.widthDp &&
        it.y >= 0 && it.y + 40 <= flat.heightDp }, "Toutes les cellules du plan compact restent visibles")
    val aligned = ScreenTargetLayout.plan(horizontal, 220, false)
    ok(aligned.lanes == 1 && aligned.widthDp == 200 && aligned.heightDp == 40,
        "Option ligne horizontale : cinq boutons contigus sur une ligne")
    ok(ScreenTargetLayout.plan(horizontal, 120, false).lanes == 2,
        "Option alignée replie sans rognage si la largeur est insuffisante")
    val stacked = listOf(
        TaskDisplay("u", "Haut", x=0, y=-1200, width=1920, height=1080),
        TaskDisplay("d", "Bas", x=0, y=0, width=1920, height=1080)
    )
    val layout = ScreenTargetLayout.plan(stacked, 320)
    ok(layout.lanes == 2 && layout.slots[0].y != layout.slots[1].y,
        "Disposition moniteurs haut/bas toujours reflétée")
    ok(ScreenTargetLayout.plan(stacked, 320, false).lanes == 1, "Alignement horizontal toujours disponible")
    val five = listOf(
        TaskDisplay("5", "E5", x=0, y=0),
        TaskDisplay("2", "E2", x=1920, y=0),
        TaskDisplay("1", "E1", x=3840, y=0),
        TaskDisplay("4", "E4", x=700, y=1200),
        TaskDisplay("3", "E3", x=2100, y=1200)
    )
    val miniMap = ScreenTargetLayout.plan(five, 220)
    val positions = miniMap.slots.associateBy { it.id }
    ok(miniMap.lanes == 2 && miniMap.widthDp == 120 && miniMap.heightDp == 80,
        "Disposition cinq moniteurs type photo en 120x80dp")
    ok(positions.getValue("5").x < positions.getValue("2").x &&
        positions.getValue("2").x < positions.getValue("1").x &&
        positions.getValue("4").y > positions.getValue("5").y &&
        positions.getValue("4").x < positions.getValue("3").x,
        "Ordres gauche/droite et haut/bas préservés")
    ok(TaskbarLogic.rowHeightDp(600, 30, "auto", 5, miniMap.lanes) == 90,
        "Ligne compacte sans deuxième rangée pleine largeur")
    ok(ScreenTargetLayout.plan(five, 220, cellDp=48).heightDp == 96,
        "Densité Confort : 48dp de toucher sans décalage de plan")
    val all = SampleData.windows()
    val hidden = TaskbarLogic.visible(all, setOf("a1"), setOf("excel"))
    ok(hidden.none { it.id == "a1" || it.groupKey == "excel" }, "Masquage sans fermer les programmes")
    ok(hidden.size < all.size && all.size == 20, "La source Windows n'est pas modifiee par masquage")
    println("TESTS LOGIQUE OK : favoris, densite, groupes, moniteurs, decouverte et adresse manuelle")
}
