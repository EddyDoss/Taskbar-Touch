package com.taskbartouch.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Taskbar Touch : kiosque Android 9+, sans SDK ou bibliothèque UI supplémentaire. */
class MainActivity : Activity(), TaskbarAdapter.Callback {
    private val thread = Executors.newSingleThreadExecutor() // sondes et rafraîchissements
    private val actionThread = Executors.newSingleThreadExecutor() // FIFO dédié aux gestes, indépendant des rafraîchissements
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var store: SecureStore
    private lateinit var root: LinearLayout
    private lateinit var adapter: TaskbarAdapter
    private var listView: ListView? = null
    private var header: LinearLayout? = null
    private var statusDot: View? = null
    private var discovery: Discovery? = null
    private val candidates = linkedMapOf<String, FoundPc>()
    private var paired: Pairing? = null
    private var screens = listOf<TaskDisplay>()
    private var items = listOf<TaskWindow>()
    // Ordre d'apparition stable même quand Windows modifie le z-order/focus.
    // Seul l'ouverture d'un groupe et l'épinglage modifient cet ordre à l'écran.
    private val stableItemOrder = linkedMapOf<String, Long>()
    private var nextStableOrder = 0L
    private val sessionPresence = SessionPresence()
    private var retainedSessionIds = emptySet<String>()
    private val pinned = linkedSetOf<String>()
    private val pinnedGroups = linkedSetOf<String>() // Android session only, never Windows taskbar pins.
    private val groupPresence = SessionPresence()
    // Session : l'utilisateur masque une fenêtre, sans la fermer sous Windows.
    private val hiddenSession = linkedSetOf<String>()
    // Applications masquées durablement jusqu'à réaffichage explicite dans Paramètres.
    private val hiddenApps by lazy { prefs.getStringSet("hidden_apps", emptySet())!!.toMutableSet() }
    private val expanded = mutableListOf<String>()
    private var connected = false
    private var stage = 0
    private var mode = "wizard"
    private var fetchBusy = false
    private var layoutSignature = ""
    private lateinit var theme: UiStyle
    private val prefs by lazy { getSharedPreferences("taskbar_touch_settings_v1", Context.MODE_PRIVATE) }
    private var wizard: FirstRunFlow? = null
    private var emptyStatus: TextView? = null
    private var favoriteScreenId: String? = null
    private val pcPreferences by lazy { PcPreferences(prefs) }
    private val catalogThread = Executors.newSingleThreadExecutor()
    private var catalogBusy = false
    private var catalogAt = 0L
    private var launcherItems = emptyList<TaskWindow>()
    private val hiddenLaunchers = linkedSetOf<String>()
    private var pinNotice = ""
    private var selectedWindow: TaskWindow? = null
    private var secondaryPanel: InactivityDialog? = null
    private var r10Ready = false
    private var r10ProbeBusy = false
    private var syncedPreferences = ""
    private var preferencesAt = 0L
    private var tutorial: InteractiveTutorial? = null

    private var pointerDown = false
    private var scrollInProgress = false
    private var redrawPending = false
    private var touchQuietUntil = 0L

    // R8 : replier les groupes après 10 secondes sans interaction tactile.
    // Un timer commun suffit, même si plusieurs groupes sont dépliés.
    private val groupAutoCollapseMs: Long get() = prefs.getInt("idle_seconds",10).coerceIn(5,60)*1000L
    private val groupAutoCollapse = object : Runnable {
        override fun run() {
            if (mode != "kiosk" || expanded.isEmpty()) return
            if (pointerDown || scrollInProgress) {
                // Ne jamais faire disparaître une ligne sous le doigt ou pendant
                // un défilement. Réessayer seulement après la fin du geste.
                ui.postDelayed(this, 500L)
                return
            }
            expanded.clear()
            requestRedraw()
        }
    }

