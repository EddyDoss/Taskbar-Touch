package com.taskbartouch.app
fun main(){
    var checks=0
    fun expect(dx:Float,dy:Float,w:Float,d:Float,m:Boolean,c:Boolean,a:RowSwipePolicy.Action){
        check(RowSwipePolicy.resolve(dx,dy,w,d,m,c)==a){"dx=$dx dy=$dy w=$w density=$d"};checks++
    }
    for(d in listOf(1f,2f,3f,4f))for(wDp in listOf(280f,320f,360f,412f))for(sign in listOf(-1f,1f)){
        val w=wDp*d
        expect(sign*w*.1f,0f,w,d,true,true,RowSwipePolicy.Action.NONE)
        expect(sign*w*.50f,0f,w,d,true,true,RowSwipePolicy.Action.MINIMIZE)
        expect(sign*w*.85f,0f,w,d,true,true,RowSwipePolicy.Action.CLOSE)
        expect(sign*w*.50f,0f,w,d,false,true,RowSwipePolicy.Action.NONE)
        expect(sign*w*.85f,0f,w,d,false,true,RowSwipePolicy.Action.CLOSE)
        expect(sign*w*.85f,w,w,d,true,true,RowSwipePolicy.Action.NONE)
    }
    expect(Float.NaN,0f,300f,1f,true,true,RowSwipePolicy.Action.NONE)
    expect(400f,0f,0f,1f,true,true,RowSwipePolicy.Action.NONE)
    expect(300f,0f,300f,1f,false,false,RowSwipePolicy.Action.NONE)
    println("R10.2 SWIPE POLICY: $checks thresholds/directions/densities/invalid cases; no device gesture claimed")
}
