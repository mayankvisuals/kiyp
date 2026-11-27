package com.kiyp.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.kiyp.app.data.nlp.Point2D
import kotlinx.coroutines.Job
import kotlin.math.hypot
import kotlin.math.max

/**
 * Spatial bounds for a single key inside the keyboard grid.
 * Both grid-local coordinates (for fast pointer hit testing) and window coordinates
 * (for positioning preview bubbles / overlays) are tracked.
 */
data class KeyHitTarget(
    val keyData: KeyData,
    val token: String,
    val gridRect: Rect,
    val windowRect: Rect
)

/**
 * Pure hit-testing & two-thumb rollover helper functions.
 * Kept framework-agnostic so multi-touch and dead-zone snapping can be unit-tested directly.
 */
object KeyboardHitTester {

    fun keyToken(keyData: KeyData): String = "${keyData.action.name}_${keyData.text}"

    /**
     * Finds the key hit at grid-local coordinate ([x], [y]).
     * First checks strict rect containment, then falls back to nearest key edge within
     * [maxSnapDistancePx] so inter-key padding gaps never drop fast taps.
     */
    fun findHitTarget(
        x: Float,
        y: Float,
        targets: List<KeyHitTarget>,
        maxSnapDistancePx: Float
    ): KeyHitTarget? {
        if (targets.isEmpty()) return null

        // Pass 1: exact inside rect
        for (i in targets.indices) {
            val t = targets[i]
            val r = t.gridRect
            if (x >= r.left && x <= r.right && y >= r.top && y <= r.bottom) {
                return t
            }
        }

        // Pass 2: nearest key edge within snap radius (dead-zone elimination)
        val maxDistSq = maxSnapDistancePx * maxSnapDistancePx
        var bestTarget: KeyHitTarget? = null
        var bestDistSq = Float.MAX_VALUE
        for (i in targets.indices) {
            val t = targets[i]
            val r = t.gridRect
            val dx = max(r.left - x, max(0f, x - r.right))
            val dy = max(r.top - y, max(0f, y - r.bottom))
            val distSq = dx * dx + dy * dy
            if (distSq <= maxDistSq && distSq < bestDistSq) {
                bestDistSq = distSq
                bestTarget = t
            }
        }
        return bestTarget
    }

    /**
     * Returns true if [firstAction] is eligible to be eagerly committed when a second thumb
     * presses down on [secondAction] during rapid alternating two-thumb typing (rollover).
     */
    fun canEarlyCommitOnRollover(firstAction: KeyAction, secondAction: KeyAction): Boolean {
        val firstEligible = firstAction == KeyAction.INPUT_TEXT ||
            firstAction == KeyAction.SPACE ||
            firstAction == KeyAction.COMMA ||
            firstAction == KeyAction.PERIOD
        if (!firstEligible) return false

        // Do not early-commit if the second finger is pressing Shift or Backspace
        return secondAction != KeyAction.SHIFT
    }

    /**
     * Disambiguates continuous swipe gestures from fast single-key thumb micro-slides.
     */
    fun shouldActivateSwipe(
        startTarget: KeyHitTarget,
        currentTarget: KeyHitTarget?,
        distanceFromStartPx: Float,
        touchSlopPx: Float,
        activePointerCount: Int
    ): Boolean {
        if (activePointerCount != 1) return false
        if (startTarget.keyData.action != KeyAction.INPUT_TEXT) return false
        val startChar = startTarget.keyData.text.firstOrNull()?.lowercaseChar() ?: return false
        if (startTarget.keyData.text.length != 1 || startChar !in 'a'..'z') return false

        // Clear long drag anywhere
        if (distanceFromStartPx >= touchSlopPx * 2.4f) return true

        // Shorter drag only counts as swipe if pointer crossed into a DIFFERENT alphabet key
        if (currentTarget != null &&
            currentTarget.token != startTarget.token &&
            currentTarget.keyData.action == KeyAction.INPUT_TEXT &&
            distanceFromStartPx >= touchSlopPx * 1.45f
        ) {
            return true
        }
        return false
    }
}

internal class ActivePointerSession(
    val pointerId: Long,
    val initialTarget: KeyHitTarget,
    val downPos: Offset,
    var lastPos: Offset = downPos,
    var committedEarly: Boolean = false,
    var isLongPressTriggered: Boolean = false,
    var isSwiping: Boolean = false,
    var isTrackpadActive: Boolean = false,
    var accumulatedTrackpadDx: Float = 0f,
    var isBackspaceSwipeActive: Boolean = false,
    var backspaceSelectedWords: Int = 0,
    var isEnterOverlayActive: Boolean = false,
    var isEnterPillHovered: Boolean = false,
    var lastSwipePreviewTimeMs: Long = 0L,
    var longPressJob: Job? = null,
    var repeatJob: Job? = null
)

internal fun List<Offset>.toPoint2DList(): List<Point2D> {
    val out = ArrayList<Point2D>(size)
    for (i in indices) {
        val p = this[i]
        out.add(Point2D(p.x, p.y))
    }
    return out
}

internal fun distance(a: Offset, b: Offset): Float = hypot(a.x - b.x, a.y - b.y)
