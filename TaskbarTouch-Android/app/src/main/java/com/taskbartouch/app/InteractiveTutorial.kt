package com.taskbartouch.app

import android.app.Activity
import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.*

/** Real kiosk row, real gesture recognizer; every callback targets ONLY TutorialModel. */
internal class InteractiveTutorial(private val host:Activity,private val style:UiStyle,private var mono:Boolean=false,private val done:()->Unit) {
    private var model=TutorialModel()
    private lateinit var outer:LinearLayout
    private lateinit var header:LinearLayout
    private lateinit var state:TextView
    private lateinit var next:TextView
    private lateinit var rowHost:FrameLayout
    private lateinit var preview:TutorialDesktopView
    private lateinit var adapter:TaskbarAdapter
    private var demoRow:View?=null
    private var demoPinned=false
    private fun s(id:Int)=UiText.get(host,id)
    private fun d(n:Float)=style.dp(n)
    private fun displays()=(1..if(mono)1 else 3).map {TaskDisplay("demo-$it","$it",it==1,(it-1)*1920,0,1920,1080)}
    fun show(container:LinearLayout){outer=container;render()}
    private fun event(action:String,screen:String?=null) {
        model.perform(action,screen)
        refresh(action)
    }
    private fun updateHeader() {
        KioskHeaderView(host,style).render(header,displays(),model.favorite,0xFF35BC91.toInt(),
            onFavorite={event("favorite",it)},
            onLayout={AlertDialog.Builder(host).setMessage(s(R.string.r10_simulation)).setPositiveButton("OK",null).show()},
            onStatus={Toast.makeText(host,s(R.string.r10_simulation),Toast.LENGTH_SHORT).show()},
            onSettings={AlertDialog.Builder(host).setTitle(s(R.string.r10_settings)).setMessage(s(R.string.r102_demo_settings)).setPositiveButton("OK",null).show()})
    }
    private fun updateRow() {
        val item=TaskWindow("demo-budget",s(R.string.r102_demo_budget),"Excel",model.screen,
            minimized=model.minimized,foreground=model.active)
        adapter.entries=listOf(TaskRow(item=item,favorite=demoPinned))
        adapter.monitors=displays();adapter.rowHeightDp=if(mono)88 else 112
        val view=adapter.getView(0,demoRow,rowHost)
        if(view!==demoRow){rowHost.removeAllViews();rowHost.addView(view,FrameLayout.LayoutParams(-1,d(adapter.rowHeightDp.toFloat())))}
        view.layoutParams=FrameLayout.LayoutParams(-1,d(adapter.rowHeightDp.toFloat()))
        demoRow=view;view.visibility=if(model.closed)View.INVISIBLE else View.VISIBLE
    }
    private fun refresh(action:String) {
        updateHeader();updateRow();preview.update(model,mono)
        state.text=when {
            model.closed->s(R.string.r10_lesson_closed)
            model.minimized->s(R.string.r102_lesson_minimized)
            action=="favorite" && model.favorite==null->s(R.string.r10_favorite_off)
            model.maximized->s(R.string.r10_lesson_max)
            action=="long"->s(R.string.r10_lesson_good)
            else->s(R.string.r10_lesson_screen)+" "+model.screen.substringAfterLast('-')
        }
        next.isEnabled=model.complete;next.alpha=if(model.complete)1f else .45f
    }
    private fun showMenu() {
        event("long")
        val options=arrayOf(s(R.string.r102_swipe_minimize),s(R.string.r10_maximize),s(R.string.r102_swipe_close),s(if(demoPinned)R.string.r102_demo_unpin else R.string.r102_demo_pin))
        AlertDialog.Builder(host).setTitle(s(R.string.r102_demo_budget)).setItems(options){_,i->
            when(i){0->event("minimize");1->event("double");2->event("swipe");else->{demoPinned=!demoPinned;updateRow();state.text=s(R.string.r10_lesson_good)}}
        }.setNegativeButton(s(R.string.r10_cancel),null).show()
    }
    private fun render() {
        KioskTouchGestures.cancelPending();outer.removeAllViews();demoRow=null
        val viewport=ScrollView(host).apply{isFillViewport=true}
        outer.addView(viewport,LinearLayout.LayoutParams(-1,-1))
        val root=LinearLayout(host).apply{orientation=LinearLayout.VERTICAL;setPadding(d(16f),d(20f),d(16f),d(20f))}
        viewport.addView(root)
        val branding=LinearLayout(host).apply{gravity=Gravity.CENTER_VERTICAL}
        branding.addView(ImageView(host).apply{setImageResource(R.drawable.taskbar_touch_icon)},LinearLayout.LayoutParams(d(34f),d(34f)))
        branding.addView(style.label("Taskbar Touch",21f,true),LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=d(10f)})
        branding.addView(style.label("${model.step+1}/${model.lessonCount}",13f,true,style.secondary))
        root.addView(branding)
        root.addView(style.label(s(R.string.r10_simulation),11f,true,style.accentText).apply{setPadding(0,d(8f),0,d(12f))})
        val progress=LinearLayout(host)
        repeat(model.lessonCount){i->progress.addView(View(host).apply{background=style.round(if(i<=model.step)style.accent else style.rowStroke,3f)},
            LinearLayout.LayoutParams(0,d(4f),1f).apply{rightMargin=if(i<model.lessonCount-1)d(4f) else 0})}
        root.addView(progress)
        val headings=intArrayOf(R.string.r102_step_1,R.string.r102_step_2,R.string.r102_step_3,R.string.r102_step_4,R.string.r102_step_5,R.string.r102_step_6,R.string.r102_step_7)
        val instructions=intArrayOf(R.string.r10_lesson_1,R.string.r10_lesson_2,R.string.r10_lesson_3,R.string.r10_lesson_4,R.string.r102_lesson_half,R.string.r102_lesson_full,R.string.r102_lesson_menu)
        root.addView(style.label(s(headings[model.step]),23f,true).apply{setPadding(0,d(18f),0,d(8f))})
        root.addView(style.label(s(instructions[model.step]),14f,color=style.secondary))
        val desktopCard=LinearLayout(host).apply{orientation=LinearLayout.VERTICAL;setPadding(d(10f),d(10f),d(10f),d(8f));background=style.panel(style.rowSurface,18f,style.rowStroke)}
        val desktopTop=LinearLayout(host).apply{gravity=Gravity.CENTER_VERTICAL}
        desktopTop.addView(style.label(s(R.string.r102_demo_desktop),12f,true,style.secondary),LinearLayout.LayoutParams(0,-2,1f))
        desktopTop.addView(style.button(if(mono)"1 ▣" else "3 ▣"){mono=!mono;model=TutorialModel();render()}.apply{contentDescription=s(R.string.r102_demo_switch)},LinearLayout.LayoutParams(d(56f),d(44f)))
        desktopCard.addView(desktopTop)
        preview=TutorialDesktopView(host,style).apply{contentDescription=s(R.string.r102_demo_desktop)}
        desktopCard.addView(preview,LinearLayout.LayoutParams(-1,d(if(mono)156f else 110f)))
        root.addView(desktopCard,LinearLayout.LayoutParams(-1,-2).apply{topMargin=d(14f);bottomMargin=d(10f)})
        root.addView(style.label(s(R.string.r102_demo_touch),12f,true,style.accentText).apply{setPadding(0,d(4f),0,d(6f))})
        header=LinearLayout(host).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        root.addView(header,LinearLayout.LayoutParams(-1,d(58f)))
        rowHost=FrameLayout(host)
        root.addView(rowHost,LinearLayout.LayoutParams(-1,d(if(mono)92f else 116f)))
        adapter=TaskbarAdapter(host,style,object:TaskbarAdapter.Callback {
            override fun action(window:TaskWindow,monitorId:String?,maximize:Boolean){
                if(monitorId!=null){event("screen",monitorId);if(maximize){model.arrange("maximize",monitorId);refresh("screen")}}
                else event(if(maximize)"double" else "tap")
            }
            override fun minimize(window:TaskWindow){event("minimize")}
            override fun close(window:TaskWindow){event("swipe")}
            override fun layout(window:TaskWindow,layout:String){model.arrange(layout,"demo-1");refresh("screen")}
            override fun context(window:TaskWindow,anchor:View){showMenu()}
            override fun toggleGroup(key:String){}
            override fun closeGroup(key:String){}
            override fun contextGroup(key:String,displayName:String,anchor:View){}
        })
        state=style.label(s(R.string.r102_demo_wait),13f,true,style.secondary).apply{gravity=Gravity.CENTER;setPadding(d(8f),d(12f),d(8f),d(12f))}
        root.addView(state)
        root.addView(style.button(s(R.string.r102_demo_retry)) {model.retry();refresh("retry")},
            LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=d(8f)})
        next=style.glassButton(s(if(model.step==model.lessonCount-1)R.string.r10_lesson_done else R.string.r10_lesson_next)){
            KioskTouchGestures.cancelPending();if(model.next())done() else render()
        }.apply{isEnabled=model.complete;alpha=if(model.complete)1f else .45f}
        root.addView(next,LinearLayout.LayoutParams(-1,-2).apply{topMargin=d(8f)})
        root.addView(style.button(s(R.string.r10_lesson_skip)){KioskTouchGestures.cancelPending();done()},LinearLayout.LayoutParams(-1,-2).apply{topMargin=d(8f)})
        updateHeader();updateRow();preview.update(model,mono)
    }
}
