package com.kiyp.app.data.clipboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val Context.clipboardDataStore: DataStore<Preferences> by preferencesDataStore(name = "kiyp_clipboard_history")

data class ClipItem(
    val content: String,
    val timestamp: Long
)

object ClipboardRepository {
    private val CLIPBOARD_HISTORY_KEY = stringPreferencesKey("clipboard_history_v2")
    private val OLD_CLIPBOARD_HISTORY_KEY = stringPreferencesKey("clipboard_history")
    private val gson = Gson()
    
    private val _items = MutableStateFlow<List<ClipItem>>(emptyList())
    val items: StateFlow<List<ClipItem>> = _items.asStateFlow()

    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history: StateFlow<List<String>> = _history.asStateFlow()
    
    private lateinit var dataStore: DataStore<Preferences>
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        dataStore = context.applicationContext.clipboardDataStore
        isInitialized = true
        
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.data.map { prefs ->
                val jsonV2 = prefs[CLIPBOARD_HISTORY_KEY]
                if (jsonV2 != null) {
                    try {
                        gson.fromJson(jsonV2, Array<ClipItem>::class.java).toList()
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    val jsonV1 = prefs[OLD_CLIPBOARD_HISTORY_KEY]
                    if (jsonV1 != null) {
                        try {
                            val strings = gson.fromJson(jsonV1, Array<String>::class.java).toList()
                            val now = System.currentTimeMillis()
                            strings.mapIndexed { idx, s -> ClipItem(s, now - (idx * 1000L)) }
                        } catch (e: Exception) {
                            emptyList()
                        }
                    } else {
                        emptyList()
                    }
                }
            }.collect { list ->
                val sorted = list.sortedByDescending { it.timestamp }
                _items.value = sorted
                _history.value = sorted.map { it.content }
            }
        }
    }

    fun addClip(content: String, timestamp: Long = System.currentTimeMillis()) {
        if (!isInitialized || content.isBlank()) return
        
        val current = _items.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.content == content }
        if (existingIndex >= 0) {
            val existing = current[existingIndex]
            if (timestamp > existing.timestamp) {
                current[existingIndex] = ClipItem(content, timestamp)
            }
        } else {
            current.add(ClipItem(content, timestamp))
        }
        
        val sorted = current.sortedByDescending { it.timestamp }.take(12)
        
        _items.value = sorted
        _history.value = sorted.map { it.content }

        CoroutineScope(Dispatchers.IO).launch {
            dataStore.edit { prefs ->
                prefs[CLIPBOARD_HISTORY_KEY] = gson.toJson(sorted.toTypedArray())
            }
        }
    }
    
    fun removeClip(content: String) {
        if (!isInitialized) return
        
        val current = _items.value.toMutableList()
        current.removeAll { it.content == content }
        val sorted = current.sortedByDescending { it.timestamp }
        
        _items.value = sorted
        _history.value = sorted.map { it.content }
        
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.edit { prefs ->
                prefs[CLIPBOARD_HISTORY_KEY] = gson.toJson(sorted.toTypedArray())
            }
        }
    }
    
    fun clearHistory() {
        if (!isInitialized) return
        
        _items.value = emptyList()
        _history.value = emptyList()

        CoroutineScope(Dispatchers.IO).launch {
            dataStore.edit { prefs ->
                prefs[CLIPBOARD_HISTORY_KEY] = gson.toJson(emptyArray<ClipItem>())
            }
        }
    }
}
