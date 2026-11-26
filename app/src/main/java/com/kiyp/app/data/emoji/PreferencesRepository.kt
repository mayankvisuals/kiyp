package com.kiyp.app.data.emoji

import android.content.Context
import android.content.SharedPreferences

class PreferencesRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("emoji_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val MAX_RECENTS = 50
    }

    fun getRecentEmojis(): List<String> {
        val recentStr = prefs.getString(KEY_RECENT_EMOJIS, "") ?: ""
        if (recentStr.isEmpty()) return emptyList()
        return recentStr.split(",").filter { it.isNotEmpty() }
    }

    fun addRecentEmoji(emoji: String) {
        val currentList = getRecentEmojis().toMutableList()
        currentList.remove(emoji)
        currentList.add(0, emoji)
        if (currentList.size > MAX_RECENTS) {
            currentList.subList(MAX_RECENTS, currentList.size).clear()
        }
        prefs.edit().putString(KEY_RECENT_EMOJIS, currentList.joinToString(",")).apply()
    }

    fun getPreferredSkinTone(baseEmojiUnified: String): String? {
        return prefs.getString("skin_tone_$baseEmojiUnified", null)
    }

    fun savePreferredSkinTone(baseEmojiUnified: String, skinToneUnified: String) {
        prefs.edit().putString("skin_tone_$baseEmojiUnified", skinToneUnified).apply()
    }
}
