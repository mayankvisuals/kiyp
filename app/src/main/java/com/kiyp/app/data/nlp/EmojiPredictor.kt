package com.kiyp.app.data.nlp

import com.kiyp.app.data.emoji.EmojiRepository

object EmojiPredictor {
    private val customAliases = mapOf(
        "water" to listOf("💦", "🌊", "💧", "🚰", "🧊"),
        "cry" to listOf("😭", "😢", "😿", "🥺"),
        "happy" to listOf("😀", "😃", "😄", "😁", "😊", "🥳"),
        "sad" to listOf("😞", "😔", "😟", "😕", "🙁", "☹️", "😣", "😖", "😫", "😩"),
        "love" to listOf("❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜", "🤎", "🖤", "🩶", "🤍", "💘", "💝", "💖", "💗", "💓", "💞", "💕", "💟", "❣️", "💔", "❤️‍🔥", "❤️‍🩹", "😍", "🥰", "😘"),
        "fire" to listOf("🔥", "🚒", "🧯", "🧨", "💥"),
        "cool" to listOf("😎", "🆒", "🥶", "🧊"),
        "yes" to listOf("👍", "✅", "✔️", "☑️", "🆗", "🙆‍♂️", "🙆‍♀️", "👌"),
        "no" to listOf("👎", "❌", "✖️", "🚫", "🙅‍♂️", "🙅‍♀️", "🛑"),
        "laugh" to listOf("😂", "🤣", "😹"),
        "wow" to listOf("😮", "😲", "😯", "🫢", "🤯"),
        "sleep" to listOf("😴", "😪", "🛌", "💤")
    )

    fun predictEmoji(word: String): List<String> {
        val w = word.lowercase().trim()
        if (w.length < 2) return emptyList()

        customAliases[w]?.let { return it }

        // O(1) exact keyword lookup from pre-indexed EmojiRepository
        val exactMatches = EmojiRepository.getExactKeywordEmojis(w)
        if (exactMatches.isNotEmpty()) {
            return exactMatches.take(8).map { it.getEmojiString() }.filter { it.isNotEmpty() }
        }

        // Prefix match only for 4+ char words, capped for O(1)-like latency
        if (w.length >= 4) {
            val prefixMatches = EmojiRepository.searchEmojis(w, maxResults = 8)
            if (prefixMatches.isNotEmpty()) {
                return prefixMatches.map { it.getEmojiString() }.filter { it.isNotEmpty() }
            }
        }

        return emptyList()
    }
}
