package com.taskbartouch.app

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.view.View
import android.view.animation.PathInterpolator

/** Effects only: never dispatch a command from an animation callback. No global interaction lock. */
internal object UiMotion {
    private val ease = PathInterpolator(0.20f, 0f, 0f, 1f)
    fun enabled(context: Context): Boolean =
        !context.getSharedPreferences("taskbar_touch_settings_v1",Context.MODE_PRIVATE).getBoolean("reduce_motion",false) &&
            (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
    fun duration(context: Context, value: Long): Long = if(enabled(context))value else 0L
    fun settle(view: View) {
        view.animate().cancel()
        view.translationX=0f;view.translationY=0f;view.alpha=1f;view.scaleX=1f;view.scaleY=1f
    }
    fun reveal(view: View) {
        settle(view)
        if(!enabled(view.context)) return
        view.translationY=6f*view.resources.displayMetrics.density
        view.alpha=0.75f
        view.animate().translationY(0f).alpha(1f).setInterpolator(ease).setDuration(DesignTokens.REVEAL_MS).start()
    }
    fun restoreSwipe(view: View) {
        view.animate().cancel()
        if(!enabled(view.context)){settle(view);return}
        view.animate().translationX(0f).alpha(1f).setInterpolator(ease).setDuration(DesignTokens.RETURN_MS).start()
    }
    fun commitSwipe(view: View, direction: Float) {
        view.animate().cancel()
        if(!enabled(view.context)) return // Still dispatch the close request, no visual delay.
        view.animate().translationX(if(direction<0)-view.width.toFloat() else view.width.toFloat())
            .alpha(0.28f).setInterpolator(ease).setDuration(150L).start()
    }
    fun restorePanel(view: View) {
        view.animate().cancel()
        if(!enabled(view.context)){settle(view);return}
        view.animate().translationY(0f).alpha(1f).setInterpolator(ease).setDuration(DesignTokens.RETURN_MS).start()
    }
    fun openPanel(view: View) {
        settle(view)
        if(!enabled(view.context))return
        view.translationY=(view.height*0.14f).coerceAtLeast(24f*view.resources.displayMetrics.density)
        view.alpha=0.85f
        view.animate().translationY(0f).alpha(1f).setInterpolator(ease).setDuration(DesignTokens.PANEL_MS).start()
    }
    fun closePanel(view: View, finished: () -> Unit) {
        view.animate().cancel()
        if(!enabled(view.context)){finished();return}
        view.animate().translationY((view.height*0.14f).coerceAtLeast(24f*view.resources.displayMetrics.density))
            .alpha(0f).setInterpolator(ease).setDuration(160L).withEndAction { finished() }.start()
    }
}
