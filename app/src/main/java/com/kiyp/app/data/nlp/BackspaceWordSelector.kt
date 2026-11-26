package com.kiyp.app.data.nlp

/**
 * Computes how many trailing characters correspond to [wordCount] words
 * counting backwards from the end of [textBefore], preserving contractions
 * and safely stepping across UTF-16 surrogate pairs (emojis).
 */
object BackspaceWordSelector {

    fun computeBackwardSelectionLength(textBefore: String, wordCount: Int): Int {
        if (textBefore.isEmpty() || wordCount <= 0) return 0

        var idx = textBefore.length
        for (step in 0 until wordCount) {
            if (idx <= 0) break

            // 1. Consume trailing spaces/newlines attached after the word
            while (idx > 0 && textBefore[idx - 1].isWhitespace()) {
                idx--
            }
            if (idx <= 0) break

            val lastChar = textBefore[idx - 1]
            if (isWordChar(lastChar)) {
                // 2a. Consume full alphanumeric word / contraction
                while (idx > 0) {
                    val ch = textBefore[idx - 1]
                    if (isWordChar(ch)) {
                        idx--
                    } else if ((ch == '\'' || ch == '’') && idx >= 2 && isWordChar(textBefore[idx - 2])) {
                        idx--
                    } else {
                        break
                    }
                }
            } else {
                // 2b. Consume contiguous punctuation or single emoji cluster
                if (Character.isLowSurrogate(lastChar) && idx >= 2 && Character.isHighSurrogate(textBefore[idx - 2])) {
                    idx -= 2
                } else {
                    while (idx > 0 && !textBefore[idx - 1].isWhitespace() && !isWordChar(textBefore[idx - 1])) {
                        if (Character.isLowSurrogate(textBefore[idx - 1])) break
                        idx--
                    }
                }
            }
        }

        return (textBefore.length - idx).coerceIn(0, textBefore.length)
    }

    private fun isWordChar(ch: Char): Boolean {
        return ch.isLetterOrDigit() || ch == '_'
    }
}
