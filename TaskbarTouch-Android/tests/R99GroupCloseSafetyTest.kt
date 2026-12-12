package com.taskbartouch.app
fun main() {
    val tab = TaskWindow("t", "Onglet", "chrome", "s", kind="tab", windowId="bw1")
    val hidden = tab.copy(id="hidden")
    val native = TaskWindow("n", "Chrome", "chrome", "s")
    val otherProfile = native.copy(id="n2")
    val excel = TaskWindow("x", "Excel", "excel", "s")
    val all = listOf(tab, hidden, native, otherProfile, excel)
    val visible = TaskbarLogic.visible(all, setOf("hidden"), emptySet())
    val plan = GroupCloseSafety.plan(all, TaskbarLogic.groupMembers(visible,"chrome"))
    check(plan.targets == listOf(tab));check(plan.skippedNative == 2)
    check(GroupCloseSafety.plan(listOf(native,otherProfile),listOf(native,otherProfile)).targets.size==2)
    val pwa = native.copy(id="pwa",pwaId="Chrome._crx_" + "a".repeat(32),pwaName="Application",pwaBrowser="chrome")
    check(GroupCloseSafety.plan(all+pwa,listOf(pwa)).targets.single()==pwa)
    check(GroupCloseSafety.plan(all,listOf(excel)).targets.single()==excel)
    check(GroupCloseSafety.plan(all,listOf(tab,tab)).targets.size==1)
    println("R9.9 : fermeture collective sans fermer les parents ambigus, PWA et favoris préservés")
}
