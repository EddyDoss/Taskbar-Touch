package com.taskbartouch.app
import android.os.Clock
import android.view.MotionEvent
import android.view.View

fun main(){
    val events=mutableListOf<String>();var tests=0
    fun fresh():View {KioskTouchGestures.cancelPending();Clock.reset();events.clear();return View()}
    fun install(v:View,id:String="a")=KioskTouchGestures.install(v,id,{events.add("tap:$id")},{events.add("double:$id")},{events.add("long:$id")},{events.add("close:$id")})
    var v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_UP,time=40);Clock.advance(340);check(events==listOf("tap:a"));tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_UP,time=40);v.send(MotionEvent.ACTION_DOWN,time=100);v.send(MotionEvent.ACTION_UP,time=140);Clock.advance(1000);check(events==listOf("double:a"));tests++
    v=fresh();install(v);val other=View();install(other,"b");v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_UP,time=40);other.send(MotionEvent.ACTION_DOWN,time=70);check(events==listOf("tap:a"));other.send(MotionEvent.ACTION_UP,time=100);Clock.advance(400);check(events==listOf("tap:a","tap:b"));tests++
    for(dx in listOf(-240f,240f)){
        v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=20+dx,time=90);check(v.translationX==dx);v.send(MotionEvent.ACTION_UP,x=20+dx,time=100);check(events==listOf("close:a"));Clock.advance(1000);check(events.size==1);tests++
    }
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=75f,time=80);v.send(MotionEvent.ACTION_UP,x=75f,time=100);Clock.advance(1000);check(events.isEmpty());check(v.translationX==0f);tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,y=180f,time=90);v.send(MotionEvent.ACTION_UP,y=180f,time=100);Clock.advance(1000);check(events.isEmpty());tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);Clock.advance(500);check(events==listOf("long:a"));v.send(MotionEvent.ACTION_UP,time=550);Clock.advance(1000);check(events.size==1);tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);Clock.advance(100);install(v,"recycled");Clock.advance(700);check(events.isEmpty());tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_POINTER_DOWN,time=40);v.send(MotionEvent.ACTION_MOVE,x=260f,time=80);v.send(MotionEvent.ACTION_UP,x=260f,time=100);Clock.advance(1000);check(events.isEmpty());tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=250f,time=100);v.send(MotionEvent.ACTION_CANCEL,x=250f,time=120);Clock.advance(1000);check(events.isEmpty());check(v.translationX==0f);tests++
    fun installTwo(v:View, stages:MutableList<String> = mutableListOf())=KioskTouchGestures.install(v,"a",
        {events.add("tap:a")},{events.add("double:a")},{events.add("long:a")},{events.add("close:a")},
        swipeMinimize={events.add("minimize:a")},swipeStage={stages.add(it.name)})
    for(dx in listOf(-150f,150f)){
        v=fresh();val stages=mutableListOf<String>();installTwo(v,stages)
        v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=20+dx,time=90)
        check(events.isEmpty());check(stages.last()=="MINIMIZE")
        v.send(MotionEvent.ACTION_UP,x=20+dx,time=100);check(events==listOf("minimize:a"));check(v.translationX==0f)
        Clock.advance(1000);check(events.size==1);tests++
    }
    for(dx in listOf(-240f,240f)){
        v=fresh();installTwo(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=20+dx,time=90)
        check(events.isEmpty());v.send(MotionEvent.ACTION_UP,x=20+dx,time=100)
        check(events==listOf("close:a"));Clock.advance(1000);check(events.size==1);tests++
    }
    v=fresh();val stages=mutableListOf<String>();installTwo(v,stages)
    v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=270f,time=60)
    v.send(MotionEvent.ACTION_MOVE,x=170f,time=90);v.send(MotionEvent.ACTION_UP,x=170f,time=120)
    check(stages==listOf("NONE","CLOSE","MINIMIZE"));check(events==listOf("minimize:a"));tests++
    v=fresh();installTwo(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=270f,time=60)
    v.send(MotionEvent.ACTION_MOVE,x=45f,time=90);v.send(MotionEvent.ACTION_UP,x=45f,time=120)
    Clock.advance(1000);check(events.isEmpty());tests++
    v=fresh();install(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,x=170f,time=90)
    v.send(MotionEvent.ACTION_UP,x=170f,time=120);Clock.advance(1000);check(events.isEmpty());tests++ // group without partial action
    v=fresh();installTwo(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_MOVE,y=170f,time=90)
    v.send(MotionEvent.ACTION_UP,y=170f,time=120);Clock.advance(1000);check(events.isEmpty());tests++
    v=fresh();installTwo(v);v.send(MotionEvent.ACTION_DOWN,time=0);v.send(MotionEvent.ACTION_UP,time=35)
    v.send(MotionEvent.ACTION_DOWN,time=100);v.send(MotionEvent.ACTION_UP,time=140);Clock.advance(1000)
    check(events==listOf("double:a"));tests++
    KioskTouchGestures.cancelPending();println("GESTURES: $tests deterministic scenarios passed against production KioskTouchGestures. Fake View/Handler; not hardware touch/animation validation.")
}
