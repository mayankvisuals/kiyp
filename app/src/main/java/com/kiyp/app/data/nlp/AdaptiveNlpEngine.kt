package com.kiyp.app.data.nlp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.ln

object AdaptiveNlpEngine {
    private var inMemoryBigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
    private var inMemoryTrigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
    private var dbHelper: NlpDatabaseHelper? = null
    @Volatile
    private var isInitialized = false

    private val pendingBigrams = CopyOnWriteArrayList<Pair<String, String>>()
    private val pendingTrigrams = CopyOnWriteArrayList<Triple<String, String, String>>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var saveJob: Job? = null

    private val hinglishWordsSet: Set<String> by lazy {
        HinglishDictionary.commonWords
            .flatMap { it.lowercase().split(" ") }
            .filter { it.isNotBlank() }
            .toHashSet()
    }

    fun init(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        dbHelper = NlpDatabaseHelper(appContext)
        isInitialized = true

        scope.launch {
            val loadedBigrams = dbHelper?.loadAllTopBigrams(20000)
            if (loadedBigrams != null) {
                val concurrentMap = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
                for ((w1, innerMap) in loadedBigrams) {
                    concurrentMap[w1] = ConcurrentHashMap(innerMap)
                }
                inMemoryBigrams = concurrentMap
            }

            val loadedTrigrams = dbHelper?.loadAllTopTrigrams(20000)
            if (loadedTrigrams != null) {
                val concurrentTrigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
                for ((k, innerMap) in loadedTrigrams) {
                    concurrentTrigrams[k] = ConcurrentHashMap(innerMap)
                }
                inMemoryTrigrams = concurrentTrigrams
            }

            migrateLegacyPrefs(appContext)
        }
    }

    fun reload(context: Context) {
        isInitialized = false
        init(context)
    }

    fun getBigramCount(): Int {
        return dbHelper?.getBigramCount() ?: 0
    }

