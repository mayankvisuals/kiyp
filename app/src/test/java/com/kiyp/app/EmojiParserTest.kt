package com.kiyp.app

import com.google.gson.Gson
import com.kiyp.app.data.emoji.EmojiItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class EmojiParserTest {
    
    @Test
    fun testParseSimpleEmoji() {
        val unified = "1F600" // Grinning Face
        val parsed = EmojiItem.parseUnified(unified)
        assertEquals("😀", parsed)
    }

    @Test
    fun testParseZWJSequence() {
        val unified = "1F468-200D-1F469-200D-1F467" // Family: Man, Woman, Girl
        val parsed = EmojiItem.parseUnified(unified)
        // Ensure it doesn't crash and returns a non-empty string
        assertNotEquals("", parsed)
        assertEquals(String(Character.toChars(0x1F468)) + 
                     String(Character.toChars(0x200D)) + 
                     String(Character.toChars(0x1F469)) + 
                     String(Character.toChars(0x200D)) + 
                     String(Character.toChars(0x1F467)), parsed)
    }

    @Test
    fun testParseSkinToneModifier() {
        val unified = "1F44B-1F3FC" // Waving Hand: Medium-Light Skin Tone
        val parsed = EmojiItem.parseUnified(unified)
        assertNotEquals("", parsed)
        assertEquals(String(Character.toChars(0x1F44B)) + 
                     String(Character.toChars(0x1F3FC)), parsed)
    }

    @Test
    fun testParseFlagSequence() {
        val unified = "1F1FA-1F1F8" // US Flag
        val parsed = EmojiItem.parseUnified(unified)
        assertNotEquals("", parsed)
        assertEquals(String(Character.toChars(0x1F1FA)) + 
                     String(Character.toChars(0x1F1F8)), parsed)
    }

    @Test
    fun testDeserializeEmojiArrayWithoutTypeToken() {
        val sampleJson = """
            [
              {
                "name": "GRINNING FACE",
                "unified": "1F600",
                "short_name": "grinning",
                "short_names": ["grinning"],
                "category": "Smileys & Emotion",
                "subcategory": "face-smiling",
                "sort_order": 1
              }
            ]
        """.trimIndent()
        val parsed = Gson().fromJson(sampleJson, Array<EmojiItem>::class.java)?.toList() ?: emptyList()
        assertEquals(1, parsed.size)
        assertEquals("😀", parsed.first().getEmojiString())
        assertEquals("Smileys & Emotion", parsed.first().category)
    }
}
