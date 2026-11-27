package com.kiyp.app.data.emoji

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

object EmojiRepository {
    private val loadMutex = Mutex()
    var allEmojis: List<EmojiItem> = emptyList()
        private set
    
    var categories: List<Pair<String, List<EmojiItem>>> = emptyList()
        private set
        
    private val searchIndex = mutableMapOf<String, MutableList<EmojiItem>>()
    private val stringMap = mutableMapOf<String, EmojiItem>()
    private val _isLoadedState = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isLoadedState: kotlinx.coroutines.flow.StateFlow<Boolean> = _isLoadedState

    var isLoaded: Boolean
        get() = _isLoadedState.value
        private set(value) { _isLoadedState.value = value }

    @Volatile
    var precomputedGridItems: List<com.kiyp.app.ui.EmojiGridItem> = emptyList()
        private set

    @Volatile
    var precomputedItemToTab: IntArray = IntArray(0)
        private set

    @Volatile
    var precomputedTabNames: List<String> = emptyList()
        private set

    suspend fun loadEmojis(context: Context) = withContext(Dispatchers.IO) {
        if (_isLoadedState.value) return@withContext
        loadMutex.withLock {
            if (_isLoadedState.value) return@withContext
            try {
                val inputStream = context.assets.open("emoji.json")
                val reader = InputStreamReader(inputStream)
                // Use concrete Array class instead of TypeToken so R8 Full Mode never loses type info
                allEmojis = Gson().fromJson(reader, Array<EmojiItem>::class.java)?.toList() ?: emptyList()
                reader.close()
            
            // Organize into categories
            val grouped = allEmojis.groupBy { it.category ?: "Other" }
            
            // Define custom order as seen in emoji.json (or similar)
            val categoryOrder = listOf(
                "Smileys & Emotion", "People & Body", "Component", 
                "Animals & Nature", "Food & Drink", "Travel & Places", 
                "Activities", "Objects", "Symbols", "Flags"
            )
            
            val orderedCategories = mutableListOf<Pair<String, List<EmojiItem>>>()
            for (cat in categoryOrder) {
                grouped[cat]?.let { list ->
                    // Filter out components from main view if they are just skin tones
                    if (cat != "Component") {
                        orderedCategories.add(Pair(cat, list.sortedBy { it.sortOrder }))
                    }
                }
            }
            // Add any remaining categories
            grouped.keys.filter { it !in categoryOrder && it != "Component" }.forEach { cat ->
                grouped[cat]?.let { list ->
                    orderedCategories.add(Pair(cat, list.sortedBy { it.sortOrder }))
                }
            }
            categories = orderedCategories

            // Build search index and string map (and warm cachedEmojiString off UI thread)
            allEmojis.forEach { emoji ->
                val emojiStr = emoji.getEmojiString()
                if (emojiStr.isNotEmpty()) {
                    stringMap[emojiStr] = emoji
                }
                
                val keywords = mutableListOf<String>()
                emoji.name?.let { keywords.addAll(it.lowercase().split(" ")) }
                emoji.shortName?.let { keywords.addAll(it.lowercase().split("_", "-")) }
                emoji.shortNames?.forEach { sn ->
                    keywords.addAll(sn.lowercase().split("_", "-"))
                }
                
                keywords.forEach { keyword ->
                    if (keyword.isNotEmpty()) {
                        searchIndex.getOrPut(keyword) { mutableListOf() }.add(emoji)
                    }
                }
            }

            // Precompute flattened grid items for zero-jank EmojiPanel opening
            val flatItems = ArrayList<com.kiyp.app.ui.EmojiGridItem>(allEmojis.size + orderedCategories.size)
            val tabMapping = ArrayList<Int>(allEmojis.size + orderedCategories.size)
            val tabNames = ArrayList<String>(orderedCategories.size)
            orderedCategories.forEachIndexed { idx, pair ->
                tabNames.add(pair.first)
                flatItems.add(com.kiyp.app.ui.EmojiGridItem.Header(pair.first, idx))
                tabMapping.add(idx)
                pair.second.forEach { emojiItem ->
                    val emojiStr = emojiItem.getEmojiString()
                    if (emojiStr.isNotEmpty()) {
                        flatItems.add(com.kiyp.app.ui.EmojiGridItem.Emoji(emojiStr))
                        tabMapping.add(idx)
                    }
                }
            }
                precomputedGridItems = flatItems
                precomputedItemToTab = tabMapping.toIntArray()
                precomputedTabNames = tabNames

                isLoaded = true
                Log.d("EmojiRepository", "Loaded ${allEmojis.size} emojis successfully.")
            } catch (e: Exception) {
                Log.e("EmojiRepository", "Error loading emojis", e)
            }
        }
    }

    fun getExactKeywordEmojis(query: String): List<EmojiItem> {
        if (query.isBlank()) return emptyList()
        return searchIndex[query.lowercase()] ?: emptyList()
    }

    fun searchEmojis(query: String, maxResults: Int = Int.MAX_VALUE): List<EmojiItem> {
        if (query.isBlank()) return emptyList()
        val lowerQuery = query.lowercase()
        val results = LinkedHashSet<EmojiItem>()
        for ((keyword, list) in searchIndex) {
            if (keyword.startsWith(lowerQuery)) {
                results.addAll(list)
                if (results.size >= maxResults * 2) break
            }
        }
        return results.sortedBy { it.sortOrder }.take(maxResults)
    }

    fun getEmojiByString(str: String): EmojiItem? {
        return stringMap[str]
    }
}
