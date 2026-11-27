package com.kiyp.app.data.nlp

import androidx.compose.runtime.Stable
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

data class Point2D(val x: Float, val y: Float)

data class KeyRect(
    val char: Char,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)

    fun contains(x: Float, y: Float): Boolean {
        return x in left..right && y in top..bottom
    }
}

/**
 * Tracks real-time QWERTY key coordinates (in local keyboard-grid space) and provides
 * normalized spatial distances for both tap autocorrect and gesture swipe decoding.
 */
@Stable
class KeyboardGeometry {
    private val keyRects = ConcurrentHashMap<Char, KeyRect>()
    @Volatile
    var layoutVersion: Int = 0
        private set

    fun updateKey(char: Char, left: Float, top: Float, right: Float, bottom: Float) {
        val lower = char.lowercaseChar()
        if (lower !in 'a'..'z') return
        if (right <= left || bottom <= top) return
        val prev = keyRects[lower]
        if (prev != null &&
            kotlin.math.abs(prev.left - left) < 1.5f &&
            kotlin.math.abs(prev.top - top) < 1.5f &&
            kotlin.math.abs(prev.right - right) < 1.5f &&
            kotlin.math.abs(prev.bottom - bottom) < 1.5f
        ) {
            return
        }
        keyRects[lower] = KeyRect(lower, left, top, right, bottom)
        layoutVersion++
    }

    fun clear() {
        keyRects.clear()
        layoutVersion++
    }

    fun hasMeasuredLayout(): Boolean = keyRects.size >= 26

    fun getAvgKeyWidth(): Float {
        if (keyRects.isEmpty()) return 1.0f
        var sum = 0f
        var count = 0
        for (rect in keyRects.values) {
            sum += rect.width
            count++
        }
        return if (count > 0) (sum / count).coerceAtLeast(1f) else 1.0f
    }

    fun getAvgKeyHeight(): Float {
        if (keyRects.isEmpty()) return 1.0f
        var sum = 0f
        var count = 0
        for (rect in keyRects.values) {
            sum += rect.height
            count++
        }
        return if (count > 0) (sum / count).coerceAtLeast(1f) else 1.0f
    }

    fun getCenter(char: Char): Point2D? {
        val lower = char.lowercaseChar()
        val measured = keyRects[lower]
        if (measured != null) {
            return Point2D(measured.centerX, measured.centerY)
        }
        return fallbackQwertyCenters[lower]
    }

    fun isPointOnAlphabetKey(x: Float, y: Float): Boolean {
        for (rect in keyRects.values) {
            if (rect.contains(x, y)) return true
        }
        return false
    }

    /**
     * Returns up to [maxCount] keys ordered by distance normalized by average key width.
     */
    fun nearestKeys(
        x: Float,
        y: Float,
        maxCount: Int = 4,
        maxDistFactor: Float = 1.65f
    ): List<Pair<Char, Float>> {
        val avgW = if (keyRects.isNotEmpty()) getAvgKeyWidth() else 1.0f
        val centers: Map<Char, Point2D> = if (keyRects.isNotEmpty()) {
            keyRects.mapValues { Point2D(it.value.centerX, it.value.centerY) }
        } else {
            fallbackQwertyCenters
        }

        val candidates = ArrayList<Pair<Char, Float>>(centers.size)
        for ((ch, pt) in centers) {
            val normDist = hypot(x - pt.x, y - pt.y) / avgW
            if (normDist <= maxDistFactor) {
                candidates.add(ch to normDist)
            }
        }
        candidates.sortBy { it.second }
        return if (candidates.size > maxCount) candidates.subList(0, maxCount) else candidates
    }

    /**
     * Spatial substitution penalty for tap autocorrect:
     * 0.0 for exact match, ~0.55 for adjacent keys, higher for distant keys.
     */
    fun tapSubstitutionCost(typedChar: Char, targetChar: Char): Float {
        val a = typedChar.lowercaseChar()
        val b = targetChar.lowercaseChar()
        if (a == b) return 0f

        val p1 = getCenter(a) ?: return 1.35f
        val p2 = getCenter(b) ?: return 1.35f
        val avgW = if (keyRects.isNotEmpty()) getAvgKeyWidth() else 1.0f
        val normDist = hypot(p1.x - p2.x, p1.y - p2.y) / avgW

        return when {
            normDist <= 1.15f -> 0.50f
            normDist <= 1.65f -> 0.72f
            normDist <= 2.35f -> 1.05f
            else -> 1.45f
        }
    }

    companion object {
        val shared = KeyboardGeometry()

        /**
         * Normalized QWERTY layout in key-width units, used as fallback before layout
         * measurement or in headless unit tests.
         */
        val fallbackQwertyCenters: Map<Char, Point2D> = buildMap {
            val row1 = "qwertyuiop"
            val row2 = "asdfghjkl"
            val row3 = "zxcvbnm"
            row1.forEachIndexed { idx, c -> put(c, Point2D(idx + 0.5f, 0.5f)) }
            row2.forEachIndexed { idx, c -> put(c, Point2D(idx + 1.0f, 1.5f)) }
            row3.forEachIndexed { idx, c -> put(c, Point2D(idx + 2.0f, 2.5f)) }
        }
    }
}
