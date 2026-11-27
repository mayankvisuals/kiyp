package com.kiyp.app.ui

import androidx.compose.runtime.Immutable

enum class KeyAction {
    INPUT_TEXT,
    BACKSPACE,
    SHIFT,
    ENTER,
    SPACE,
    SWITCH_TO_NUMBERS,
    SWITCH_TO_SYMBOLS,
    SWITCH_TO_ALPHABET,
    SWITCH_TO_EMOJI,
    COMMA,
    PERIOD
}

@Immutable
data class KeyData(
    val text: String = "",
    val hint: String? = null,
    val action: KeyAction = KeyAction.INPUT_TEXT,
    val weight: Float = 1f
) {
    fun styleKey(): String = when (action) {
        KeyAction.SPACE -> "Space"
        KeyAction.BACKSPACE -> "Backspace"
        KeyAction.ENTER -> "Enter"
        KeyAction.SHIFT -> "Shift"
        KeyAction.SWITCH_TO_EMOJI -> "Emoji"
        else -> text
    }
}

object KeyboardLayouts {
    val numberHeaderRow = listOf(
        KeyData("1"), KeyData("2"), KeyData("3"), KeyData("4"), KeyData("5"),
        KeyData("6"), KeyData("7"), KeyData("8"), KeyData("9"), KeyData("0")
    )

    val qwertyRows = listOf(
        listOf(
            KeyData("q", "1"), KeyData("w", "2"), KeyData("e", "3"), KeyData("r", "4"), KeyData("t", "5"),
            KeyData("y", "6"), KeyData("u", "7"), KeyData("i", "8"), KeyData("o", "9"), KeyData("p", "0")
        ),
        listOf(
            KeyData("a"), KeyData("s"), KeyData("d"), KeyData("f"), KeyData("g"),
            KeyData("h"), KeyData("j"), KeyData("k"), KeyData("l")
        ),
        listOf(
            KeyData(action = KeyAction.SHIFT, weight = 1.5f),
            KeyData("z"), KeyData("x"), KeyData("c"), KeyData("v"),
            KeyData("b"), KeyData("n"), KeyData("m"),
            KeyData(action = KeyAction.BACKSPACE, weight = 1.5f)
        ),
        listOf(
            KeyData("?123", action = KeyAction.SWITCH_TO_NUMBERS, weight = 1.5f),
            KeyData(",", action = KeyAction.COMMA),
            KeyData("😀", action = KeyAction.SWITCH_TO_EMOJI),
            KeyData("Space", action = KeyAction.SPACE, weight = 4f),
            KeyData(".", action = KeyAction.PERIOD),
            KeyData("Enter", action = KeyAction.ENTER, weight = 1.5f)
        )
    )

    val numberRows = listOf(
        listOf(
            KeyData("1"), KeyData("2"), KeyData("3"), KeyData("4"), KeyData("5"),
            KeyData("6"), KeyData("7"), KeyData("8"), KeyData("9"), KeyData("0")
        ),
        listOf(
            KeyData("@"), KeyData("#"), KeyData("$"), KeyData("_"), KeyData("&"),
            KeyData("-"), KeyData("+"), KeyData("("), KeyData(")"), KeyData("/")
        ),
        listOf(
            KeyData("=\\<", action = KeyAction.SWITCH_TO_SYMBOLS, weight = 1.5f),
            KeyData("*"), KeyData("\""), KeyData("'"), KeyData(":"),
            KeyData(";"), KeyData("!"), KeyData("?"),
            KeyData(action = KeyAction.BACKSPACE, weight = 1.5f)
        ),
        listOf(
            KeyData("ABC", action = KeyAction.SWITCH_TO_ALPHABET, weight = 1.5f),
            KeyData(",", action = KeyAction.COMMA),
            KeyData("😀", action = KeyAction.SWITCH_TO_EMOJI),
            KeyData("Space", action = KeyAction.SPACE, weight = 4f),
            KeyData(".", action = KeyAction.PERIOD),
            KeyData("Enter", action = KeyAction.ENTER, weight = 1.5f)
        )
    )

    val symbolRows = listOf(
        listOf(
            KeyData("~"), KeyData("`"), KeyData("|"), KeyData("•"), KeyData("√"),
            KeyData("π"), KeyData("÷"), KeyData("×"), KeyData("¶"), KeyData("∆")
        ),
        listOf(
            KeyData("£"), KeyData("¢"), KeyData("€"), KeyData("¥"), KeyData("^"),
            KeyData("°"), KeyData("="), KeyData("{"), KeyData("}"), KeyData("\\")
        ),
        listOf(
            KeyData("?123", action = KeyAction.SWITCH_TO_NUMBERS, weight = 1.5f),
            KeyData("%"), KeyData("©"), KeyData("®"), KeyData("™"),
            KeyData("✓"), KeyData("["), KeyData("]"), KeyData("<"), KeyData(">"),
            KeyData(action = KeyAction.BACKSPACE, weight = 1.5f)
        ),
        listOf(
            KeyData("ABC", action = KeyAction.SWITCH_TO_ALPHABET, weight = 1.5f),
            KeyData(",", action = KeyAction.COMMA),
            KeyData("😀", action = KeyAction.SWITCH_TO_EMOJI),
            KeyData("Space", action = KeyAction.SPACE, weight = 4f),
            KeyData(".", action = KeyAction.PERIOD),
            KeyData("Enter", action = KeyAction.ENTER, weight = 1.5f)
        )
    )

    fun computeAdaptiveRowWeights(
        rowKeys: List<KeyData>,
        theme: com.kiyp.app.theme.KiypTheme,
        isAlphabetZxcvRow: Boolean
    ): FloatArray {
        val weights = FloatArray(rowKeys.size)
        if (!isAlphabetZxcvRow) {
            for (i in rowKeys.indices) {
                val key = rowKeys[i]
                val mult = theme.styleFor(key)?.effectiveWidthMultiplier() ?: 1.0f
                weights[i] = (key.weight * mult).coerceAtLeast(0.45f)
            }
            return weights
        }

        val letterScale = theme.effectiveZxcvKeyWidthScale()
        var letterWeightSum = 0f
        var superMultSum = 0f
        for (i in rowKeys.indices) {
            val key = rowKeys[i]
            val mult = theme.styleFor(key)?.effectiveWidthMultiplier() ?: 1.0f
            if (key.action == KeyAction.INPUT_TEXT) {
                val w = (key.weight * letterScale * mult).coerceAtLeast(0.45f)
                weights[i] = w
                letterWeightSum += w
            } else {
                superMultSum += mult
            }
        }

        val remainingSuperBudget = (10.0f - letterWeightSum).coerceAtLeast(1.4f)
        val safeSuperSum = if (superMultSum > 0f) superMultSum else 1f
        for (i in rowKeys.indices) {
            val key = rowKeys[i]
            if (key.action != KeyAction.INPUT_TEXT) {
                val mult = theme.styleFor(key)?.effectiveWidthMultiplier() ?: 1.0f
                weights[i] = (remainingSuperBudget * (mult / safeSuperSum)).coerceAtLeast(0.70f)
            }
        }
        return weights
    }
}
