package com.kiyp.app.data.nlp

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class WordEntry(
    val word: String,
    val freqScore: Float,
    val isHinglish: Boolean
) {
    @Volatile var cachedGeometryRef: Any? = null
    @Volatile var cachedLayoutVersion: Int = -1
    @Volatile var cachedIdealPoints: List<Point2D>? = null
    @Volatile var cachedLocationPath: List<Point2D>? = null
    @Volatile var cachedShapePath: List<Point2D>? = null
}

data class SwipeCandidate(
    val word: String,
    val score: Float,
    val isHinglish: Boolean
)

/**
 * SHARK2-inspired geometric gesture decoder for swipe typing.
 * Combines scale-invariant shape matching, layout-space location matching,
 * start/end/inflection anchor checks, and N-gram language model priors.
 */
object SwipeDecoder {
    private const val SAMPLE_COUNT = 32

    fun decode(
        rawPoints: List<Point2D>,
        geometry: KeyboardGeometry,
        wordBuckets: Map<Int, List<WordEntry>>,
        isHinglishContext: Boolean,
        contextScoreProvider: (String) -> Float = { 0f },
        limit: Int = 4
    ): List<SwipeCandidate> {
        if (rawPoints.size < 2 || wordBuckets.isEmpty()) return emptyList()

        val cleaned = deduplicatePoints(rawPoints, minDist = 2.0f)
        if (cleaned.size < 2) return emptyList()

        val avgKeyW = geometry.getAvgKeyWidth()
        val totalLen = pathLength(cleaned)
        if (totalLen < avgKeyW * 0.45f) return emptyList()

        val startPoint = cleaned.first()
        val endPoint = cleaned.last()

        val startKeys = geometry.nearestKeys(startPoint.x, startPoint.y, maxCount = 4, maxDistFactor = 1.55f)
        val endKeys = geometry.nearestKeys(endPoint.x, endPoint.y, maxCount = 4, maxDistFactor = 1.55f)
        if (startKeys.isEmpty() || endKeys.isEmpty()) return emptyList()

        val userLocationPath = resamplePath(cleaned, SAMPLE_COUNT)
        val userShapePath = normalizeShape(userLocationPath, minScale = avgKeyW)
        val corners = extractCornerPoints(cleaned, avgKeyW)

        val candidates = ArrayList<SwipeCandidate>(64)
        val geomVersion = geometry.layoutVersion

        for ((startChar, startDist) in startKeys) {
            for ((endChar, endDist) in endKeys) {
                val bucketKey = (startChar.code shl 8) or endChar.code
                val bucket = wordBuckets[bucketKey] ?: continue

                val endpointPenalty = (startDist + endDist) * 1.9f

                for (entry in bucket) {
                    val word = entry.word
                    if (word.length < 2) continue

                    val idealPoints: List<Point2D>
                    val idealLocationPath: List<Point2D>
                    val idealShapePath: List<Point2D>

                    if (entry.cachedGeometryRef === geometry &&
                        entry.cachedLayoutVersion == geomVersion &&
                        entry.cachedIdealPoints != null &&
                        entry.cachedLocationPath != null &&
                        entry.cachedShapePath != null
                    ) {
                        idealPoints = entry.cachedIdealPoints!!
                        idealLocationPath = entry.cachedLocationPath!!
                        idealShapePath = entry.cachedShapePath!!
                    } else {
                        val pts = buildIdealWordPoints(word, geometry) ?: continue
                        val loc = resamplePath(pts, SAMPLE_COUNT)
                        val shp = normalizeShape(loc, minScale = avgKeyW)
                        entry.cachedIdealPoints = pts
                        entry.cachedLocationPath = loc
                        entry.cachedShapePath = shp
                        entry.cachedLayoutVersion = geomVersion
                        entry.cachedGeometryRef = geometry
                        idealPoints = pts
                        idealLocationPath = loc
                        idealShapePath = shp
                    }

                    // 1. Location channel distance (normalized by key width)
                    val locationCost = meanPointDistance(userLocationPath, idealLocationPath) / avgKeyW

                    // 2. Shape channel distance (scale & translation invariant)
                    val shapeCost = meanPointDistance(userShapePath, idealShapePath)

                    // Quick reject very poor geometric matches
                    if (locationCost > 2.3f && shapeCost > 0.75f) continue

                    // 3. Inflection/corner coverage check: every sharp turn in user path
                    //    should be reasonably close to at least one letter key in the word.
                    var cornerMissPenalty = 0f
                    if (corners.isNotEmpty()) {
                        for (corner in corners) {
                            var minCornerDist = Float.MAX_VALUE
                            for (kp in idealPoints) {
                                val d = hypot(corner.x - kp.x, corner.y - kp.y) / avgKeyW
                                if (d < minCornerDist) minCornerDist = d
                            }
                            if (minCornerDist > 1.75f) {
                                cornerMissPenalty += (minCornerDist - 1.75f)
                            }
                        }
                    }

                    // 4. Language prior + context + Hinglish boost
                    val contextBoost = contextScoreProvider(word)
                    val hinglishBoost = if (entry.isHinglish && isHinglishContext) 1.4f else 0f

                    val finalScore = entry.freqScore +
                        contextBoost +
                        hinglishBoost -
                        (locationCost * 3.6f) -
                        (shapeCost * 4.5f) -
                        endpointPenalty -
                        (cornerMissPenalty * 2.2f)

                    candidates.add(SwipeCandidate(word, finalScore, entry.isHinglish))
                }
            }
        }

        if (candidates.isEmpty()) return emptyList()
        candidates.sortByDescending { it.score }

        val distinctResults = ArrayList<SwipeCandidate>(limit)
        val seen = HashSet<String>(limit * 2)
        for (c in candidates) {
            if (seen.add(c.word)) {
                distinctResults.add(c)
                if (distinctResults.size >= limit) break
            }
        }
        return distinctResults
    }

