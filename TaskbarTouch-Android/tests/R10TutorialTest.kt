package com.taskbartouch.app
fun main(){
 val t=TutorialModel();check(!t.next());check(t.step==0)
 check(!t.perform("tap"));check(!t.next())
 check(t.perform("favorite","demo-2"));check(t.favorite=="demo-2")
 t.perform("favorite","demo-2");check(t.favorite==null)
 t.perform("favorite","demo-3");check(!t.next());check(t.step==1)
 check(t.perform("tap"));check(t.screen=="demo-3");check(!t.next())
 check(t.perform("double"));check(t.maximized);check(!t.next())
 check(t.perform("screen","demo-1"));check(t.screen=="demo-1");check(!t.next())
 check(t.perform("minimize"));check(t.minimized && !t.closed);check(!t.next());check(!t.minimized)
 check(t.perform("swipe"));check(t.closed);check(!t.next());check(t.step==6)
 check(t.perform("long"));check(t.next())
 val recovery=TutorialModel();recovery.perform("swipe");check(recovery.closed&&!recovery.complete)
 recovery.retry();check(!recovery.closed&&!recovery.minimized&&!recovery.complete&&recovery.step==0)
 println("R10 TUTORIAL: synthetic event sequence, incomplete steps rejected, all seven gestures, no remote calls")
}