    private fun restartGroupAutoCollapse() {
        ui.removeCallbacks(groupAutoCollapse)
        if (mode == "kiosk" && expanded.isNotEmpty())
            ui.postDelayed(groupAutoCollapse, groupAutoCollapseMs)
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (mode == "kiosk") {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    pointerDown = true
                    if (::adapter.isInitialized) listView?.let { adapter.settleReveals(it) }
                    restartGroupAutoCollapse()
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    pointerDown = false
                    touchQuietUntil = android.os.SystemClock.uptimeMillis() +
                        android.view.ViewConfiguration.getDoubleTapTimeout().toLong() + 55L
                    restartGroupAutoCollapse()
                    ui.postDelayed({ flushDeferredRedraw() }, 100L)
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun flushDeferredRedraw() {
        if (mode != "kiosk" || !redrawPending || pointerDown || scrollInProgress) return
        val delay = touchQuietUntil - android.os.SystemClock.uptimeMillis()
        if (delay > 0) {
            ui.postDelayed({ flushDeferredRedraw() }, delay)
            return
        }
        redrawPending = false
        redrawList()
    }

    private fun requestRedraw() {
        if (pointerDown || scrollInProgress ||
            android.os.SystemClock.uptimeMillis() < touchQuietUntil) {
            redrawPending = true
            flushDeferredRedraw()
        } else redrawList()
    }

    private val ticker: Runnable = object : Runnable {
        override fun run() {
            if (mode == "kiosk" && paired != null) refreshFromPc()
            if (mode == "kiosk") ui.postDelayed(this, 2800L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SecureStore(this)
        paired = store.load()
        UiText.init(this,prefs.getString("language","system"))
        favoriteScreenId = pcPreferences.favorite(paired)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setContentView(root)
        refreshStyle()
        discovery = Discovery(this,
            { found -> runOnUiThread { onFoundPc(found) } },
            { msg -> runOnUiThread { if (mode == "wizard" && stage == 2) wizard?.showDiscoveryMessage(msg) } })
        if (!prefs.getBoolean("r10_tutorial_seen",false)) showTutorial()
        else if (paired != null) enterKiosk() else showWizard(0)
    }

    override fun onResume() {
        super.onResume()
        discovery?.start()
        if (mode == "kiosk") { ui.removeCallbacks(ticker); ui.post(ticker) }
        restartGroupAutoCollapse()
    }

    override fun onPause() {
        KioskTouchGestures.cancelPending()
        secondaryPanel?.dismissImmediately()
        ui.removeCallbacks(ticker)
        ui.removeCallbacks(groupAutoCollapse)
        discovery?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        discovery?.stop()
        ui.removeCallbacksAndMessages(null)
        thread.shutdownNow()
        actionThread.shutdownNow()
        catalogThread.shutdownNow()
        secondaryPanel?.dismissImmediately()
        super.onDestroy()
    }

    @Deprecated("Using Activity fallback for Android 9 compatibility")
    override fun onBackPressed() {
        when (mode) {
            "tutorial" -> finishTutorial()
            "settings" -> enterKiosk()
            "wizard" -> if (paired != null) enterKiosk() else showWizard((stage - 1).coerceAtLeast(0))
            // En mode kiosque, les paramètres sont ouverts UNIQUEMENT avec la roue dentée.
            // Un geste Retour accidentel ne doit pas quitter la barre des tâches tactile.
            else -> Unit
        }
    }

    private fun refreshStyle() {
        val probe = UiStyle(this, Color.rgb(44,145,255), prefs.getBoolean("light", false))
        theme = UiStyle(this, probe.parseAccent(prefs.getString("accent", "Bleu") ?: "Bleu"),
            prefs.getBoolean("light", false))
        root.background = theme.backdrop()
        if (::adapter.isInitialized) { adapter.style = theme; adapter.accent = theme.accent }
    }
    private fun dp(v: Float) = theme.dp(v)
    private fun text(s: String, size: Float = 14f, bold: Boolean = false, color: Int = theme.text) = theme.label(s,size,bold,color)
    private fun space(v: Int = 10) = theme.gap(0,v)
    private fun row(vararg elements: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        elements.forEach { addView(it) }
    }
    private fun resetUi(target: String) {
        secondaryPanel?.dismissImmediately(); secondaryPanel=null
        root.setOnApplyWindowInsetsListener(null)
        root.setPadding(0,0,0,0)
        KioskTouchGestures.cancelPending()
        ui.removeCallbacks(groupAutoCollapse)
        mode = target
        ui.removeCallbacks(ticker)
        root.removeAllViews()
        root.background = theme.backdrop()
        header = null
        statusDot = null
        listView = null
        pointerDown = false
        scrollInProgress = false
        redrawPending = false
        wizard = null
        emptyStatus = null
    }
    private fun applyImmersive() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        if (prefs.getBoolean("keep_awake", true))
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    private fun normalBars() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = 0
        window.statusBarColor = theme.bg
        window.navigationBarColor = theme.bg
    }

    private fun enterKiosk() {
        refreshStyle()
        resetUi("kiosk")
        applyImmersive()
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7f), dp(7f), dp(7f), dp(5f))
        }
        header = bar
        root.addView(bar, LinearLayout.LayoutParams(-1, dp(63f)).apply {
            leftMargin = dp(6f); rightMargin = dp(6f); topMargin = dp(6f)
        })
        adapter = TaskbarAdapter(this, theme, this)
        listView = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = null
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(3f), dp(2f), dp(3f), dp(6f))
            setOnItemClickListener { _, _, _, _ -> /* touches gérés par les gestes des lignes */ }
        }
        listView?.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, scrollState: Int) {
                scrollInProgress = scrollState != android.widget.AbsListView.OnScrollListener.SCROLL_STATE_IDLE
                if (!scrollInProgress) {
                    flushDeferredRedraw()
                    restartGroupAutoCollapse()
                }
            }
            override fun onScroll(view: android.widget.AbsListView?, firstVisibleItem: Int,
                                  visibleItemCount: Int, totalItemCount: Int) = Unit
        })
        val content = android.widget.FrameLayout(this).apply {
            setPadding(dp(4f), dp(6f), dp(4f), dp(0f))
        }
        root.addView(content, LinearLayout.LayoutParams(-1,0,1f))
        content.addView(requireNotNull(listView), android.widget.FrameLayout.LayoutParams(-1,-1))
        emptyStatus = text(UiText.legacy("Recherche de votre PC…"), 15f, false, theme.secondary).apply {
            gravity = Gravity.CENTER
            setPadding(dp(22f),dp(22f),dp(22f),dp(22f))
            background = theme.panel(theme.surfaceRaised, 18f, theme.outlineSoft)
            setOnClickListener { showSettings() }
        }
        content.addView(emptyStatus, android.widget.FrameLayout.LayoutParams(-1,-1))
        listView?.setEmptyView(emptyStatus)
        val bottom=KioskBottomBar(this,theme,{remoteCommand("start")},{showRemote()})
        root.addView(bottom,LinearLayout.LayoutParams(-1,dp(48f)).apply {bottomMargin=dp(8f)})
        // Reserve the real navigation-bar inset when Android reports it, plus a minimum safe gutter.
        root.setOnApplyWindowInsetsListener { view,insets ->
            view.setPadding(0,0,0,insets.systemWindowInsetBottom.coerceAtLeast(dp(6f)))
            insets
        }
        root.requestApplyInsets()
        drawHeader()
        redrawList(true)
        ui.post(ticker)
        restartGroupAutoCollapse()
    }

    private fun drawHeader() {
        val bar = header ?: return
        val selected = R10Policy.destination(null,favoriteScreenId,screens).takeIf {it.isNotBlank()}
        statusDot = KioskHeaderView(this, theme).render(
            bar, screens, selected, statusColorValue(),
            onFavorite = { id ->
                val active=R10Policy.destination(null,favoriteScreenId,screens).takeIf {it.isNotBlank()}
                favoriteScreenId=R10Policy.select(active,id)
                pcPreferences.favorite(paired,favoriteScreenId)
                drawHeader()
                if(favoriteScreenId==null) Toast.makeText(this,UiText.get(this,R.string.r10_favorite_off),Toast.LENGTH_SHORT).show()
            },
            onLayout = { showScreenMap() },
            onStatus = {
                Toast.makeText(this,
                    if (connected) UiText.legacy("PC connecté") else UiText.legacy("Reconnexion automatique…"),
                    Toast.LENGTH_SHORT).show()
            },
            onSettings = { showSettings() }
        )
    }

    private fun statusColorValue(): Int = when {
        connected -> 0xFF34D18C.toInt()
        paired != null -> 0xFFF0AF48.toInt()
        else -> 0xFFE45E63.toInt()
    }

    private fun setStatusColor() {
        statusDot?.background = theme.round(statusColorValue(), 12f)
        emptyStatus?.text = if (connected) UiText.legacy("Aucune fenêtre ouverte sur le PC") else UiText.legacy("Recherche du PC associé…\nTouchez pour vérifier la connexion")
    }

    private fun redrawList(jumpTop: Boolean = false, focusGroup: String? = null) {
        if (!::adapter.isInitialized || mode != "kiosk") return
        val l = listView ?: return
        val first = l.firstVisiblePosition
        val previousAnchor = adapter.entries.getOrNull(first)?.let { row ->
            if (row.isGroup) "group:${row.groupKey}" else "item:${row.item?.id}"
        }
        val offset = l.getChildAt(0)?.top ?: 0
        pinned.retainAll(retainedSessionIds)
        hiddenSession.retainAll(retainedSessionIds)
        val visibleItems = TaskbarLogic.visible(items,hiddenSession,hiddenApps)
        val validGroups=visibleItems.map {it.groupKey}.toSet()+visibleItems.mapNotNull {it.windowId?.let(R10Policy::windowGroup)}+R10Policy.PIN_GROUP
        expanded.retainAll(validGroups)
        val rows = BrowserGrouping.rows(visibleItems, pinned, expanded, pinnedGroups).toMutableList()
        if(prefs.getBoolean("show_windows_pins",false)) {
            val closed=launcherItems.filterNot {it.id in hiddenLaunchers}
            val representative=closed.firstOrNull() ?: TaskWindow("pins-placeholder",UiText.get(this,R.string.r10_closed_pins),"Windows","",kind="launcher")
            rows.add(TaskRow(groupKey=R10Policy.PIN_GROUP,groupName=UiText.get(this,R.string.r10_closed_pins),count=closed.size,
                expanded=R10Policy.PIN_GROUP in expanded,groupRepresentative=representative))
            if(R10Policy.PIN_GROUP in expanded) closed.forEach {rows.add(TaskRow(item=it,child=true,parentKey=R10Policy.PIN_GROUP))}
        }
        val sizeDp = if (l.height > 0) l.height / resources.displayMetrics.density
                     else resources.displayMetrics.heightPixels / resources.displayMetrics.density - 65f
        val decoratedRows = GroupBoundaries.decorate(rows)
        adapter.entries = decoratedRows
        adapter.monitors = screens
        adapter.favMonitor = R10Policy.destination(null,favoriteScreenId,screens).takeIf {it.isNotBlank()}
        adapter.spatialTargets = prefs.getBoolean("spatial_targets", true)
        val densityChoice = prefs.getString("density", "auto") ?: "auto"
        adapter.comfortableTargets = densityChoice == "confort"
        val cellDp = if (adapter.comfortableTargets) ScreenTargetLayout.COMFORT_CELL_DP
            else ScreenTargetLayout.ERGONOMIC_CELL_DP
        val rowWidthPx = l.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val rowWidthDp = (rowWidthPx / resources.displayMetrics.density).toInt()
        val planRows = ScreenTargetLayout.lanes(screens, adapter.spatialTargets,
            ScreenTargetLayout.widthBudgetDp(rowWidthDp), cellDp)
        adapter.rowHeightDp = TaskbarLogic.rowHeightForRowsDp(sizeDp.toInt(), rows,
            densityChoice, screens.size, planRows, cellDp)
        adapter.prepareReveal(decoratedRows, focusGroup)
        adapter.notifyDataSetChanged()
        val groupIndex = if (focusGroup == null) -1 else rows.indexOfFirst { it.groupKey == focusGroup && it.isGroup }
        if (groupIndex >= 0) l.post { l.setSelectionFromTop(groupIndex, 0) }
        else if (jumpTop) l.post { l.setSelection(0) }
        else if (rows.isNotEmpty()) {
            val anchorIndex = rows.indexOfFirst { row ->
                if (row.isGroup) "group:${row.groupKey}" == previousAnchor
                else "item:${row.item?.id}" == previousAnchor
            }
            val targetIndex = if (anchorIndex >= 0) anchorIndex else first.coerceAtMost(rows.lastIndex)
            l.post { l.setSelectionFromTop(targetIndex, offset) }
        }
    }

    private var lastGroupTapTime = 0L
    private var lastGroupTapKey: String? = null
    override fun toggleGroup(key: String) {
        // Empêche qu'un double appui ouvre puis referme le même groupe par accident.
        val now = android.os.SystemClock.elapsedRealtime()
        if (key == lastGroupTapKey && now - lastGroupTapTime < 280L) return
        lastGroupTapKey = key
        lastGroupTapTime = now
        val opening = !expanded.contains(key)
        if (key==R10Policy.PIN_GROUP && launcherItems.none{it.id !in hiddenLaunchers}) {
            Toast.makeText(this,pinNotice.ifBlank{UiText.get(this,R.string.r10_pin_limit)},Toast.LENGTH_LONG).show()
            fetchLaunchers(force=true)
        }
        if (!opening) expanded.remove(key)
        else {
            if(R10Policy.parent(key)!=null) expanded.removeAll{R10Policy.parent(it)!=null}
            expanded.remove(key); expanded.add(0,key)
        }
        restartGroupAutoCollapse()
        redrawList(focusGroup = if (opening) key else null)
        // Only newly revealed rows animate; unchanged rows never blink or reorder for decoration.
    }

    override fun action(window: TaskWindow, monitorId: String?, maximize: Boolean) {
        restartGroupAutoCollapse()
        if(window.kind=="launcher") { launchPinned(window); return }
        selectedWindow=window
        if(!connected || paired==null) {Toast.makeText(this,UiText.get(this,R.string.r10_disconnected),Toast.LENGTH_SHORT).show();return}
        val p=paired!!
        val target=R10Policy.destination(monitorId,favoriteScreenId,screens)
        val direct=monitorId==null && !maximize && prefs.getString("tap_mode","standard")=="direct"
        actionThread.execute {
            try {
                val result=NetworkClient.touchWindow(p,window,target,maximize||direct,
                    allowMinimize=monitorId==null && !maximize,directMaximize=direct,
                    toggleMaximize=monitorId==null && maximize)
                if(!result.optBoolean("success",false))throw IllegalStateException(result.optString("message"))
                runOnUiThread {if(paired==p)ui.postDelayed({refreshFromPc()},200L)}
            }catch(ex:Exception){runOnUiThread{Toast.makeText(this,ex.message,Toast.LENGTH_LONG).show()}}
        }
    }

    override fun layout(window:TaskWindow,layout:String) {
        val p=paired ?: return
        if(!connected)return
        selectedWindow=window
        val destination=R10Policy.destination(null,favoriteScreenId,screens).ifBlank{window.monitorId}
        actionThread.execute {
            try {val result=NetworkClient.layout(p,window,destination,layout)
                runOnUiThread {if(!result.optBoolean("success"))Toast.makeText(this,result.optString("message"),Toast.LENGTH_LONG).show();ui.postDelayed({refreshFromPc()},250L)}}
            catch(ex:Exception){runOnUiThread{Toast.makeText(this,ex.message,Toast.LENGTH_LONG).show()}}
        }
    }

    override fun context(window: TaskWindow, anchor: View) {
        if(window.kind=="launcher") {
            val menu=PopupMenu(this,anchor)
            menu.menu.add(0,0,0,UiText.get(this,R.string.r10_tap_launch))
            menu.menu.add(0,1,1,UiText.get(this,R.string.r10_hide_session))
            menu.setOnMenuItemClickListener {if(it.itemId==0)launchPinned(window) else {hiddenLaunchers.add(window.id);redrawList()};true}
            menu.show();return
        }
        restartGroupAutoCollapse()
        val isPinned = window.id in pinned
        val popup = PopupMenu(this, anchor)
        // Toutes les commandes restent accessibles par maintien, onglet compris.
        popup.menu.add(0, 0, 0, UiText.legacy(if(favoriteScreenId==null)"Activer sur place" else "Activer sur l'écran favori"))
        popup.menu.add(0, 1, 1, UiText.legacy("Réduire la fenêtre"))
        popup.menu.add(0, 2, 2, UiText.legacy("Agrandir / Restaurer"))
        popup.menu.add(0, 3, 3, "${if (isPinned) UiText.legacy("Retirer des favoris") else if (window.kind == "tab") UiText.legacy("Épingler cet onglet") else UiText.legacy("Épingler en haut")}")
        popup.menu.add(0, 4, 4, UiText.legacy("Masquer de Taskbar Touch"))
        popup.menu.add(0, 5, 5, UiText.legacy("Voir le titre complet"))
        val destinations = popup.menu.addSubMenu(UiText.legacy("Déplacer vers un écran"))
        screens.take(5).forEachIndexed { n, display ->
            destinations.add(0, 10 + n, n, UiText.legacy("Écran ${n + 1}${if (display.id == window.monitorId) " · actuel" else ""}"))
        }
        popup.menu.add(0, 20, 15, UiText.get(this,R.string.r10_left))
        popup.menu.add(0, 21, 16, UiText.get(this,R.string.r10_right))
        popup.menu.add(0, 6, 20, if (window.kind == "tab") UiText.legacy("Fermer cet onglet") else UiText.legacy("Fermer la fenêtre"))
        popup.setOnMenuItemClickListener { selected ->
            when (selected.itemId) {
                0 -> action(window, R10Policy.destination(null,favoriteScreenId,screens).ifBlank{window.monitorId}, false)
                1 -> minimize(window)
                2 -> toggleMaximize(window)
                3 -> {
                    if (isPinned) pinned.remove(window.id) else pinned.add(window.id)
                    redrawList(true)
                }
                4 -> {
                    hiddenSession.add(window.id); pinned.remove(window.id)
                    redrawList()
                    Toast.makeText(this, UiText.legacy("Masqué dans Taskbar Touch (toujours ouvert)"), Toast.LENGTH_SHORT).show()
                }
                5 -> AlertDialog.Builder(this).setTitle(window.appName).setMessage(window.title)
                    .setPositiveButton(UiText.legacy("Fermer"), null).show()
                6 -> close(window)
                20 -> layout(window,"left")
                21 -> layout(window,"right")
                in 10..14 -> screens.getOrNull(selected.itemId - 10)?.let { action(window, it.id, false) }
            }
            true
        }
        popup.show()
    }

    override fun contextGroup(key: String, displayName: String, anchor: View) {
        if(key==R10Policy.PIN_GROUP) {
            AlertDialog.Builder(this).setTitle(UiText.get(this,R.string.r10_closed_pins)).setMessage(UiText.get(this,R.string.r10_pin_limit)).setPositiveButton("OK",null).show();return
        }
        restartGroupAutoCollapse()
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 1, if (key in expanded) UiText.legacy("Replier le groupe") else UiText.legacy("Déplier le groupe"))
        popup.menu.add(0, 2, 2, UiText.legacy("Fermer toutes les fenêtres / onglets du groupe…"))
        popup.menu.add(0, 3, 3, UiText.legacy("Masquer le groupe dans Taskbar Touch"))
        popup.menu.add(0, 4, 0, UiText.get(this, if(key in pinnedGroups)
            R.string.r102_unpin_group else R.string.r102_pin_group))
        popup.setOnMenuItemClickListener { selected ->
            when (selected.itemId) {
                1 -> toggleGroup(key)
                2 -> closeGroup(key)
                3 -> hideApplication(key)
                4 -> {
                    KioskTouchGestures.cancelPending()
                    if(key in pinnedGroups) pinnedGroups.remove(key) else pinnedGroups.add(key)
                    redrawList(true)
                }
            }
            true
        }
        popup.show()
    }

    override fun closeGroup(key: String) {
        restartGroupAutoCollapse()
        if (!connected || paired == null) {
            Toast.makeText(this, UiText.legacy("PC non connecté : fermeture impossible"), Toast.LENGTH_SHORT).show()
            return
        }
        val visible = TaskbarLogic.visible(items, hiddenSession, hiddenApps)
        val closePlan = GroupCloseSafety.plan(items, BrowserGrouping.members(visible, key))
        val targets = closePlan.targets
        if (targets.isEmpty()) {
            Toast.makeText(this, UiText.legacy("Fermez les fenêtres individuellement : leurs onglets ne sont pas tous identifiés."), Toast.LENGTH_LONG).show()
            return
        }
        val safetyText = if (closePlan.skippedNative > 0)
            UiText.legacy("\n${closePlan.skippedNative} fenêtre(s) navigateur non fermée(s) globalement pour protéger les onglets masqués. Utilisez leur ligne pour une fermeture explicite.") else ""
        val favoriteCount = targets.count { it.id in pinned || it.groupKey in pinnedGroups ||
            it.windowId?.let(R10Policy::windowGroup) in pinnedGroups }
        val name = targets.first().appName
        val favoriText = if (favoriteCount > 0) UiText.legacy("\nAttention : ${favoriteCount} favori(s) font aussi partie du groupe.") else ""
        AlertDialog.Builder(this)
            .setTitle(UiText.legacy("Fermer le groupe $name ?"))
            .setMessage(UiText.legacy("${targets.size} fenêtre(s) ou onglet(s) vont recevoir une demande de fermeture.") +
                favoriText + safetyText + UiText.legacy("\nLes applications avec des modifications non enregistrées peuvent afficher une confirmation sur le PC."))
            .setNegativeButton(UiText.legacy("Annuler"), null)
            .setPositiveButton(UiText.legacy("Fermer ${targets.size} élément(s)")) { _, _ -> closeGroupItems(targets) }
            .show()
    }

    private fun closeGroupItems(targets: List<TaskWindow>) {
        val p = paired ?: return
        // Capture immuable de la sélection au moment de la confirmation.
        // Fermer les onglets avant les fenêtres évite les IDs obsolètes.
        val snapshot = targets.distinctBy { it.id }.sortedBy { if (it.kind == "tab") 0 else 1 }
        actionThread.execute {
            var sent = 0
            var failed = 0
            for (window in snapshot) {
                try {
                    val response = if (window.kind == "tab") NetworkClient.closeTab(p, window.id)
                        else NetworkClient.closeWindow(p, window.id)
                    if (response.optBoolean("success", false)) sent++ else failed++
                } catch (_: Exception) { failed++ }
            }
            runOnUiThread {
                Toast.makeText(this,
                    if (failed == 0) UiText.legacy("$sent demande(s) de fermeture envoyée(s)")
                    else UiText.legacy("$sent demande(s) envoyée(s), $failed échec(s)"), Toast.LENGTH_LONG).show()
                ui.postDelayed({ refreshFromPc() }, 350L)
            }
        }
    }

    private fun hideApplication(key: String) {
        pinnedGroups.remove(key)
        if(R10Policy.parent(key)==null) {
            val parents=items.filter {it.groupKey==key}.mapNotNull {it.windowId}.toSet()
            pinnedGroups.removeAll {R10Policy.parent(it) in parents}
        }
        if(R10Policy.parent(key)!=null) {
            hiddenSession.addAll(BrowserGrouping.members(items,key).map {it.id})
            expanded.remove(key);redrawList();return
        }
        hiddenApps.add(key)
        prefs.edit().putStringSet("hidden_apps",hiddenApps.toSet()).apply()
        expanded.remove(key)
        restartGroupAutoCollapse()
        redrawList()
        Toast.makeText(this, UiText.legacy("Application masquée dans Taskbar Touch"),Toast.LENGTH_SHORT).show()
    }

    private fun manageHidden() {
        val hiddenWindows = (items.filter {it.id in hiddenSession}+launcherItems.filter {it.id in hiddenLaunchers}).distinctBy {it.id}
        val hiddenNames = hiddenApps.sorted()
        if (hiddenWindows.isEmpty() && hiddenNames.isEmpty()) {
            AlertDialog.Builder(this).setTitle(UiText.legacy("Éléments masqués"))
                .setMessage(UiText.legacy("Aucune application ou fenêtre masquée."))
                .setPositiveButton("OK",null).show()
            return
        }
        val options = hiddenNames.map { UiText.legacy("Application : ${AppIdentity.displayName(it)}") } +
            hiddenWindows.map { UiText.legacy("Session : ${it.title.take(55)}") }
        AlertDialog.Builder(this).setTitle(UiText.legacy("Toucher un élément pour le réafficher"))
            .setItems(options.toTypedArray()) { _, index ->
                if (index < hiddenNames.size) {
                    hiddenApps.remove(hiddenNames[index])
                    prefs.edit().putStringSet("hidden_apps",hiddenApps.toSet()).apply()
                } else {val id=hiddenWindows[index-hiddenNames.size].id;hiddenSession.remove(id);hiddenLaunchers.remove(id)}
                if (mode == "settings") showSettings() else redrawList()
            }
            .setNeutralButton(UiText.legacy("Tout réafficher")) { _, _ ->
                hiddenApps.clear(); hiddenSession.clear(); hiddenLaunchers.clear()
                prefs.edit().putStringSet("hidden_apps",emptySet()).apply()
                if (mode == "settings") showSettings() else redrawList()
            }
            .setNegativeButton(UiText.legacy("Annuler"),null).show()
    }

    override fun close(window: TaskWindow) {
        restartGroupAutoCollapse()
        val p = paired ?: return
        if (!connected) {
            Toast.makeText(this, UiText.legacy("PC non connecté : fermeture impossible"), Toast.LENGTH_SHORT).show()
            return
        }
        actionThread.execute {
            try {
                val result = if (window.kind == "tab") NetworkClient.closeTab(p, window.id)
                    else NetworkClient.closeWindow(p, window.id)
                if (!result.optBoolean("success", false))
                    throw IllegalStateException(result.optString("message", UiText.legacy("Fermeture refusée")))
                runOnUiThread { ui.postDelayed({ refreshFromPc() }, 250L) }
            } catch (ex: Exception) {
                runOnUiThread { Toast.makeText(this,
                    UiText.legacy("Fermeture impossible : ${ex.message?.take(90)}"), Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun toggleMaximize(window: TaskWindow) {
        val p = paired ?: return
        actionThread.execute {
            try {
                val result = if (window.kind == "tab") NetworkClient.toggleMaximizeTab(p, window.id)
                    else NetworkClient.toggleMaximizeWindow(p, window.id)
                if (!result.optBoolean("success", false))
                    throw IllegalStateException(result.optString("message", UiText.legacy("Agrandissement refusé")))
                runOnUiThread { ui.postDelayed({ refreshFromPc() }, 250L) }
            } catch (ex: Exception) {
                runOnUiThread { Toast.makeText(this,
                    UiText.legacy("Action impossible : ${ex.message?.take(90)}"), Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun minimize(window: TaskWindow) {
        restartGroupAutoCollapse()
        if (!connected || window.kind == "launcher") return
        val p = paired ?: return
        actionThread.execute {
            try {
                val response = NetworkClient.minimizeWindow(p, window.windowId ?: window.id)
                if (!response.optBoolean("success", false)) throw IllegalStateException(response.optString("message"))
                runOnUiThread { if(paired==p)ui.postDelayed({ refreshFromPc() }, 250) }
            } catch (ex: Exception) { runOnUiThread { Toast.makeText(this,UiText.legacy("Réduction impossible : ${ex.message}"),Toast.LENGTH_LONG).show() } }
        }
    }

    private fun parseDisplays(json: JSONArray): List<TaskDisplay> = (0 until json.length().coerceAtMost(5)).map { i ->
        val o = json.getJSONObject(i)
        TaskDisplay(o.getString("id"),o.optString("label","Écran ${i+1}"),o.optBoolean("primary",false),
            o.optInt("x",0),o.optInt("y",0),o.optInt("width",1920),o.optInt("height",1080))
    }
    /** org.json peut convertir JSONObject.NULL en la chaîne "null" avec optString().
     *  isNull() empêche la contamination des groupes d'applications. */
    private fun JSONObject.optionalWireText(key: String): String? =
        if (isNull(key)) null else AppIdentity.optionalText(optString(key, ""))

    private fun parseWindows(json: JSONArray, type: String): List<TaskWindow> = (0 until json.length()).mapNotNull { i ->
        val o = json.getJSONObject(i)
        val id = o.optString("id",o.optString("tabId",""))
        if (id.isBlank()) return@mapNotNull null
        TaskWindow(id, o.optionalWireText("title") ?: UiText.legacy("Sans titre"),
            o.optionalWireText("application") ?: if (type == "tab") "Chrome" else "Application",
            o.optString("monitorId", screens.firstOrNull()?.id ?: ""),
            if (type == "tab") "tab" else "window", o.optionalWireText("windowId"),
            o.optionalWireText("iconPngBase64") ?: o.optionalWireText("faviconPngBase64"),
            o.optBoolean("minimized",false),o.optBoolean("foreground",false),o.optLong("lastActive",0L),
            o.optionalWireText("pwaId"),
            o.optionalWireText("pwaName"),
            o.optionalWireText("pwaBrowser"))
    }
    private fun mergeWindowsAndTabs(windows: List<TaskWindow>, tabItems: List<TaskWindow>): List<TaskWindow> {
        // R9.3 : sans relation sûre entre HWND et chrome.windows.Window.id,
        // supprimer une entrée par similarité de titre/écran pourrait faire disparaître
        // une vraie fenêtre. Le regroupement natif utilise AppUserModelID vérifié.
        // Les éventuels doublons restent accessibles, jamais effacés au hasard.
        return windows + tabItems
    }

    private fun refreshFromPc() {
        if (fetchBusy || mode != "kiosk") return
        val p = paired ?: return
        fetchBusy = true
        thread.execute {
            try {
                val state = NetworkClient.state(p)
                val monitors = parseDisplays(state.getJSONArray("displays"))
                val windows = parseWindows(state.getJSONArray("windows"), "window")
                val tabItems = parseWindows(state.getJSONArray("tabs"), "tab")
                // Ne jamais remplacer des onglets par une liste vide lors d'une erreur
                // HTTP ou TLS. Conserver le dernier affichage, signaler la déconnexion.
                val visibleItems = mergeWindowsAndTabs(windows, tabItems)
                runOnUiThread {
                    fetchBusy = false
                    if (mode != "kiosk" || paired != p) return@runOnUiThread
                    connected = true
                    setStatusColor()
                    val present = visibleItems.map { it.id }.toSet()
                    retainedSessionIds = sessionPresence.update(present, android.os.SystemClock.elapsedRealtime())
                    stableItemOrder.keys.retainAll(retainedSessionIds)
                    pinned.retainAll(retainedSessionIds)
                    hiddenSession.retainAll(retainedSessionIds)
                    val groupsPresent = visibleItems.map { it.groupKey }.toSet() +
                        visibleItems.filter {it.kind=="tab"}.mapNotNull {it.windowId?.let(R10Policy::windowGroup)}
                    pinnedGroups.retainAll(groupPresence.update(groupsPresent,android.os.SystemClock.elapsedRealtime()))
                    for (item in visibleItems) if (item.id !in stableItemOrder)
                        stableItemOrder[item.id] = nextStableOrder++
                    val orderedItems = visibleItems.sortedBy { stableItemOrder[it.id] ?: Long.MAX_VALUE }
                    val changed = items != orderedItems || screens != monitors
                    val screensChanged = screens != monitors
                    screens = monitors
                    items = orderedItems
                    if (screensChanged) drawHeader()
                    if (changed) requestRedraw()
                    ensureR10()
                    fetchLaunchers()
                }
            } catch (ex: Exception) {
                runOnUiThread { fetchBusy = false; connected = false; syncedPreferences=""; setStatusColor() }
            }
        }
    }

    private fun onFoundPc(found: FoundPc) {
        candidates["${found.host}:${found.port}"] = found
        if (mode == "wizard" && stage == 2) wizard?.updateCandidates(candidates.values)
        val previous = paired
        if (previous != null && (previous.host != found.host || previous.port != found.port)) {
            // Retrouve le PC après changement de DHCP, mais ne change d'adresse que
            // si le certificat TLS est exactement celui déjà associé.
            thread.execute {
                try {
                    if (NetworkClient.probeFingerprint(found.host,found.port) != previous.fingerprint) return@execute
                    val replacement = previous.copy(host=found.host,port=found.port)
                    NetworkClient.status(replacement)
                    runOnUiThread {
                        if (paired == previous) {
                            paired = replacement
                            store.save(replacement)
                            connected = true
                            setStatusColor()
                            if (mode == "kiosk") refreshFromPc()
                        }
                    }
                } catch (_: Exception) { /* Toujours retenter. Ne jamais changer de certificat. */ }
            }
        }
    }

    private fun showScreenMap() {
        if (screens.isEmpty()) {
            Toast.makeText(this, UiText.legacy("Aucun écran détecté"), Toast.LENGTH_SHORT).show()
            return
        }
        val displays = screens.take(5)
        lateinit var dialog: AlertDialog
        val map = MonitorMapView(this, theme, displays, favoriteScreenId) { target ->
            favoriteScreenId = target.id
            pcPreferences.favorite(paired,target.id)
            drawHeader()
            dialog.dismiss()
        }.apply {
            minimumWidth = dp(285f)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(236f))
        }
        // AlertDialog.Builder.setView n'accepte que View (ou un ID de layout).
        // Les marges du plan sont appliquees sur un conteneur plutot que sur Builder.
        val mapContainer = FrameLayout(this).apply {
            setPadding(dp(12f), dp(8f), dp(12f), dp(6f))
            addView(map, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(236f)))
        }
        dialog = AlertDialog.Builder(this)
            .setTitle(UiText.legacy("Disposition réelle de Windows"))
            .setMessage(UiText.legacy("Touchez un écran pour le choisir comme favori."))
            .setView(mapContainer)
            .setNeutralButton(UiText.get(this,R.string.r10_none_favorite)) {_,_->favoriteScreenId=null;pcPreferences.favorite(paired,null);drawHeader()}
            .setNegativeButton(UiText.get(this,R.string.r10_close), null)
            .create()
        dialog.show()
    }

    private fun showWizard(step: Int) {
        stage = step
        normalBars()
        resetUi("wizard")
        wizard = FirstRunFlow(this, theme, object : FirstRunFlow.Actions {
            override fun goTo(step: Int) = showWizard(step)
            override fun choose(pc: FoundPc) = choosePc(pc)
            override fun manual() = manualAddress()
            override fun retryDiscovery() {
                discovery?.stop(); discovery?.start()
                wizard?.updateCandidates(candidates.values)
            }
            override fun finish() {if(!prefs.getBoolean("r10_tutorial_seen",false))showTutorial() else enterKiosk()}
        })
        wizard?.render(root, step, candidates.values)
    }

    private fun manualAddress() {
        val input = EditText(this).apply { hint = "192.168.1.50:18766"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle(UiText.legacy("Adresse du PC (HTTPS)")).setView(input)
            .setNegativeButton(UiText.legacy("Annuler"),null)
            .setPositiveButton(UiText.legacy("Continuer")) { _,_ ->
                val value = ConnectionAddress.parse(input.text.toString())
                if (value == null) Toast.makeText(this,UiText.legacy("Adresse invalide"),Toast.LENGTH_LONG).show()
                else choosePc(FoundPc(value.host,value.port,value.host))
            }.show()
    }

    private fun choosePc(found: FoundPc) {
        showWizard(3)
        thread.execute {
            try {
                val fingerprint = NetworkClient.probeFingerprint(found.host,found.port)
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle(UiText.legacy("Vérifier le certificat du PC"))
                        .setMessage(UiText.legacy("${found.advertisedName}\n\nEmpreinte SHA-256 :\n$fingerprint\n\nComparez avec celle affichée sur l'agent Windows. Ne continuez pas en cas de différence."))
                        .setNegativeButton(UiText.legacy("Annuler"),null)
                        .setPositiveButton(UiText.legacy("L'empreinte correspond")) { _,_ -> pinDialog(found,fingerprint) }.show()
                }
            } catch (ex: Exception) {
                runOnUiThread { AlertDialog.Builder(this).setTitle(UiText.legacy("PC inaccessible"))
                    .setMessage(UiText.legacy("Impossible de joindre ${found.host}:${found.port} en HTTPS.\n${ex.message}"))
                    .setPositiveButton("OK",null).show() }
            }
        }
    }
    private fun pinDialog(found: FoundPc, fingerprint: String) {
        val pin = EditText(this).apply {
            hint = UiText.legacy("Code PIN à 6 chiffres")
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        }
        AlertDialog.Builder(this).setTitle(UiText.legacy("Code d'association Windows"))
            .setView(pin).setNegativeButton(UiText.legacy("Annuler"),null)
            .setPositiveButton(UiText.legacy("Associer")) { _,_ ->
                val code = pin.text.toString()
                if (!code.matches(Regex("[0-9]{6}"))) {
                    Toast.makeText(this,UiText.legacy("Code PIN : 6 chiffres requis"),Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                thread.execute {
                    try {
                        val p = NetworkClient.pair(found.host,found.port,fingerprint,store.deviceId(),code)
                        store.save(p)
                        runOnUiThread {
                            paired=p;connected=true;favoriteScreenId=pcPreferences.favorite(p)
                            r10Ready=false;syncedPreferences="";launcherItems=emptyList();hiddenLaunchers.clear()
                            pinned.clear();pinnedGroups.clear();groupPresence.clear();hiddenSession.clear();expanded.clear();items=emptyList();screens=emptyList();stableItemOrder.clear();selectedWindow=null;retainedSessionIds=emptySet();sessionPresence.clear()
                            showWizard(4)
                        }
                    } catch (ex: Exception) {
                        runOnUiThread { AlertDialog.Builder(this).setTitle(UiText.legacy("Appairage refusé"))
                            .setMessage(ex.message).setPositiveButton(UiText.legacy("Réessayer")) { _,_ -> pinDialog(found,fingerprint) }.show() }
                    }
                }
            }.show()
    }


    private fun showSettings() {
        normalBars()
        resetUi("settings")
        SettingsPanel(this,theme,prefs,object: SettingsPanel.Actions {
            override fun backToKiosk() = enterKiosk()
            override fun connect() = showWizard(2)
            override fun forget() {
                AlertDialog.Builder(this@MainActivity).setTitle(UiText.legacy("Oublier ce PC ?"))
                    .setNegativeButton(UiText.legacy("Annuler"),null)
                    .setPositiveButton(UiText.legacy("Oublier")) { _,_ ->
                        store.clear(); paired=null; connected=false
                        screens=emptyList(); items=emptyList(); pinned.clear(); pinnedGroups.clear(); groupPresence.clear(); expanded.clear()
                        hiddenSession.clear(); hiddenLaunchers.clear(); launcherItems=emptyList();selectedWindow=null;r10Ready=false;syncedPreferences=""
                        sessionPresence.clear(); retainedSessionIds = emptySet()
                        stableItemOrder.clear(); nextStableOrder = 0L
                        showWizard(0)
                    }.show()
            }
            override fun chooseFavoriteScreen() {
                if (screens.isEmpty()) Toast.makeText(this@MainActivity,UiText.legacy("Aucun écran détecté"),Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this@MainActivity).setTitle(UiText.legacy("Écran favori"))
                    .setItems((listOf(UiText.get(this@MainActivity,R.string.r10_none_favorite))+screens.map{it.label}).toTypedArray()) { _,i ->
                        favoriteScreenId=if(i==0)null else screens[i-1].id
                        pcPreferences.favorite(paired,favoriteScreenId);showSettings()
                    }.show()
            }
            override fun manageHidden() = this@MainActivity.manageHidden()
            override fun clearSessionPins() {
                AlertDialog.Builder(this@MainActivity).setTitle(UiText.legacy("Retirer les favoris de session ?"))
                    .setNegativeButton(UiText.legacy("Annuler"),null)
                    .setPositiveButton(UiText.legacy("Tout retirer")) { _,_ -> pinned.clear(); pinnedGroups.clear(); showSettings() }.show()
            }
            override fun changedAppearance() {UiText.init(this@MainActivity,prefs.getString("language","system"));syncedPreferences="";refreshStyle();showSettings()}
            override fun tutorial() = showTutorial()
            override fun taskbarPreference(value:Boolean?) {
                pcPreferences.autoHide(paired,value);syncedPreferences="";ensureR10(force=true);showSettings()
            }
            override fun showScreenMap() = this@MainActivity.showScreenMap()
        }).render(root, paired, screens.size, pinned.size+pinnedGroups.size,
            screens.find{it.id==favoriteScreenId}?.label)
    }
    private fun showTutorial() {
        normalBars();resetUi("tutorial")
        tutorial=InteractiveTutorial(this,theme,screens.size==1){finishTutorial()}
        tutorial!!.show(root)
    }
    private fun finishTutorial() {
        prefs.edit().putBoolean("r10_tutorial_seen",true).apply()
        tutorial=null
        if(paired!=null)enterKiosk() else showWizard(0)
    }
    private fun ensureR10(force:Boolean=false) {
        val p=paired ?: return
        if(r10ProbeBusy || !connected)return
        val signature=p.fingerprint+UiText.language+pcPreferences.autoHide(p)
        if(!force && r10Ready && syncedPreferences==signature && android.os.SystemClock.elapsedRealtime()-preferencesAt<20000L)return
        r10ProbeBusy=true
        catalogThread.execute {
            try {
                val capabilities=NetworkClient.capabilities(p)
                val enabled=capabilities.optBoolean("remote",false)
                val settings=JSONObject().put("language",UiText.language)
                pcPreferences.autoHide(p)?.let{settings.put("autoHide",it)}
                val response=NetworkClient.postR10(p,"preferences",settings)
                runOnUiThread {
                    r10ProbeBusy=false
                    if(paired==p){r10Ready=enabled;syncedPreferences=signature;preferencesAt=android.os.SystemClock.elapsedRealtime()
                        if(!response.optBoolean("success",false))Toast.makeText(this,response.optString("message"),Toast.LENGTH_LONG).show()}
                }
            } catch(_:Exception) {runOnUiThread {r10ProbeBusy=false;r10Ready=false}}
        }
    }
    private fun fetchLaunchers(force:Boolean=false) {
        val p=paired ?: return
        if(!connected || !prefs.getBoolean("show_windows_pins",false) || catalogBusy)return
        val now=android.os.SystemClock.elapsedRealtime()
        if(!force && now-catalogAt<6000L)return
        catalogAt=now;catalogBusy=true
        catalogThread.execute {
            try {
                val result=NetworkClient.readR10(p,"pins")
                val data=result.optJSONArray("items")?:JSONArray()
                val candidates=(0 until data.length()).mapNotNull {n->val app=data.getJSONObject(n)
                    if(app.optBoolean("isOpen"))null else TaskWindow(app.getString("id"),app.getString("name"),"Windows","",kind="launcher",
                        iconPngBase64=AppIdentity.optionalText(app.optString("iconPngBase64",""))) }
                runOnUiThread {catalogBusy=false;if(paired==p){val change=launcherItems!=candidates;launcherItems=candidates;pinNotice=UiText.get(this,R.string.r10_pin_limit);if(change)requestRedraw()}}
            }catch(_:Exception){runOnUiThread{catalogBusy=false;pinNotice=UiText.get(this,R.string.r10_unsupported)}}
        }
    }
    private fun launchPinned(item:TaskWindow) {
        val p=paired ?: return
        if(!connected)return
        actionThread.execute {
            try {val response=NetworkClient.postR10(p,"pins/launch",JSONObject().put("id",item.id))
                runOnUiThread{if(!response.optBoolean("success",false))Toast.makeText(this,response.optString("message"),Toast.LENGTH_LONG).show()
                    ui.postDelayed({refreshFromPc();fetchLaunchers(force=true)},900L)}}
            catch(ex:Exception){runOnUiThread{Toast.makeText(this,ex.message,Toast.LENGTH_LONG).show()}}
        }
    }
    private fun remoteCommand(command:String) {
        val p=paired ?: return
        if(!connected){Toast.makeText(this,UiText.get(this,R.string.r10_disconnected),Toast.LENGTH_SHORT).show();return}
        actionThread.execute{try{val result=NetworkClient.remote(p,command)
            runOnUiThread{if(!result.optBoolean("success",false))Toast.makeText(this,result.optString("message"),Toast.LENGTH_LONG).show()}}
            catch(ex:Exception){runOnUiThread{Toast.makeText(this,ex.message,Toast.LENGTH_LONG).show()}}}
    }
    private fun showRemote() {
        val p=paired ?: return
        if(!connected)return
        KioskTouchGestures.cancelPending();secondaryPanel?.dismissImmediately()
        val target=selectedWindow?.let {last->items.firstOrNull{it.id==last.id}} ?: items.firstOrNull{it.foreground}
        secondaryPanel=RemotePanel(this,theme,prefs,p,target){w,l->layout(w,l)}.also{it.show()}
    }


}