    private fun buildIdealWordPoints(word: String, geometry: KeyboardGeometry): List<Point2D>? {
        val pts = ArrayList<Point2D>(word.length)
        var lastChar = '\u0000'
        for (rawChar in word) {
            val ch = rawChar.lowercaseChar()
            if (ch !in 'a'..'z') continue
            if (ch == lastChar) continue
            lastChar = ch
            val center = geometry.getCenter(ch) ?: return null
            pts.add(center)
        }
        if (pts.isEmpty()) return null
        if (pts.size == 1) {
            pts.add(pts[0])
        }
        return pts
    }

    private fun deduplicatePoints(points: List<Point2D>, minDist: Float): List<Point2D> {
        val out = ArrayList<Point2D>(points.size)
        var last = points.first()
        out.add(last)
        for (i in 1 until points.size - 1) {
            val p = points[i]
            if (hypot(p.x - last.x, p.y - last.y) >= minDist) {
                out.add(p)
                last = p
            }
        }
        out.add(points.last())
        return out
    }

    private fun pathLength(points: List<Point2D>): Float {
        var len = 0f
        for (i in 1 until points.size) {
            len += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        return len
    }

    fun resamplePath(points: List<Point2D>, targetCount: Int): List<Point2D> {
        if (points.size == 1) return List(targetCount) { points[0] }
        val totalLen = pathLength(points)
        if (totalLen <= 1e-4f) return List(targetCount) { points[0] }

        val step = totalLen / (targetCount - 1)
        val resampled = ArrayList<Point2D>(targetCount)
        resampled.add(points.first())

        var accumulated = 0f
        var prev = points.first()
        var i = 1
        while (i < points.size && resampled.size < targetCount - 1) {
            val curr = points[i]
            val segLen = hypot(curr.x - prev.x, curr.y - prev.y)
            if (segLen <= 1e-5f) {
                i++
                continue
            }
            if (accumulated + segLen >= step) {
                val t = (step - accumulated) / segLen
                val nx = prev.x + t * (curr.x - prev.x)
                val ny = prev.y + t * (curr.y - prev.y)
                val newPt = Point2D(nx, ny)
                resampled.add(newPt)
                prev = newPt
                accumulated = 0f
            } else {
                accumulated += segLen
                prev = curr
                i++
            }
        }

        while (resampled.size < targetCount) {
            resampled.add(points.last())
        }
        return resampled
    }

    private fun normalizeShape(points: List<Point2D>, minScale: Float): List<Point2D> {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var sumX = 0f
        var sumY = 0f

        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
            sumX += p.x
            sumY += p.y
        }

        val cx = sumX / points.size
        val cy = sumY / points.size
        val scale = max(max(maxX - minX, maxY - minY), minScale * 0.9f)

        return points.map { p ->
            Point2D((p.x - cx) / scale, (p.y - cy) / scale)
        }
    }

    private fun extractCornerPoints(points: List<Point2D>, avgKeyW: Float): List<Point2D> {
        if (points.size < 5) return emptyList()
        val corners = ArrayList<Point2D>()
        val minSeg = avgKeyW * 0.25f

        var i = 2
        while (i < points.size - 2) {
            val a = points[i - 2]
            val b = points[i]
            val c = points[i + 2]

            val v1x = b.x - a.x
            val v1y = b.y - a.y
            val v2x = c.x - b.x
            val v2y = c.y - b.y

            val len1 = hypot(v1x, v1y)
            val len2 = hypot(v2x, v2y)

            if (len1 >= minSeg && len2 >= minSeg) {
                val cosTheta = (v1x * v2x + v1y * v2y) / (len1 * len2)
                if (cosTheta < 0.65f) {
                    corners.add(b)
                    i += 2
                    continue
                }
            }
            i++
        }
        return corners
    }

    private fun meanPointDistance(a: List<Point2D>, b: List<Point2D>): Float {
        val count = min(a.size, b.size)
        if (count == 0) return Float.MAX_VALUE
        var total = 0f
        for (i in 0 until count) {
            total += hypot(a[i].x - b[i].x, a[i].y - b[i].y)
        }
        return total / count
    }
}
