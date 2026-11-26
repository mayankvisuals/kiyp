package com.kiyp.app

import com.kiyp.app.data.nlp.KeyboardGeometry
import com.kiyp.app.data.nlp.Point2D
import com.kiyp.app.data.nlp.PredictionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NlpAndSwipeTest {

    private lateinit var geometry: KeyboardGeometry

    @Before
    fun setup() {
        geometry = KeyboardGeometry()
        // Populate standard QWERTY centers with 100px x 150px keys
        val row1 = "qwertyuiop"
        val row2 = "asdfghjkl"
        val row3 = "zxcvbnm"
        row1.forEachIndexed { idx, c ->
            val left = idx * 100f
            geometry.updateKey(c, left, 0f, left + 100f, 150f)
        }
        row2.forEachIndexed { idx, c ->
            val left = 50f + idx * 100f
            geometry.updateKey(c, left, 150f, left + 100f, 300f)
        }
        row3.forEachIndexed { idx, c ->
            val left = 150f + idx * 100f
            geometry.updateKey(c, left, 300f, left + 100f, 450f)
        }

        PredictionEngine.loadFromWordList(
            listOf(
                "the", "of", "and", "to", "in", "is", "you", "that", "it", "he",
                "was", "for", "on", "are", "as", "with", "his", "they", "at", "be",
                "this", "have", "from", "or", "one", "had", "by", "word", "but",
                "not", "what", "all", "were", "we", "when", "your", "can", "said",
                "there", "use", "an", "each", "which", "she", "do", "how", "their",
                "hello", "world", "help", "home", "thearchy", "theatric"
            )
        )
    }

    @Test
    fun testFrequencyRankedPrefix() {
        val suggestions = PredictionEngine.getSuggestions("th", limit = 3)
        assertEquals(listOf("the", "that", "they"), suggestions)
    }

    @Test
    fun testSpatialTapAutocorrectTransposition() {
        val suggestions = PredictionEngine.getSmartSuggestions(
            prefix = "teh",
            previousWords = emptyList(),
            geometry = geometry,
            limit = 3
        )
        assertTrue("Expected 'the' in $suggestions", suggestions.contains("the"))
    }

    @Test
    fun testSpatialTapAutocorrectAdjacentKeyTypo() {
        val suggestions = PredictionEngine.getSmartSuggestions(
            prefix = "helko", // 'k' is adjacent to 'l'
            previousWords = emptyList(),
            geometry = geometry,
            limit = 3
        )
        assertTrue("Expected 'hello' in $suggestions", suggestions.contains("hello"))
    }

    @Test
    fun testSwipeDecoderMatchesHello() {
        val pts = buildSwipePath("hello")
        val results = PredictionEngine.getSwipeCandidates(pts, geometry, limit = 3)
        assertTrue("Expected non-empty swipe results", results.isNotEmpty())
        assertEquals("hello", results.first().word)
    }

    @Test
    fun testSwipeDecoderMatchesHinglishWord() {
        val pts = buildSwipePath("bhai")
        val results = PredictionEngine.getSwipeCandidates(pts, geometry, isHinglishContext = true, limit = 3)
        assertTrue("Expected 'bhai' in ${results.map { it.word }}", results.any { it.word == "bhai" })
    }

    private fun buildSwipePath(word: String): List<Point2D> {
        val centers = word.mapNotNull { geometry.getCenter(it) }
        val points = mutableListOf<Point2D>()
        for (i in 0 until centers.size - 1) {
            val a = centers[i]
            val b = centers[i + 1]
            for (step in 0..5) {
                val t = step / 6f
                points.add(Point2D(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        points.add(centers.last())
        return points
    }
}
