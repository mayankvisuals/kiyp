package com.kiyp.app

import androidx.compose.ui.graphics.Color
import com.google.gson.GsonBuilder
import com.kiyp.app.data.nlp.BackspaceWordSelector
import com.kiyp.app.theme.ColorTypeAdapter
import com.kiyp.app.theme.IndividualKeyStyle
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.ui.KeyAction
import com.kiyp.app.ui.KeyData
import com.kiyp.app.ui.KeyboardLayouts
import org.junit.Assert.assertEquals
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

        val styleJson = """{"isTextVisible":true}"""
        val parsedStyle = gson.fromJson(styleJson, IndividualKeyStyle::class.java)
        assertEquals(1.0f, parsedStyle.effectiveWidthMultiplier(), 0.001f)
    }
}
