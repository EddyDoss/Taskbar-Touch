package com.taskbartouch.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Locally drawn illustrative Windows desktop. Never captures any screen or document. */
internal class TutorialDesktopView(context:Context, private val style:UiStyle):View(context) {
    private data class Scene(val screens:Int=3,val index:Int=0,val placement:String="normal",val minimized:Boolean=false,
                             val closed:Boolean=false,val active:Boolean=false)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var scene=Scene();private var before=scene
    private var progress=1f;private var motion:ValueAnimator?=null
    private val title=UiText.get(context,R.string.r102_demo_budget)
    fun update(model:TutorialModel,mono:Boolean) {
        val next=Scene(if(mono)1 else 3,((model.screen.substringAfterLast('-').toIntOrNull()?:1)-1).coerceIn(0,if(mono)0 else 2),
            model.placement,model.minimized,model.closed,model.active)
        if(next==scene)return
        motion?.cancel();before=scene;scene=next;progress=1f
        if(UiMotion.enabled(context) && before.screens==scene.screens) {
            motion=ValueAnimator.ofFloat(0f,1f).apply {
                duration=180L
                addUpdateListener{progress=it.animatedValue as Float;invalidate()}
                start()
            }
        }
        invalidate()
    }
    override fun onDetachedFromWindow(){motion?.cancel();super.onDetachedFromWindow()}
    private fun d(n:Float)=n*resources.displayMetrics.density
    private fun rect(canvas:Canvas,box:RectF,color:Int,radius:Float=6f) {
        paint.color=color;paint.style=Paint.Style.FILL;canvas.drawRoundRect(box,d(radius),d(radius),paint)
    }
    private fun label(canvas:Canvas,text:String,x:Float,y:Float,size:Float,color:Int,maxWidth:Float) {
        paint.color=color;paint.textSize=d(size);paint.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        var shown=text
        while(shown.length>1 && paint.measureText(shown)>maxWidth)shown=shown.dropLast(1)
        canvas.drawText(shown,x,y,paint)
    }
    private fun monitors(count:Int):List<RectF> {
        val gap=d(10f);val margin=d(12f);val w=(width-margin*2-gap*(count-1))/count
        val h=if(count==1)(height-d(38f)).coerceAtMost(w*.58f) else (w*.66f).coerceAtMost(height-d(40f))
        val top=(height-h-d(22f))/2f
        return (0 until count).map {i->val x=margin+i*(w+gap);RectF(x,top,x+w,top+h)}
    }
    private fun windowRect(s:Scene,monitors:List<RectF>):RectF {
        val base=monitors[s.index.coerceAtMost(monitors.lastIndex)]
        val b=RectF(base.left+d(3f),base.top+d(3f),base.right-d(3f),base.bottom-d(9f))
        return when(s.placement){
            "maximize"->b
            "left"->RectF(b.left,b.top,b.centerX(),b.bottom)
            "right"->RectF(b.centerX(),b.top,b.right,b.bottom)
            else->RectF(b.left+b.width()*.16f,b.top+b.height()*.12f,b.right-b.width()*.10f,b.bottom-b.height()*.10f)
        }
    }
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        if(width<=0 || height<=0)return
        val monitors=monitors(scene.screens)
        monitors.forEachIndexed {i,m ->
            rect(canvas,m,style.rowStroke,7f)
            val screen=RectF(m.left+d(2f),m.top+d(2f),m.right-d(2f),m.bottom-d(2f))
            rect(canvas,screen,if(style.light)0xFFE1EBF8.toInt() else 0xFF122238.toInt(),6f)
            rect(canvas,RectF(m.left+d(4f),m.bottom-d(8f),m.right-d(4f),m.bottom-d(3f)),style.surfaceRaised,2f)
            val stand=RectF(m.centerX()-d(9f),m.bottom+d(2f),m.centerX()+d(9f),m.bottom+d(4f))
            rect(canvas,stand,style.rowStroke,1f)
            label(canvas,"${i+1}",m.centerX()-d(3f),m.bottom+d(19f),10f,style.secondary,m.width())
        }
        if(!scene.closed && !scene.minimized) {
            val target=windowRect(scene,monitors);val origin=windowRect(before,monitors)
            val r=RectF(origin.left+(target.left-origin.left)*progress,origin.top+(target.top-origin.top)*progress,
                origin.right+(target.right-origin.right)*progress,origin.bottom+(target.bottom-origin.bottom)*progress)
            rect(canvas,r,if(style.light)Color.WHITE else 0xFF26384B.toInt(),3f)
            val barHeight=if(scene.screens==1)d(20f) else d(11f)
            rect(canvas,RectF(r.left,r.top,r.right,r.top+barHeight),if(scene.active)style.accent else style.surfaceRaised,3f)
            if(scene.screens==1) label(canvas,title,r.left+d(6f),r.top+d(14f),10f,if(scene.active)style.onAccent else style.text,r.width()-d(12f))
            paint.color=style.alpha(style.secondary,25);paint.strokeWidth=d(.6f)
            val top=r.top+barHeight+d(3f);val bottom=r.bottom-d(4f)
            if(bottom>top) {
                for(i in 1..4){val y=top+(bottom-top)*i/5f;canvas.drawLine(r.left+d(4f),y,r.right-d(4f),y,paint)}
                for(i in 1..3){val x=r.left+r.width()*i/4f;canvas.drawLine(x,top,x,bottom,paint)}
            }
        } else if(scene.minimized && !scene.closed) {
            val m=monitors[scene.index]
            rect(canvas,RectF(m.centerX()-d(5f),m.bottom-d(7f),m.centerX()+d(5f),m.bottom-d(4f)),style.accent,1f)
        }
    }
}
