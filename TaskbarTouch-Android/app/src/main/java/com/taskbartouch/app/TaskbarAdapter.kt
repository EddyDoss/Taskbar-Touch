package com.taskbartouch.app

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Native recycled row holders. Layout never follows foreground order and never waits for an animation. */
class TaskbarAdapter(private val c: Context, var style: UiStyle, private val callback: Callback): BaseAdapter() {
    interface Callback {
        fun action(window: TaskWindow, monitorId: String?, maximize: Boolean)
        fun context(window: TaskWindow, anchor: View)
        fun layout(window: TaskWindow, layout: String) {}
        fun minimize(window: TaskWindow) {}
        fun close(window: TaskWindow)
        fun toggleGroup(key: String)
        fun closeGroup(key: String)
        fun contextGroup(key: String, displayName: String, anchor: View)
    }
    var entries=listOf<TaskRow>()
    var monitors=listOf<TaskDisplay>()
    var rowHeightDp=76
    var accent: Int=style.accent
    var favMonitor: String?=null
    var spatialTargets=true
    var comfortableTargets=false
    private val icons=TaskbarIcons(c)
    private var previousKeys=emptySet<String>()
    private val revealKeys=mutableSetOf<String>()
    private val ids=mutableMapOf<String,Long>()
    private var nextId=1L
    private fun key(row: TaskRow)=if(row.isGroup)"group:${row.groupKey}" else "item:${row.item?.id}"
    override fun getCount()=entries.size
    override fun getItem(position: Int): Any=entries[position]
    override fun getItemId(position: Int): Long=ids.getOrPut(key(entries[position])){nextId++}
    override fun hasStableIds()=true
    private fun dp(n: Float)=style.dp(n)

