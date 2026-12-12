package com.taskbartouch.app

import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max

/**
 * R9.7 : coordination par ID, jamais par index de ligne ou position visuelle.
 * Deux appuis sur DEUX lignes différentes libèrent immédiatement la première commande.
 * Le double appui sur la MEME ligne remplace le simple, sans déplacer puis minimiser.
 * R10.2: mi-course = réduction; glissement long = fermeture, seulement au relâchement.
 */
internal object KioskTouchGestures {
    private val handler = Handler(Looper.getMainLooper())
    private val doubleTapMs = ViewConfiguration.getDoubleTapTimeout().toLong()
    private data class PendingTap(
        val id: String,
        val at: Long,
        val x: Float,
        val y: Float,
        val single: () -> Unit,
        val runner: Runnable
    )
    private var pending: PendingTap? = null

    fun cancelPending() { clearPending(execute = false) }

    private fun clearPending(execute: Boolean) {
        val p = pending ?: return
        handler.removeCallbacks(p.runner)
        pending = null
        if (execute) p.single()
    }

    private fun onDown(id: String, event: MotionEvent, nearPx: Float): Boolean {
        val p = pending ?: return false
        val close = p.id == id && event.eventTime - p.at in 0L..doubleTapMs &&
            abs(event.rawX - p.x) <= nearPx && abs(event.rawY - p.y) <= nearPx
        if (!close) clearPending(execute = true) // Ligne différente = action sans attente.
        else handler.removeCallbacks(p.runner) // Deuxième doigt : pas de simple en parallèle.
        return close
    }

    private fun onTapUp(id: String, event: MotionEvent, second: Boolean, nearPx: Float,
                        single: () -> Unit, double: () -> Unit) {
        val p = pending
        if (second && p != null && p.id == id &&
            abs(event.rawX - p.x) <= nearPx && abs(event.rawY - p.y) <= nearPx) {
            clearPending(execute = false)
            double()
            return
        }
        clearPending(execute = true)
        val at = event.eventTime
        val x = event.rawX
        val y = event.rawY
        val runner = Runnable {
            val current = pending
            if (current?.id == id && current.at == at) clearPending(execute = true)
        }
        pending = PendingTap(id, at, x, y, single, runner)
        handler.postDelayed(runner, doubleTapMs)
    }

