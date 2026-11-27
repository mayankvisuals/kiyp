package com.kiyp.app.ui

import androidx.compose.runtime.Immutable

enum class ShiftState {
    LOWER, UPPER, CAPS_LOCK
}

enum class LayoutType {
    ALPHABET, NUMBERS, SYMBOLS
}

enum class InputMode {
    TEXT, EMOJI, STICKER, TRANSLATE, CLIPBOARD, RESIZE
}

@Immutable
data class KeyboardState(
    val shiftState: ShiftState = ShiftState.LOWER,
    val layoutType: LayoutType = LayoutType.ALPHABET,
    val inputMode: InputMode = InputMode.TEXT,
    val selectedFusionEmojis: List<String> = emptyList(),
    val currentWordPrefix: String = "",
    val suggestions: List<String> = listOf("I", "The", "We"),
    val translatorText: String = "",
    val sourceLanguage: String = "English",
    val targetLanguage: String = "Spanish"
)
