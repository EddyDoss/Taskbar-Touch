package com.taskbartouch.app

import android.app.Dialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import kotlin.math.abs

/** Safe sheets: content retains its scroll/slider gestures; only the handle drags the sheet. */
internal open class InactivityDialog(context: Context, private val idleMs: Long): Dialog(context, android.R.style.Theme_Material_NoActionBar) {
    init { requestWindowFeature(android.view.Window.FEATURE_NO_TITLE) }
    private val handler=Handler(Looper.getMainLooper())
    private var down=false
    private var closing=false
    private var immediate=false
    private var timeoutHolds=0
    private var body: View?=null
    private val expire=object:Runnable {
        override fun run(){if(down || timeoutHolds>0)handler.postDelayed(this,500L) else dismiss()}
    }
    fun resetTimer(){handler.removeCallbacks(expire);if(isShowing && !closing && timeoutHolds==0)handler.postDelayed(expire,idleMs)}
    protected fun pauseTimeout() { timeoutHolds++; handler.removeCallbacks(expire) }
    protected fun resumeTimeout() { timeoutHolds=(timeoutHolds-1).coerceAtLeast(0); resetTimer() }
    protected fun setSheetContent(content: View) {
        body=content
        val gutter=(context.resources.displayMetrics.density*8).toInt()
        val host=FrameLayout(context).apply {
            setPadding(gutter,gutter,gutter,gutter)
            setOnApplyWindowInsetsListener { v,i ->
                val cutout = if(android.os.Build.VERSION.SDK_INT>=28) i.displayCutout else null
                val top=maxOf(gutter,i.systemWindowInsetTop,cutout?.safeInsetTop ?: 0)
                val left=maxOf(gutter,i.systemWindowInsetLeft,cutout?.safeInsetLeft ?: 0)
                val right=maxOf(gutter,i.systemWindowInsetRight,cutout?.safeInsetRight ?: 0)
                val bottom=maxOf(gutter,i.systemWindowInsetBottom,cutout?.safeInsetBottom ?: 0)
                v.setPadding(left,top,right,bottom)
                i
            }
        }
        host.addView(content,FrameLayout.LayoutParams(-1,-1))
        setContentView(host)
    }
    override fun show() {
        closing=false
        super.show()
        window?.apply {
            decorView.setPadding(0,0,0,0)
            // Reserve system/cutout insets inside the host, not a floating AlertDialog frame.
            @Suppress("DEPRECATION")
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes=attributes.apply{dimAmount=0.32f;windowAnimations=0}
        }
        body?.post {if(isShowing && !closing)body?.let(UiMotion::openPanel)}
        window?.decorView?.requestApplyInsets()
        resetTimer()
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if(closing)return true
        if(event.actionMasked==MotionEvent.ACTION_DOWN){down=true;body?.let { UiMotion.settle(it) }}
        if(event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL)down=false
        resetTimer()
        return super.dispatchTouchEvent(event)
    }
    private fun finishDismiss(){super.dismiss()}
    fun dismissImmediately(){
        handler.removeCallbacksAndMessages(null);body?.animate()?.cancel();closing=false;immediate=true
        try {dismiss()} finally {immediate=false}
    }
    override fun dismiss() {
        if(closing || !isShowing)return
        closing=true;handler.removeCallbacksAndMessages(null)
        val view=body
        val activity=context as? android.app.Activity
        // Lifecycle shutdown must never wait for an animation or leave a leaked window behind.
        if(immediate || view==null || activity?.isFinishing==true || activity?.isDestroyed==true)finishDismiss()
        else UiMotion.closePanel(view) { finishDismiss() }
    }
    fun closingHandle(view: View) {
        var x=0f;var y=0f;var dragging=false
        view.setOnTouchListener { _,e ->
            val dy=e.rawY-y
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {x=e.rawX;y=e.rawY;dragging=false;true}
                MotionEvent.ACTION_MOVE -> {
                    if(dy>16*context.resources.displayMetrics.density && dy>abs(e.rawX-x)*1.4f)dragging=true
                    if(dragging)body?.translationY=dy.coerceAtLeast(0f)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if(dragging && dy>context.resources.displayMetrics.density*64f && dy>abs(e.rawX-x)*1.4f)dismiss()
                    else {body?.let(UiMotion::restorePanel);if(!dragging && abs(dy)<12*context.resources.displayMetrics.density)view.performClick()}
                    true
                }
                MotionEvent.ACTION_CANCEL -> {body?.let(UiMotion::restorePanel);true}
                else -> true
            }
        }
    }
}
