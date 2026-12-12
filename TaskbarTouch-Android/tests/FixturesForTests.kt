package com.taskbartouch.app

object SampleData {
    fun screens(count: Int = 5) = (1..count).map { i ->
        TaskDisplay("\\\\.\\DISPLAY$i", "Écran $i", i == 1,
            when(i) { 1 -> 0; 2 -> 1920; 3 -> 3000; 4 -> 4500; else -> 5600 },
            if (i == 3) -250 else 0,
            if (i == 3) 1080 else 1920,
            if (i == 3) 1920 else 1080)
    }

    fun windows(): List<TaskWindow> = listOf(
        w("a1", "Boîte de réception — Support", "Outlook", 1),
        w("a2", "Tickets SAV", "Excel", 2),
        w("a3", "Budget 2026.xlsx", "Excel", 4),
        w("a4", "Suivi des interventions.xlsx", "Excel", 3),
        w("a5", "Rapport intervention.docx", "Word", 1),
        w("a6", "Devis client.docx", "Word", 2),
        w("a7", "Microsoft Teams", "Teams", 4),
        w("a8", "Téléchargements", "Explorer", 1),
        w("a9", "Documentation Zebra", "Edge", 5),
        w("a10", "Portail RH", "Edge", 2),
        w("a11", "PowerShell — ADB", "Terminal", 5),
        w("a12", "Présentations 2026.pptx", "PowerPoint", 2),
        tab("t1", "Extranet Kelly Deli", 3),
        tab("t2", "UPS — Suivi colis", 2),
        tab("t3", "Webmail professionnel", 3),
        tab("t4", "Google Drive — Commandes", 4),
        tab("t5", "Portail support SAV", 2),
        tab("t6", "Agenda équipe", 1),
        tab("t7", "Notion — Projets", 3),
        tab("t8", "YouTube — Musique", 5)
    )

    private fun w(id:String, title:String, app:String, screen:Int) = TaskWindow(id,title,app,"\\\\.\\DISPLAY$screen")
    private fun tab(id:String, title:String, screen:Int) = TaskWindow(id,title,"Chrome","\\\\.\\DISPLAY$screen", "tab", "chrome-main")
}
