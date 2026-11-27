package com.kiyp.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.google.gson.GsonBuilder
import com.kiyp.app.data.nlp.BackspaceWordSelector
import com.kiyp.app.data.nlp.PredictionEngine
import com.kiyp.app.theme.ColorTypeAdapter
import com.kiyp.app.theme.IndividualKeyStyle
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.ui.KeyAction
import com.kiyp.app.ui.KeyData
import com.kiyp.app.ui.KeyHitTarget
import com.kiyp.app.ui.KeyboardHitTester
import com.kiyp.app.ui.KeyboardLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutAndGesturesTest {

    @Test
    fun testBackwardWordSelectionLength() {
        val text = "hello world bhai"
        assertEquals(4, BackspaceWordSelector.computeBackwardSelectionLength(text, 1))
        assertEquals(10, BackspaceWordSelector.computeBackwardSelectionLength(text, 2))
        assertEquals(16, BackspaceWordSelector.computeBackwardSelectionLength(text, 3))
        assertEquals(16, BackspaceWordSelector.computeBackwardSelectionLength(text, 10))
        assertEquals(0, BackspaceWordSelector.computeBackwardSelectionLength(text, 0))
    }

    @Test
    fun testBackwardWordSelectionWithSpacesAndContraction() {
        val text = "I don't know  "
        // 1 word back consumes trailing spaces + "know"
        assertEquals(6, BackspaceWordSelector.computeBackwardSelectionLength(text, 1))
        // 2 words back consumes "don't know  "
        assertEquals(12, BackspaceWordSelector.computeBackwardSelectionLength(text, 2))
    }

    @Test
    fun testAdaptiveSuperkeyWeightsExpandWhenZxcvNarrowed() {
        val zxcvRow = KeyboardLayouts.qwertyRows[2]
        val defaultWeights = KeyboardLayouts.computeAdaptiveRowWeights(zxcvRow, KiypTheme.Light, isAlphabetZxcvRow = true)
        assertEquals(1.5f, defaultWeights.first(), 0.01f) // Shift default
        assertEquals(1.5f, defaultWeights.last(), 0.01f)  // Backspace default

        val narrowedTheme = KiypTheme.Light.copy(zxcvKeyWidthScale = 0.75f)
        val narrowedWeights = KeyboardLayouts.computeAdaptiveRowWeights(zxcvRow, narrowedTheme, isAlphabetZxcvRow = true)
        // 7 * 0.75 = 5.25 -> remaining = 4.75 -> Shift & Backspace get 2.375 each
        assertEquals(2.375f, narrowedWeights.first(), 0.01f)
        assertEquals(2.375f, narrowedWeights.last(), 0.01f)
        assertEquals(0.75f, narrowedWeights[1], 0.01f)

        val widenedTheme = KiypTheme.Light.copy(zxcvKeyWidthScale = 1.15f)
        val widenedWeights = KeyboardLayouts.computeAdaptiveRowWeights(zxcvRow, widenedTheme, isAlphabetZxcvRow = true)
        // 7 * 1.15 = 8.05 -> remaining = 1.95 -> Shift & Backspace compact to 0.975 each
        assertEquals(0.975f, widenedWeights.first(), 0.01f)
        assertEquals(0.975f, widenedWeights.last(), 0.01f)
    }

    @Test
    fun testCanonicalStyleKeys() {
        assertEquals("Shift", KeyData(action = KeyAction.SHIFT, weight = 1.5f).styleKey())
        assertEquals("Backspace", KeyData(action = KeyAction.BACKSPACE, weight = 1.5f).styleKey())
        assertEquals("Space", KeyData("Space", action = KeyAction.SPACE, weight = 4f).styleKey())
        assertEquals("Enter", KeyData("Enter", action = KeyAction.ENTER, weight = 1.5f).styleKey())
        assertEquals("a", KeyData("a").styleKey())
    }

    @Test
    fun testLegacyThemeJsonDeserializesSafeDefaults() {
        val legacyJson = """{"themeId":"old","themeName":"Old Theme"}"""
        val gson = GsonBuilder()
            .registerTypeAdapter(Color::class.java, ColorTypeAdapter())
            .create()
        val parsed = gson.fromJson(legacyJson, KiypTheme::class.java)
        assertEquals(1.0f, parsed.effectiveQwertyRowWidth(), 0.001f)
        assertEquals(1.0f, parsed.effectiveAsdfRowWidth(), 0.001f)
        assertEquals(1.0f, parsed.effectiveZxcvKeyWidthScale(), 0.001f)
        assertEquals(1.0f, parsed.effectiveBottomRowWidth(), 0.001f)
        assertFalse(parsed.isAutoCorrectionEnabled())
        assertFalse(KiypTheme.Light.isAutoCorrectionEnabled())

        val styleJson = """{"isTextVisible":true}"""
        val parsedStyle = gson.fromJson(styleJson, IndividualKeyStyle::class.java)
        assertEquals(1.0f, parsedStyle.effectiveWidthMultiplier(), 0.001f)
    }

    @Test
    fun testDeadZoneNearestKeyHitSnapping() {
        val keyQ = KeyData("q")
        val keyW = KeyData("w")
        val tQ = KeyHitTarget(keyQ, KeyboardHitTester.keyToken(keyQ), Rect(0f, 0f, 95f, 120f), Rect(0f, 0f, 95f, 120f))
        val tW = KeyHitTarget(keyW, KeyboardHitTester.keyToken(keyW), Rect(105f, 0f, 200f, 120f), Rect(105f, 0f, 200f, 120f))
        val targets = listOf(tQ, tW)

        // Exact hit inside Q
        assertEquals("q", KeyboardHitTester.findHitTarget(50f, 60f, targets, 30f)?.keyData?.text)
        // Tap inside gap closer to W (x=102 is 7px from Q, 3px from W)
        assertEquals("w", KeyboardHitTester.findHitTarget(102f, 60f, targets, 30f)?.keyData?.text)
        // Way outside snap range
        assertNull(KeyboardHitTester.findHitTarget(500f, 60f, targets, 30f))
    }

    @Test
    fun testTwoThumbRolloverEligibility() {
        assertTrue(KeyboardHitTester.canEarlyCommitOnRollover(KeyAction.INPUT_TEXT, KeyAction.INPUT_TEXT))
        assertTrue(KeyboardHitTester.canEarlyCommitOnRollover(KeyAction.SPACE, KeyAction.INPUT_TEXT))
        assertFalse(KeyboardHitTester.canEarlyCommitOnRollover(KeyAction.SHIFT, KeyAction.INPUT_TEXT))
        assertFalse(KeyboardHitTester.canEarlyCommitOnRollover(KeyAction.BACKSPACE, KeyAction.INPUT_TEXT))
        assertFalse(KeyboardHitTester.canEarlyCommitOnRollover(KeyAction.INPUT_TEXT, KeyAction.SHIFT))
    }

    @Test
    fun testSwipeDisambiguationPreventsTapCancel() {
        val keyQ = KeyData("q")
        val keyW = KeyData("w")
        val tQ = KeyHitTarget(keyQ, KeyboardHitTester.keyToken(keyQ), Rect(0f, 0f, 100f, 120f), Rect(0f, 0f, 100f, 120f))
        val tW = KeyHitTarget(keyW, KeyboardHitTester.keyToken(keyW), Rect(100f, 0f, 200f, 120f), Rect(100f, 0f, 200f, 120f))

        // Fast thumb slide staying inside same key below 2.4x slop must NOT hijack tap as swipe
        assertFalse(KeyboardHitTester.shouldActivateSwipe(tQ, tQ, 18f, 10f, 1))
        // Two thumbs down at once disables swipe immediately
        assertFalse(KeyboardHitTester.shouldActivateSwipe(tQ, tW, 30f, 10f, 2))
        // Crossing into neighbor key past 1.45x slop starts swipe cleanly
        assertTrue(KeyboardHitTester.shouldActivateSwipe(tQ, tW, 16f, 10f, 1))
    }

    @Test
    fun testSpacebarAutoCorrection() {
        PredictionEngine.loadFromWordList(listOf("the", "hello", "world", "that", "there"))
        assertEquals("the", PredictionEngine.findAutoCorrection("teh"))
        assertEquals("The", PredictionEngine.findAutoCorrection("Teh"))
        assertNull(PredictionEngine.findAutoCorrection("the"))
        assertNull(PredictionEngine.findAutoCorrection("TEH"))
        assertNotNull(PredictionEngine.findAutoCorrection("helo"))
    }

    @Test
    fun testLayoutSwitchRetainsSharedControlsAndAllNewLayoutKeysRemainHittable() {
        fun buildTargetsFor(rows: List<List<KeyData>>): LinkedHashMap<String, KeyHitTarget> {
            val map = LinkedHashMap<String, KeyHitTarget>()
            rows.forEachIndexed { rIdx, row ->
                val y1 = rIdx * 100f
                val y2 = y1 + 96f
                val keyW = 1000f / row.size
                row.forEachIndexed { cIdx, key ->
                    val token = KeyboardHitTester.keyToken(key)
                    val rect = Rect(cIdx * keyW, y1, (cIdx + 1) * keyW - 4f, y2)
                    map[token] = KeyHitTarget(key, token, rect, rect)
                }
            }
            return map
        }

        // Simulate ALPHABET -> NUMBERS transition keeping shared bottom-row targets
        val alphaMap = buildTargetsFor(KeyboardLayouts.qwertyRows)
        val numTokens = KeyboardLayouts.numberRows.flatten().mapTo(HashSet()) { KeyboardHitTester.keyToken(it) }
        alphaMap.keys.retainAll(numTokens)
        // Shared keys (Space, Backspace, Enter, comma, emoji, period) survive retainAll
        assertTrue(alphaMap.containsKey(KeyboardHitTester.keyToken(KeyData("Space", action = KeyAction.SPACE, weight = 4f))))
        assertTrue(alphaMap.containsKey(KeyboardHitTester.keyToken(KeyData(action = KeyAction.BACKSPACE, weight = 1.5f))))
        assertTrue(alphaMap.containsKey(KeyboardHitTester.keyToken(KeyData("Enter", action = KeyAction.ENTER, weight = 1.5f))))

        // After NUMBERS keys register, every key in NUMBERS is hittable
        val numMap = buildTargetsFor(KeyboardLayouts.numberRows)
        val numList = numMap.values.toList()
        for (target in numList) {
            val cx = (target.gridRect.left + target.gridRect.right) * 0.5f
            val cy = (target.gridRect.top + target.gridRect.bottom) * 0.5f
            val hit = KeyboardHitTester.findHitTarget(cx, cy, numList, 30f)
            assertEquals(target.token, hit?.token)
        }
    }
}
