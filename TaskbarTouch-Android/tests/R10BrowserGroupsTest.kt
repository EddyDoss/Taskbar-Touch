package com.taskbartouch.app
private fun tab10(id:String,parent:String,app:String="chrome")=TaskWindow(id,"Tab $id",app,"s",kind="tab",windowId=parent)
fun main() {
 val one=listOf(tab10("a","p1"),tab10("b","p1"))
 val simple=BrowserGrouping.rows(one,emptySet(),listOf("chrome"))
 check(simple.size==3 && simple.count{it.isGroup}==1)
 val windows=one+listOf(tab10("c","p2"),tab10("d","p2"))
 val group2=R10Policy.windowGroup("p2")
 val expanded=BrowserGrouping.rows(windows,emptySet(),listOf(group2,"chrome"))
 check(expanded.count{it.isGroup}==3)
 check(expanded.filter{it.item!=null}.map{it.item!!.id}==listOf("c","d"))
 check(expanded[1].groupKey==group2)
 check(BrowserGrouping.members(windows,group2).map{it.id}==listOf("c","d"))
 val pins=linkedSetOf("d")
 val pinned=BrowserGrouping.rows(windows,pins,listOf(group2,"chrome"))
 check(pinned.first().favorite && pinned.first().item!!.id=="d")
 check(pinned.count{it.item?.id=="d"}==1)
 check(pinned.first{it.groupKey==group2}.count==1)
 val ids=pinned.map{it.item?.id ?: it.groupKey}
 val focussed=BrowserGrouping.rows(windows.map{it.copy(foreground=it.id=="c",lastActive=999)},pins,listOf(group2,"chrome"))
 check(ids==focussed.map{it.item?.id ?: it.groupKey})
 val pwa=TaskWindow("pwa","Same name","chrome","s",pwaId="Chrome._crx_"+"a".repeat(32),pwaName="An arbitrary site",pwaBrowser="chrome")
 val edge=pwa.copy(id="edge",application="msedge",pwaId="MSEdge._crx_"+"a".repeat(32),pwaBrowser="edge")
 val distinct=BrowserGrouping.rows(windows+listOf(pwa,edge),emptySet(),emptyList())
 check(distinct.count{it.item?.isVerifiedNativePwa==true}==2)
 val native=TaskWindow("native","Browser native","chrome","s")
 check(BrowserGrouping.rows(windows+native,emptySet(),listOf("chrome")).any{it.item?.id=="native"})
 for(n in 1..100) {
   val many=(0 until n).map{tab10("t$it","p${it%4}")}
   val opened=listOf("chrome")+(0..3).map{R10Policy.windowGroup("p$it")}
   val rows=BrowserGrouping.rows(many,setOf("t0"),opened)
   val visible=rows.mapNotNull{it.item?.id}
   check(visible.size==visible.toSet().size)
   check(visible.toSet()==many.map{it.id}.toSet())
 }
 println("R10 GROUPS: hierarchy, single-parent simplification, session pins, stable focus, PWA separation, 100 population cases")
}
