package com.taskbartouch.app
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import kotlin.math.abs

internal class KioskBottomBar(context: Context, style: UiStyle, start:()->Unit, remote:()->Unit):LinearLayout(context) {
    init {
        gravity=Gravity.CENTER_VERTICAL
        setPadding(style.dp(9f),0,style.dp(9f),0)
        background=style.panel(style.surface,18f,style.outlineSoft)
        addView(style.iconButton(R.drawable.ui_start,UiText.get(context,R.string.r10_start),start),LayoutParams(style.dp(48f),style.dp(44f)))
        val handle=style.iconButton(R.drawable.ui_handle,UiText.get(context,R.string.r10_remote),remote)
        var x=0f;var y=0f;var cancelled=false
        handle.setOnTouchListener { view,event ->
            when(event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {x=event.rawX;y=event.rawY;cancelled=false;view.isPressed=true;true}
                MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL -> {cancelled=true;view.isPressed=false;true}
                MotionEvent.ACTION_MOVE -> {if(abs(event.rawX-x)>style.dp(12f) || abs(event.rawY-y)>style.dp(12f))view.isPressed=false;true}
                MotionEvent.ACTION_UP -> {
                    view.isPressed=false
                    val dy=y-event.rawY;val dx=abs(event.rawX-x)
                    if(!cancelled) {
                        if(dy>style.dp(32f) && dy>dx*1.4f) remote()
                        else if(abs(dy)<style.dp(12f) && dx<style.dp(12f)) view.performClick()
                    }
                    true
                }
                else -> true
            }
        }
        addView(handle,LayoutParams(0,style.dp(44f),1f).apply {leftMargin=style.dp(5f);rightMargin=0})
        // The handle owns all remaining width, including the former tray area.
        // The icon stays discreet; the entire bar to the right of Start accepts tap or upward swipe.
    }
}