    private fun migrateLegacyPrefs(context: Context) {
        try {
            val prefs = context.getSharedPreferences("kiyp_adaptive_nlp", Context.MODE_PRIVATE)
            val json = prefs.getString("bigrams_data", null)
            if (json != null) {
                val type = object : TypeToken<MutableMap<String, MutableMap<String, Int>>>() {}.type
                val legacyMap: Map<String, Map<String, Int>>? = Gson().fromJson(json, type)
                if (!legacyMap.isNullOrEmpty()) {
                    val migrateList = mutableListOf<Pair<String, String>>()
                    for ((w1, nextMap) in legacyMap) {
                        for ((w2, count) in nextMap) {
                            repeat(count.coerceAtMost(10)) {
                                migrateList.add(w1 to w2)
                            }
                        }
                    }
                    if (migrateList.isNotEmpty()) {
                        dbHelper?.insertOrUpdateBatch(migrateList)
                    }
                }
                prefs.edit().clear().apply()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun learn(previousWord: String, currentWord: String) {
        if (!isInitialized) return
        val prev = previousWord.lowercase().trim()
        val curr = currentWord.lowercase().trim()
        if (prev.isEmpty() || curr.isEmpty()) return

        val nextMap = inMemoryBigrams.getOrPut(prev) { ConcurrentHashMap() }
        nextMap[curr] = (nextMap[curr] ?: 0) + 1

        pendingBigrams.add(prev to curr)
        scheduleDebouncedSave()
    }

    /**
     * Learns both bigram (w_{t-1}, w_t) and trigram (w_{t-2}, w_{t-1}, w_t) from recent words.
     */
    fun learnSequence(words: List<String>) {
        if (!isInitialized || words.size < 2) return
        val wPrev = words[words.size - 2].lowercase().trim()
        val wCurr = words[words.size - 1].lowercase().trim()
        if (wPrev.isEmpty() || wCurr.isEmpty()) return

        val nextMap = inMemoryBigrams.getOrPut(wPrev) { ConcurrentHashMap() }
        nextMap[wCurr] = (nextMap[wCurr] ?: 0) + 1
        pendingBigrams.add(wPrev to wCurr)

        if (words.size >= 3) {
            val wPrev2 = words[words.size - 3].lowercase().trim()
            if (wPrev2.isNotEmpty()) {
                val triKey = "$wPrev2\u0000$wPrev"
                val triMap = inMemoryTrigrams.getOrPut(triKey) { ConcurrentHashMap() }
                triMap[wCurr] = (triMap[wCurr] ?: 0) + 1
                pendingTrigrams.add(Triple(wPrev2, wPrev, wCurr))
            }
        }

        scheduleDebouncedSave()
    }

    private fun scheduleDebouncedSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(2000)
            flushPendingToDb()
        }
    }

    private fun flushPendingToDb() {
        if (pendingBigrams.isNotEmpty()) {
            val toSave = ArrayList(pendingBigrams)
            pendingBigrams.removeAll(toSave)
            dbHelper?.insertOrUpdateBatch(toSave)
        }
        if (pendingTrigrams.isNotEmpty()) {
            val toSaveTri = ArrayList(pendingTrigrams)
            pendingTrigrams.removeAll(toSaveTri)
            dbHelper?.insertOrUpdateTrigramBatch(toSaveTri)
        }
    }

    fun predictNext(previousWord: String, limit: Int = 3): List<String> {
        return predictNext(listOf(previousWord), limit)
    }

    /**
     * Katz-backoff prediction: prioritizes trigram (w_{t-2}, w_{t-1}) matches,
     * then backs off to bigram (w_{t-1}) matches.
     */
    fun predictNext(previousWords: List<String>, limit: Int = 3): List<String> {
        if (!isInitialized || previousWords.isEmpty()) return emptyList()
        val clampedLimit = limit.coerceIn(1, 30)
        val results = LinkedHashSet<String>(clampedLimit)

        val prev1 = previousWords.last().lowercase().trim()
        if (prev1.isEmpty()) return emptyList()

        // 1. Trigram lookup if >= 2 previous words exist
        if (previousWords.size >= 2) {
            val prev2 = previousWords[previousWords.size - 2].lowercase().trim()
            if (prev2.isNotEmpty()) {
                val triKey = "$prev2\u0000$prev1"
                val triMem = inMemoryTrigrams[triKey]
                if (triMem != null && triMem.isNotEmpty()) {
                    triMem.entries
                        .sortedByDescending { it.value }
                        .take(clampedLimit)
                        .forEach { results.add(it.key) }
                }
                if (results.size < clampedLimit) {
                    val triDb = dbHelper?.getTrigramPredictions(prev2, prev1, clampedLimit) ?: emptyList()
                    for (w in triDb) {
                        results.add(w)
                        if (results.size >= clampedLimit) break
                    }
                }
            }
        }

        // 2. Backoff to Bigram lookup
        if (results.size < clampedLimit) {
            val cachedMap = inMemoryBigrams[prev1]
            if (cachedMap != null && cachedMap.isNotEmpty()) {
                cachedMap.entries
                    .sortedByDescending { it.value }
                    .forEach { entry ->
                        if (results.size < clampedLimit) {
                            results.add(entry.key)
                        }
                    }
            }
            if (results.size < clampedLimit) {
                val dbResults = dbHelper?.getPredictions(prev1, clampedLimit) ?: emptyList()
                for (w in dbResults) {
                    results.add(w)
                    if (results.size >= clampedLimit) break
                }
            }
        }

        return results.take(clampedLimit)
    }

    /**
     * Returns a contextual boost score (0f..3.6f) for [candidate] given [previousWords]
     * using in-memory trigram and bigram frequencies.
     */
    fun scoreCandidate(previousWords: List<String>, candidate: String): Float {
        if (!isInitialized || previousWords.isEmpty()) return 0f
        val cand = candidate.lowercase().trim()
        if (cand.isEmpty()) return 0f

        var boost = 0f
        val prev1 = previousWords.last().lowercase().trim()
        if (prev1.isEmpty()) return 0f

        if (previousWords.size >= 2) {
            val prev2 = previousWords[previousWords.size - 2].lowercase().trim()
            if (prev2.isNotEmpty()) {
                val triCount = inMemoryTrigrams["$prev2\u0000$prev1"]?.get(cand) ?: 0
                if (triCount > 0) {
                    boost += (1.8f + ln((triCount + 1).toDouble()).toFloat() * 0.6f).coerceAtMost(3.6f)
                }
            }
        }

        val biCount = inMemoryBigrams[prev1]?.get(cand) ?: 0
        if (biCount > 0) {
            boost += (1.0f + ln((biCount + 1).toDouble()).toFloat() * 0.4f).coerceAtMost(2.2f)
        }

        return boost.coerceAtMost(4.0f)
    }

    /**
     * Computes rolling Hinglish context probability [0f..1f] from the last few words,
     * giving higher weight to the most recent words for code-mixed typing.
     */
    fun detectHinglishContext(recentWords: List<String>): Float {
        if (recentWords.isEmpty()) return 0f
        val window = recentWords.takeLast(4)
        var weightedHits = 0f
        var totalWeight = 0f

        for (i in window.indices) {
            val weight = (i + 1).toFloat()
            val w = window[i].lowercase().trim()
            totalWeight += weight
            if (hinglishWordsSet.contains(w)) {
                weightedHits += weight
            }
        }
        return if (totalWeight > 0f) (weightedHits / totalWeight) else 0f
    }

    fun flush() {
        flushPendingToDb()
    }
}
