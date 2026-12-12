package com.taskbartouch.app

import kotlin.math.abs
import kotlin.math.max

/** R10.2: only the release position commits an action, not velocity or peak distance.
 * A deliberate half swipe minimises. A longer swipe closes. Both directions are equivalent.
 * No action for a short/vertical movement; group headers have no implicit bulk-minimise. */
object RowSwipePolicy {
    enum class Action { NONE, MINIMIZE, CLOSE }
    fun minimizeDistance(width: Float, density: Float): Float = max(56f * density, width * 0.28f)
    fun closeDistance(width: Float, density: Float): Float = max(128f * density, width * 0.68f)
    fun resolve(dx: Float, dy: Float, width: Float, density: Float,
                canMinimize: Boolean, canClose: Boolean): Action {
        if (!dx.isFinite() || !dy.isFinite() || !width.isFinite() || !density.isFinite() ||
            width <= 0f || density <= 0f || abs(dx) <= abs(dy) * 1.4f) return Action.NONE
        val distance = abs(dx)
        return when {
            canClose && distance >= closeDistance(width, density) -> Action.CLOSE
            canMinimize && distance >= minimizeDistance(width, density) -> Action.MINIMIZE
            else -> Action.NONE
        }
    }
}
