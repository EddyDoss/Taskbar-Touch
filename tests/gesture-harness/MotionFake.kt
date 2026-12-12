package com.taskbartouch.app
import android.view.View
object R{object id{const val gesture_cleanup=1;const val swipe_reset=2}}
internal object UiMotion {
    fun settle(view:View){view.translationX=0f;view.alpha=1f}
    fun restoreSwipe(view:View)=settle(view)
    fun commitSwipe(view:View,direction:Float){view.translationX=if(direction<0)-view.width.toFloat() else view.width.toFloat()}
}
