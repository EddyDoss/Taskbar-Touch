package com.taskbartouch.app
fun main(){
    fun item(id:String,parent:String?)=TaskRow(item=TaskWindow(id,id,"Chrome","s"),parentKey=parent)
    val rows=listOf(TaskRow(groupKey="chrome",expanded=true),
        TaskRow(groupKey="p1",expanded=true,parentKey="chrome"),item("a","p1"),item("b","p1"),
        TaskRow(groupKey="p2",expanded=true,parentKey="chrome"),item("c","p2"),item("x",null))
    val marked=GroupBoundaries.decorate(rows)
    check(marked.map{it.sectionEnds}==listOf(0,0,0,1,0,2,0))
    check(marked.map{it.copy(sectionEnds=0)}==rows)
    check(GroupBoundaries.decorate(emptyList()).isEmpty())
    val simple=listOf(TaskRow(groupKey="pwa",expanded=true),item("a","pwa"),item("x",null))
    check(GroupBoundaries.decorate(simple).map{it.sectionEnds}==listOf(0,1,0))
    check(GroupBoundaries.decorate(listOf(TaskRow(groupKey="chrome",expanded=false),item("x",null))).all{it.sectionEnds==0})
    println("R10.2 GROUP SEPARATORS: nested/root boundaries marked without extra rows, sizes, IDs or position changes")
}
