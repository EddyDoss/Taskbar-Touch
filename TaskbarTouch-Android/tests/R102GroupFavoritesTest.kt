package com.taskbartouch.app
private fun t102(id:String,parent:String)=TaskWindow(id,"Tab $id","chrome","s",kind="tab",windowId=parent)
fun main(){
    val g1=R10Policy.windowGroup("p1");val g2=R10Policy.windowGroup("p2")
    val src=listOf(t102("a","p1"),t102("b","p1"),t102("c","p2"),t102("d","p2"),TaskWindow("x","Book","Excel","s"))
    val open=listOf("chrome",g1,g2,"excel")
    val pinned=BrowserGrouping.rows(src,emptySet(),open,linkedSetOf("chrome"))
    check(pinned.first().isGroup && pinned.first().favorite && pinned.first().groupKey=="chrome")
    val both=BrowserGrouping.rows(src,setOf("a"),open,linkedSetOf("chrome",g2))
    check(both.first().item?.id=="a" && both.first().favorite)
    check(both.first{it.groupKey=="chrome"}.count==1)
    check(both.first{it.groupKey==g2}.favorite && both.first{it.groupKey==g2}.parentKey==null)
    check(both.mapNotNull{it.item?.id}.toSet()==src.map{it.id}.toSet())
    check(both.mapNotNull{it.item?.id}.size==5)
    check(BrowserGrouping.rows(listOf(src.first()),emptySet(),emptyList(),setOf("chrome")).single().isGroup)
    check(BrowserGrouping.rows(src,src.map{it.id}.toSet(),open,setOf("chrome",g2)).none{it.isGroup})
    val cleared=BrowserGrouping.rows(src,emptySet(),open)
    check(cleared.none{it.favorite})
    // Exhaustive small combinations of individual/group favourite and expansion flags.
    var cases=0
    for(mask in 0..31)for(groups in 0..7){
        val pins=src.filterIndexed{i,_->mask and (1 shl i)!=0}.map{it.id}.toSet()
        val gp=listOf("chrome",g1,g2).filterIndexed{i,_->groups and (1 shl i)!=0}.toCollection(linkedSetOf())
        val rows=BrowserGrouping.rows(src,pins,open,gp)
        val ids=rows.mapNotNull{it.item?.id}
        check(ids.size==ids.toSet().size)
        check(ids.toSet()==src.map{it.id}.toSet())
        val keys=rows.map{it.item?.id?:it.groupKey}
        val focus=BrowserGrouping.rows(src.map{it.copy(foreground=it.id=="c",lastActive=9999)},pins,open,gp)
        check(keys==focus.map{it.item?.id?:it.groupKey})
        check(rows.filter{it.item?.kind=="tab"}.all{it.item!!.windowId==src.first{x->x.id==it.item!!.id}.windowId})
        cases++
    }
    println("R10.2 GROUP FAVOURITES: $cases combinations, no duplicate task or parent change, one-task headers, stable focus")
}
