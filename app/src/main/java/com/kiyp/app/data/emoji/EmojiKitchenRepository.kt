package com.kiyp.app.data.emoji

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

object EmojiKitchenRepository {
    private val loadMutex = Mutex()
    var combinations: Map<String, Map<String, String>> = emptyMap()
        private set

    @Volatile
    private var indexedCombinations: Map<String, List<String>> = emptyMap()

    @Volatile
    var isLoaded = false
        private set

    suspend fun loadKitchenMap(context: Context) = withContext(Dispatchers.IO) {
        if (isLoaded) return@withContext
        loadMutex.withLock {
            if (isLoaded) return@withContext
            try {
            val inputStream = context.assets.open("emoji_kitchen_map.json")
            val reader = InputStreamReader(inputStream)
            val type = object : TypeToken<Map<String, Map<String, String>>>() {}.type
            val loaded: Map<String, Map<String, String>> = Gson().fromJson(reader, type) ?: emptyMap()
            reader.close()

            // Pre-index all combinations by normalized emoji hex for O(1) lookup on tap
            val index = HashMap<String, LinkedHashSet<String>>(loaded.size * 2)
            for ((leftKey, rightsMap) in loaded) {
                val normLeft = leftKey.replace("-fe0f", "")
                val leftSet = index.getOrPut(normLeft) { LinkedHashSet() }
                for ((rightKey, fullUrl) in rightsMap) {
                    leftSet.add(fullUrl)
                    val normRight = rightKey.replace("-fe0f", "")
                    index.getOrPut(normRight) { LinkedHashSet() }.add(fullUrl)
                }
            }

            combinations = loaded
            indexedCombinations = index.mapValues { it.value.toList() }
                isLoaded = true
                Log.d("EmojiKitchenRepository", "Loaded ${combinations.size} emojis with combinations.")
            } catch (e: Exception) {
                Log.e("EmojiKitchenRepository", "Error loading emoji kitchen map", e)
            }
        }
    }

    fun getSupportedCombinations(unified: String): List<String> {
        val stripped = unified.replace("-fe0f", "")
        return indexedCombinations[stripped] ?: emptyList()
    }
}