    /** Only newly revealed content receives a transition, never a periodically refreshed list. */
    fun prepareReveal(rows: List<TaskRow>, focusGroup: String?) {
        val keys=rows.map(::key).toSet()
        revealKeys.clear()
        if(focusGroup!=null && UiMotion.enabled(c)) revealKeys.addAll(keys-previousKeys)
        previousKeys=keys
        if(ids.size>4096) ids.keys.retainAll(keys)
    }
    fun settleReveals(list: AbsListView) {
        revealKeys.clear()
        repeat(list.childCount) {
            (list.getChildAt(it).tag as? Holder)?.let { h ->
                if(h.revealing) { UiMotion.settle(h.card);h.revealing=false }
            }
        }
    }
    private data class Binding(val row: TaskRow,val screens: List<TaskDisplay>,val height: Int,
        val width: Int,val spatial: Boolean,val cell: Int,val style: UiStyle)
    private inner class Holder {
        val shell=FrameLayout(c)
        val backdrop=LinearLayout(c).apply {gravity=Gravity.CENTER_VERTICAL;visibility=View.INVISIBLE}
        val closeLeft=style.label("×",28f,true).apply {gravity=Gravity.CENTER}
        val closeRight=style.label("×",28f,true).apply {gravity=Gravity.CENTER}
        val card=LinearLayout(c).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val image=FrameLayout(c)
        val words=LinearLayout(c).apply {orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL}
        val name=style.label("",15f,true).apply {maxLines=1;ellipsize=TextUtils.TruncateAt.END}
        val subtitle=style.label("",11.5f,color=style.secondary).apply {maxLines=1;ellipsize=TextUtils.TruncateAt.END}
        val controls=FrameLayout(c)
        val stripe=View(c)
        val sectionLine=View(c).apply { importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        var binding: Binding?=null
        var iconKey=""
        var targetKey=""
        var revealing=false
        init {
            shell.tag=this
            shell.clipChildren=false;shell.clipToPadding=false
            backdrop.addView(closeLeft,LinearLayout.LayoutParams(dp(64f),-1))
            backdrop.addView(View(c),LinearLayout.LayoutParams(0,1,1f))
            backdrop.addView(closeRight,LinearLayout.LayoutParams(dp(64f),-1))
            shell.addView(backdrop,FrameLayout.LayoutParams(-1,-1))
            shell.addView(card,FrameLayout.LayoutParams(-1,-1))
            shell.addView(stripe,FrameLayout.LayoutParams(dp(3f),-1).apply {leftMargin=dp(1f);topMargin=dp(16f);bottomMargin=dp(16f)})
            shell.addView(sectionLine,FrameLayout.LayoutParams(-1,dp(1f),Gravity.BOTTOM).apply {leftMargin=dp(14f);rightMargin=dp(14f)})
            card.addView(image)
            words.addView(name);words.addView(subtitle,LinearLayout.LayoutParams(-1,-2).apply {topMargin=dp(3f)})
            card.addView(words,LinearLayout.LayoutParams(0,-1,1f))
            card.addView(controls)
        }
    }
    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val row=entries[position]
        val item=row.item ?: row.groupRepresentative ?: return View(c)
        val h=(convertView?.tag as? Holder) ?: Holder()
        val cell=if(comfortableTargets)ScreenTargetLayout.COMFORT_CELL_DP else ScreenTargetLayout.ERGONOMIC_CELL_DP
        val widthPx=(parent?.width ?: 0).takeIf {it>0} ?: c.resources.displayMetrics.widthPixels
        val widthDp=(widthPx/c.resources.displayMetrics.density).toInt()
        val binding=Binding(row,monitors,rowHeightDp,widthDp,spatialTargets,cell,style)
        if(h.binding==binding) return h.shell
        h.binding=binding
        h.revealing=false
        UiMotion.settle(h.card)
        h.backdrop.visibility=View.INVISIBLE
        h.sectionLine.visibility=if(row.sectionEnds>0)View.VISIBLE else View.GONE
        h.sectionLine.background=android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.TRANSPARENT,style.alpha(style.secondary,if(row.sectionEnds>1)48 else 32),Color.TRANSPARENT))
        h.shell.layoutParams=AbsListView.LayoutParams(-1,dp(rowHeightDp.toFloat()))
        h.shell.setPadding(dp(5f),dp(3f),dp(5f),dp(3f))
        h.card.setPadding(dp(if(row.child)16f else 10f),dp(4f),dp(8f),dp(4f))
        val emphasized=row.favorite || (row.isGroup && row.expanded)
        h.card.background=style.interactive(if(emphasized)style.rowSurfaceSelected else style.rowSurface,DesignTokens.RADIUS_DP,style.rowStroke)
        // Avoid per-row blur/layers/elevation on the dense kiosk. Real text remains opaque.
        h.stripe.background=style.round(if(emphasized)accent else Color.TRANSPARENT,2f)
        val danger=if(style.light)0xFFFFE2E6.toInt() else 0xFF49202E.toInt()
        h.backdrop.background=style.round(danger,DesignTokens.RADIUS_DP)
        h.closeLeft.setTextColor(if(style.light)0xFFA21C3A.toInt() else 0xFFFFA3B4.toInt())
        h.closeRight.setTextColor(h.closeLeft.currentTextColor)
        h.closeLeft.text="×";h.closeRight.text="×"
        h.closeLeft.textSize=28f;h.closeRight.textSize=28f
        h.backdrop.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val iconSize=when {rowHeightDp>=119->50;rowHeightDp>=100->46;rowHeightDp>=82->43;else->38}
        h.image.layoutParams=LinearLayout.LayoutParams(dp(iconSize.toFloat()),dp(iconSize.toFloat()))
        val ik="${key(row)}|${item.iconPngBase64?.hashCode()}|${item.application}|${row.groupKey}|$iconSize|${style.light}"
        if(h.iconKey!=ik) {
            h.image.removeAllViews();h.image.addView(icons.create(row,iconSize,style));h.iconKey=ik
        }
        h.words.setPadding(dp(10f),0,dp(5f),0)
        h.name.text=if(row.isGroup)"${row.groupName} (${row.count})" else item.title
        h.name.textSize=if(rowHeightDp>=100)16f else 14.8f
        h.name.setTextColor(style.text);h.subtitle.setTextColor(style.secondary)
        val index=monitors.indexOfFirst {it.id==item.monitorId}
        val current=UiText.legacy(if(index>=0)"Écran ${index+1}" else "Écran ?")
        val subtitle=when {
            item.kind=="launcher" -> UiText.get(c,if(row.isGroup)R.string.r10_closed_pins_hint else R.string.r10_tap_launch)
            row.isGroup && R10Policy.parent(row.groupKey.orEmpty())!=null ->
                "${UiText.get(c,R.string.r10_browser_window)} · $current · ${row.count} ${UiText.get(c,R.string.r10_tabs)}"
            row.isGroup -> "${row.count} éléments · ${if(row.expanded)"Déplié" else "Ouvrir"}"
            else -> "${item.subtitleName} · $current"
        }
        h.subtitle.text=UiText.legacy(if(row.favorite)"★ Favori · ${UiText.legacy(subtitle)}" else subtitle)
        val plan=ScreenTargetLayout.plan(monitors,ScreenTargetLayout.widthBudgetDp(widthDp),spatialTargets,cell)
        val tk="${key(row)}|${item.windowId}|${item.kind}|${item.title}|${item.monitorId}|${monitors}|${row.expanded}|$cell|${spatialTargets}|$widthDp|${style.light}|${style.accent}|${style.solid}"
        if(h.targetKey!=tk) {
            h.controls.removeAllViews();h.targetKey=tk
            val view: View
            val w: Int
            val height: Int
            when {
                row.isGroup -> {view=style.label(if(row.expanded)"⌃" else "⌄",23f,color=style.secondary).apply {gravity=Gravity.CENTER};w=30;height=cell}
                item.kind=="launcher" -> {view=style.label("↗",23f,color=style.secondary).apply {gravity=Gravity.CENTER};w=44;height=cell}
                monitors.size==1 -> {view=LayoutButtonsView(c,style,cell){callback.layout(item,it)};w=cell*3;height=cell}
                monitors.isNotEmpty() -> {view=ScreenTargetsView(c,style,monitors,item,accent,spatialTargets,cell){m,max->callback.action(item,m.id,max)};w=plan.widthDp;height=plan.heightDp}
                else -> {view=View(c);w=0;height=0}
            }
            h.controls.layoutParams=LinearLayout.LayoutParams(dp(w.toFloat()),dp(height.toFloat()))
            h.controls.addView(view,FrameLayout.LayoutParams(-1,-1))
        }
        val gestureId=if(row.isGroup)"group:${row.groupKey}" else "window:${item.id}"
        val single={if(row.isGroup)callback.toggleGroup(row.groupKey!!) else callback.action(item,null,false)}
        val double={if(!row.isGroup)callback.action(item,null,item.kind!="launcher")}
        val longAction: () -> Unit={if(row.isGroup)callback.contextGroup(row.groupKey!!,row.groupName,h.card) else callback.context(item,h.card)}
        val onSwipe: (() -> Unit)?=if(item.kind=="launcher")null else if(row.isGroup)({callback.closeGroup(row.groupKey!!)}) else ({callback.close(item)})
        val onMinimize: (() -> Unit)?=if(row.isGroup || item.kind=="launcher")null else ({callback.minimize(item)})
        val feedback: (RowSwipePolicy.Action) -> Unit = { stage ->
            val closing=stage==RowSwipePolicy.Action.CLOSE || (row.isGroup && stage==RowSwipePolicy.Action.NONE)
            val label=when(stage) {
                RowSwipePolicy.Action.CLOSE -> "×\n"+UiText.get(c,R.string.r102_swipe_close)
                RowSwipePolicy.Action.MINIMIZE -> "−\n"+UiText.get(c,R.string.r102_swipe_minimize)
                else -> "↔"
            }
            h.closeLeft.text=label;h.closeRight.text=label
            h.closeLeft.textSize=12f;h.closeRight.textSize=12f
            val color=if(closing) {if(style.light)0xFFA21C3A.toInt() else 0xFFFFA3B4.toInt()} else style.text
            h.closeLeft.setTextColor(color);h.closeRight.setTextColor(color)
            h.backdrop.background=style.round(if(closing)danger else style.rowSurfaceSelected,DesignTokens.RADIUS_DP,style.rowStroke)
        }
        KioskTouchGestures.install(h.card,gestureId,single,double,longAction,onSwipe,h.card,immediateSingle = row.isGroup,
            swipeBackdrop = h.backdrop,swipeMinimize=onMinimize,swipeStage=feedback)
        KioskTouchGestures.install(h.shell,gestureId,single,double,longAction,onSwipe,h.card,immediateSingle = row.isGroup,
            swipeBackdrop = h.backdrop,swipeMinimize=onMinimize,swipeStage=feedback)
        h.card.contentDescription=if(row.isGroup)"${row.groupName}, ${UiText.legacy(if(row.expanded)"Déplié" else "Ouvrir")}" else
            "${item.title}, ${UiText.legacy(subtitle)}"
        if(revealKeys.remove(key(row))) {
            h.revealing=true
            h.card.post { if(h.binding==binding && h.revealing) UiMotion.reveal(h.card) }
        }
        return h.shell
    }
}
