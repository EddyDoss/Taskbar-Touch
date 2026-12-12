package com.taskbartouch.app

/** Synthetic desktop state. No Pairing, NetworkClient or real Windows identifier can enter this model. */
class TutorialModel {
    companion object { val lessons=listOf("favorite","tap","double","screen","minimize","swipe","long") }
    val lessonCount:Int get()=lessons.size
    var step=0;private set
    var complete=false;private set
    var favorite:String?=null;private set
    var screen="demo-1";private set
    var maximized=false;private set
    var minimized=false;private set
    var active=false;private set
    var closed=false;private set
    var placement="normal";private set
    fun perform(event:String,screenId:String?=null):Boolean {
        when(event){
            "favorite" -> favorite=if(favorite==screenId)null else screenId
            "tap" -> {
                val destination=favorite?:screen
                if(active && !minimized && screen==destination) { minimized=true;active=false }
                else {screen=destination;minimized=false;active=true;closed=false}
            }
            "double" -> {
                val onTarget=favorite==null || favorite==screen
                screen=favorite?:screen;maximized=if(onTarget)!maximized else true
                placement=if(maximized)"maximize" else "normal";minimized=false;closed=false;active=true
            }
            "screen" -> {screen=screenId?:screen;minimized=false;closed=false;active=true}
            "minimize" -> {minimized=true;active=false}
            "swipe" -> {closed=true;minimized=false;active=false}
        }
        if(event==lessons[step])complete=true
        return complete
    }
    fun arrange(layout:String,screenId:String?=null):Boolean {
        if(layout !in setOf("left","right","maximize"))return complete
        screen=screenId?:favorite?:screen;active=true;closed=false;minimized=false
        maximized=if(layout=="maximize")!maximized else false
        placement=if(layout=="maximize" && !maximized)"normal" else layout
        if(lessons[step]=="screen")complete=true
        return complete
    }
    fun retry() {
        complete=false;closed=false;minimized=false;active=false;maximized=false;placement="normal"
    }
    fun next():Boolean {
        if(!complete)return false
        if(step==lessons.lastIndex)return true
        step++;complete=false
        // Reopen synthetic window between lessons, never disappear with its exercise controls.
        closed=false;minimized=false;active=false
        return false
    }
}