    fun install(view: View, id: String, single: () -> Unit, double: () -> Unit,
                long: (() -> Unit)? = null, swipeClose: (() -> Unit)? = null,
                swipeSurface: View = view, immediateSingle: Boolean = false, swipeBackdrop: View? = null,
                swipeMinimize: (() -> Unit)? = null, swipeStage: ((RowSwipePolicy.Action) -> Unit)? = null) {
        (view.getTag(R.id.gesture_cleanup) as? Runnable)?.run()
        val config = ViewConfiguration.get(view.context)
        val slop = config.scaledTouchSlop.toFloat()
        val nearPx = slop * 4.5f
        val density = view.resources.displayMetrics.density
        var startX = 0f
        var startY = 0f
        var secondCandidate = false
        var longFired = false
        var horizontal = false
        var vertical = false
        var currentStage = RowSwipePolicy.Action.NONE
        var cancelled = false
        val longTask = Runnable {
            if (!horizontal && !vertical && !longFired && long != null) {
                longFired = true
                clearPending(execute = false)
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                long()
            }
        }

        fun clearReset() {
            (swipeSurface.getTag(R.id.swipe_reset) as? Runnable)?.let { swipeSurface.removeCallbacks(it) }
            swipeSurface.setTag(R.id.swipe_reset, null)
        }
        fun restore() {
            clearReset()
            UiMotion.restoreSwipe(swipeSurface)
            swipeBackdrop?.visibility = View.INVISIBLE
        }
        view.setTag(R.id.gesture_cleanup, Runnable {
            view.removeCallbacks(longTask)
            clearReset()
            swipeSurface.animate().cancel()
            swipeBackdrop?.visibility = View.INVISIBLE
            if(horizontal) view.parent?.requestDisallowInterceptTouchEvent(false)
        })
        view.isClickable = true
        view.isLongClickable = long != null
        view.setOnClickListener { single() } // Accès TalkBack/clavier, hors MotionEvent.
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    clearReset()
                    UiMotion.settle(swipeSurface)
                    swipeBackdrop?.visibility=View.INVISIBLE
                    cancelled=false
                    view.isPressed=true
                    view.drawableHotspotChanged(event.x,event.y)
                    startX = event.rawX; startY = event.rawY
                    horizontal = false; vertical = false; longFired = false; currentStage = RowSwipePolicy.Action.NONE
                    swipeStage?.invoke(RowSwipePolicy.Action.NONE)
                    secondCandidate = onDown(id, event, nearPx)
                    if (long != null) view.postDelayed(longTask, ViewConfiguration.getLongPressTimeout().toLong())
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    cancelled=true;view.isPressed=false;view.removeCallbacks(longTask)
                    if(secondCandidate)clearPending(execute=false)
                    restore();view.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (abs(dx) > slop || abs(dy) > slop) {view.removeCallbacks(longTask);view.isPressed=false}
                    if (!cancelled && !vertical && !horizontal && !longFired) {
                        if (abs(dy) > slop * 1.5f && abs(dy) > abs(dx) * 1.3f) vertical = true
                        else if ((swipeClose != null || swipeMinimize != null) && abs(dx) > slop * 1.7f && abs(dx) > abs(dy) * 1.4f) {
                            horizontal = true
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    if (horizontal && !cancelled) {
                        swipeSurface.animate().cancel()
                        swipeBackdrop?.visibility=View.VISIBLE
                        swipeSurface.translationX = dx
                        swipeSurface.alpha = (1f - abs(dx) / max(1f, swipeSurface.width.toFloat()) * 0.36f)
                            .coerceIn(0.65f, 1f)
                        val stage = RowSwipePolicy.resolve(dx, dy, swipeSurface.width.toFloat(), density,
                            swipeMinimize != null, swipeClose != null)
                        if (stage != currentStage) {
                            currentStage = stage
                            swipeStage?.invoke(stage)
                            if (stage != RowSwipePolicy.Action.NONE)
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.removeCallbacks(longTask)
                    view.isPressed=false
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    when {
                        cancelled -> restore()
                        horizontal -> {
                            if (secondCandidate) clearPending(execute = false)
                            when (RowSwipePolicy.resolve(dx, dy, swipeSurface.width.toFloat(), density,
                                swipeMinimize != null, swipeClose != null)) {
                                RowSwipePolicy.Action.CLOSE -> {
                                    UiMotion.commitSwipe(swipeSurface,dx)
                                    swipeClose?.invoke() // Never wait for the visual transition.
                                    // A refused close / Save dialog must leave the row accessible.
                                    val reset=Runnable { UiMotion.restoreSwipe(swipeSurface);swipeBackdrop?.visibility=View.INVISIBLE }
                                    swipeSurface.setTag(R.id.swipe_reset,reset)
                                    swipeSurface.postDelayed(reset,450L)
                                }
                                RowSwipePolicy.Action.MINIMIZE -> {
                                    restore() // Reduced windows remain in the taskbar.
                                    swipeMinimize?.invoke()
                                }
                                RowSwipePolicy.Action.NONE -> restore()
                            }
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        vertical -> { if (secondCandidate) clearPending(execute = true) }
                        !longFired && abs(dx) <= slop * 2f && abs(dy) <= slop * 2f -> {
                            if (immediateSingle) single() // Groupe : ouverture instantanée, pas de double action.
                            else onTapUp(id, event, secondCandidate, nearPx, single, double)
                        }
                        secondCandidate -> clearPending(execute = true)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.isPressed=false
                    view.removeCallbacks(longTask)
                    if (secondCandidate) clearPending(execute = true)
                    if (horizontal) {
                        restore()
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    true
                }
                else -> true
            }
        }
    }
}
