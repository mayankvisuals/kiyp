package com.kiyp.app.data.nlp

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.PriorityQueue
import kotlin.math.ln
import kotlin.math.min

class TrieNode {
    val children = mutableMapOf<Char, TrieNode>()
    var isWord = false
    var word: String? = null
    var rank: Int = Int.MAX_VALUE
    var bestSubtreeRank: Int = Int.MAX_VALUE
    var freqScore: Float = 0f
    var isHinglish: Boolean = false
}

object PredictionEngine {
    private var root = TrieNode()
    @Volatile
    private var wordBuckets: Map<Int, List<WordEntry>> = emptyMap()
    @Volatile
    private var wordScoreMap: Map<String, Float> = emptyMap()

    @Volatile
    var isLoaded = false
        private set

    suspend fun loadDictionary(context: Context) = withContext(Dispatchers.IO) {
        if (isLoaded) return@withContext
        try {
            val inputStream = context.assets.open("dictionary.txt")
            val reader = BufferedReader(InputStreamReader(inputStream))
            val words = ArrayList<String>(10500)
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                val word = line?.trim()
                if (!word.isNullOrEmpty()) {
                    words.add(word)
                }
            }
            reader.close()
            buildIndex(words)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Populates the Trie and swipe buckets from an in-memory frequency-ordered word list.
     * Useful for tests and deterministic initialization.
     */
    fun loadFromWordList(words: List<String>) {
        buildIndex(words)
    }

    @Synchronized
    private fun buildIndex(englishWords: List<String>) {
        val newRoot = TrieNode()
        val buckets = HashMap<Int, MutableList<WordEntry>>(512)
        val scores = HashMap<String, Float>(englishWords.size + 256)

        val hinglishSingleWords = HinglishDictionary.commonWords
            .map { it.lowercase().trim() }
            .filter { it.isNotEmpty() && !it.contains(' ') && it.all { ch -> ch in 'a'..'z' } }
            .distinct()
        val hinglishSet = hinglishSingleWords.toHashSet()

        var lineRank = 0
        for (rawWord in englishWords) {
            val w = rawWord.lowercase().trim()
            if (w.isEmpty()) continue
            val rank = lineRank++
            val score = (10.5f - ln((rank + 2).toDouble()).toFloat()).coerceAtLeast(1.0f)
            val isHinglish = hinglishSet.contains(w)
            insertWordInto(newRoot, w, rank, score, isHinglish)
            scores[w] = score

            if (w.length >= 2 && w.all { it in 'a'..'z' }) {
                val key = (w.first().code shl 8) or w.last().code
                buckets.getOrPut(key) { ArrayList() }.add(WordEntry(w, score, isHinglish))
            }
        }

        // Index Hinglish vocabulary alongside English so both tap autocorrect and swipe work seamlessly
        for ((idx, hw) in hinglishSingleWords.withIndex()) {
            val hinglishRank = 180 + idx * 4
            val hinglishScore = (8.2f - ln((idx + 2).toDouble()).toFloat() * 0.5f).coerceAtLeast(5.2f)
            val existingScore = scores[hw]
            if (existingScore == null) {
                insertWordInto(newRoot, hw, hinglishRank, hinglishScore, isHinglish = true)
                scores[hw] = hinglishScore
                if (hw.length >= 2) {
                    val key = (hw.first().code shl 8) or hw.last().code
                    buckets.getOrPut(key) { ArrayList() }.add(WordEntry(hw, hinglishScore, true))
                }
            } else {
                // Ensure Hinglish flag is marked even if also present in English dictionary
                markHinglish(newRoot, hw)
            }
        }

        root = newRoot
        wordBuckets = buckets
        wordScoreMap = scores
        isLoaded = true
    }

    private fun markHinglish(targetRoot: TrieNode, word: String) {
        var current = targetRoot
        for (char in word) {
            current = current.children[char] ?: return
        }
        if (current.isWord) {
            current.isHinglish = true
        }
    }

    private fun insertWordInto(
        targetRoot: TrieNode,
        word: String,
        rank: Int,
        freqScore: Float,
        isHinglish: Boolean
    ) {
        var current = targetRoot
        if (rank < current.bestSubtreeRank) {
            current.bestSubtreeRank = rank
        }
        for (char in word) {
            current = current.children.getOrPut(char) { TrieNode() }
            if (rank < current.bestSubtreeRank) {
                current.bestSubtreeRank = rank
            }
        }
        current.isWord = true
        current.word = word
        if (rank < current.rank) {
            current.rank = rank
            current.freqScore = freqScore
        }
        if (isHinglish) {
            current.isHinglish = true
        }
    }

    fun isKnownWord(word: String): Boolean {
        if (!isLoaded) return false
        return wordScoreMap.containsKey(word.lowercase().trim())
    }

    /**
     * Returns a high-confidence spatial autocorrection for [typedWord] when Space is pressed,
     * or null if [typedWord] is already known, an uppercase acronym, or ambiguous.
     */
    fun findAutoCorrection(
        typedWord: String,
        previousWords: List<String> = emptyList(),
        geometry: KeyboardGeometry = KeyboardGeometry.shared,
        isHinglishContext: Boolean = false,
        contextScoreProvider: (String) -> Float = { 0f }
    ): String? {
        if (!isLoaded || typedWord.length < 2) return null
        if (typedWord.all { it.isUpperCase() }) return null
        for (i in typedWord.indices) {
            val c = typedWord[i]
            if (c !in 'a'..'z' && c !in 'A'..'Z') return null
        }

        val lower = typedWord.lowercase()
        if (wordScoreMap.containsKey(lower)) return null

        val maxCost = when {
            lower.length <= 3 -> 0.95f
            lower.length <= 5 -> 1.25f
            else -> 1.50f
        }
        val matches = findFuzzyCorrections(
            typed = lower,
            geometry = geometry,
            maxEditCost = maxCost,
            isHinglishContext = isHinglishContext,
            contextScoreProvider = contextScoreProvider,
            limit = 2
        )
        val best = matches.firstOrNull() ?: return null
        if (best.word == lower) return null

        val minScore = if (lower.length <= 3) 2.6f else 1.8f
        if (best.score < minScore) return null

        return if (typedWord[0].isUpperCase()) {
            best.word.replaceFirstChar { it.uppercase() }
        } else {
            best.word
        }
    }

    fun getSuggestions(prefix: String, limit: Int = 3): List<String> {
        if (!isLoaded || limit <= 0) return emptyList()
        if (prefix.isBlank()) return listOf("I", "The", "We").take(limit)

        val lowerPrefix = prefix.lowercase()
        var current = root
        for (char in lowerPrefix) {
            current = current.children[char] ?: return emptyList()
        }

        val topHeap = PriorityQueue<Pair<Int, String>>(limit + 1) { a, b ->
            b.first.compareTo(a.first)
        }
        collectTopWords(current, topHeap, limit)

        val results = topHeap.sortedBy { it.first }.map { it.second }

        val isCapitalized = prefix.isNotEmpty() && prefix[0].isUpperCase()
        return if (isCapitalized) {
            results.map { it.replaceFirstChar { c -> c.uppercase() } }
        } else {
            results
        }
    }

    /**
     * Gboard-style tap prediction: combines exact frequency-ranked prefix completions,
     * spatial tap autocorrect (weighted Damerau-Levenshtein over QWERTY geometry),
     * Hinglish code-mixing priors, and adaptive N-gram context boosts.
     */
    fun getSmartSuggestions(
        prefix: String,
        previousWords: List<String>,
        geometry: KeyboardGeometry = KeyboardGeometry.shared,
        isHinglishContext: Boolean = false,
        contextScoreProvider: (String) -> Float = { 0f },
        limit: Int = 4
    ): List<String> {
        if (!isLoaded || limit <= 0) return emptyList()
        if (prefix.isBlank()) return listOf("I", "The", "We").take(limit)

        val lowerPrefix = prefix.lowercase()
        val isCapitalized = prefix[0].isUpperCase()

        val scored = ArrayList<SwipeCandidate>(16)

        // 1. Exact prefix completions (ranked by frequency + context + Hinglish)
        var current: TrieNode? = root
        for (char in lowerPrefix) {
            current = current?.children?.get(char)
            if (current == null) break
        }
        if (current != null) {
            val topHeap = PriorityQueue<TrieNode>(8) { a, b -> b.rank.compareTo(a.rank) }
            collectTopWordNodes(current, topHeap, 6)
            for (node in topHeap) {
                val w = node.word ?: continue
                val exactBonus = if (w == lowerPrefix) 2.2f else 0f
                val ctxBoost = contextScoreProvider(w)
                val hBoost = if (node.isHinglish && isHinglishContext) 2.4f else if (node.isHinglish) 0.5f else 0f
                scored.add(
                    SwipeCandidate(
                        word = w,
                        score = node.freqScore + exactBonus + ctxBoost + hBoost,
                        isHinglish = node.isHinglish
                    )
                )
            }
        }

        // 2. Spatial typo autocorrect when prefix is >= 2 chars and either unknown or few exact completions
        val hasExactWord = wordScoreMap.containsKey(lowerPrefix)
        if (lowerPrefix.length >= 2 && (!hasExactWord || scored.size < 2) && scored.size < 3) {
            val maxCost = if (lowerPrefix.length <= 3) 1.15f else 1.80f
            val fuzzyMatches = findFuzzyCorrections(
                typed = lowerPrefix,
                geometry = geometry,
                maxEditCost = maxCost,
                isHinglishContext = isHinglishContext,
                contextScoreProvider = contextScoreProvider,
                limit = limit
            )
            scored.addAll(fuzzyMatches)
        }

        if (scored.isEmpty()) return emptyList()

        scored.sortByDescending { it.score }
        val results = ArrayList<String>(limit)
        val seen = HashSet<String>(limit * 2)
        for (candidate in scored) {
            if (seen.add(candidate.word)) {
                val formatted = if (isCapitalized) {
                    candidate.word.replaceFirstChar { c -> c.uppercase() }
                } else {
                    candidate.word
                }
                results.add(formatted)
                if (results.size >= limit) break
            }
        }
        return results
    }

    /**
     * Weighted Damerau-Levenshtein search over the Trie using QWERTY spatial substitution costs.
     */
    fun findFuzzyCorrections(
        typed: String,
        geometry: KeyboardGeometry = KeyboardGeometry.shared,
        maxEditCost: Float = 1.75f,
        isHinglishContext: Boolean = false,
        contextScoreProvider: (String) -> Float = { 0f },
        limit: Int = 3
    ): List<SwipeCandidate> {
        if (!isLoaded || typed.length < 2) return emptyList()
        val m = typed.length
        val maxDepth = (m + 4).coerceIn(8, 28)
        // Reusable scratch rows indexed by Trie depth to avoid per-node heap allocations
        val rowPool = Array(maxDepth + 1) { FloatArray(m + 1) }
        for (j in 0..m) {
            rowPool[0][j] = j * 0.90f
        }
        val results = ArrayList<SwipeCandidate>(16)

        for ((ch, child) in root.children) {
            searchFuzzyTrie(
                node = child,
                currChar = ch,
                prevChar = '\u0000',
                depth = 1,
                maxDepth = maxDepth,
                typed = typed,
                rowPool = rowPool,
                geometry = geometry,
                maxEditCost = maxEditCost,
                isHinglishContext = isHinglishContext,
                contextScoreProvider = contextScoreProvider,
                results = results
            )
        }

        if (results.isEmpty()) return emptyList()
        results.sortByDescending { it.score }
        return results.distinctBy { it.word }.take(limit)
    }

    private fun searchFuzzyTrie(
        node: TrieNode,
        currChar: Char,
        prevChar: Char,
        depth: Int,
        maxDepth: Int,
        typed: String,
        rowPool: Array<FloatArray>,
        geometry: KeyboardGeometry,
        maxEditCost: Float,
        isHinglishContext: Boolean,
        contextScoreProvider: (String) -> Float,
        results: MutableList<SwipeCandidate>
    ) {
        if (depth > maxDepth) return
        val m = typed.length
        val prevRow = rowPool[depth - 1]
        val prevPrevRow = if (depth >= 2) rowPool[depth - 2] else null
        val currRow = rowPool[depth]
        currRow[0] = prevRow[0] + 0.90f

        var minInRow = currRow[0]
        for (j in 1..m) {
            val typedChar = typed[j - 1]
            val subCost = geometry.tapSubstitutionCost(typedChar, currChar)
            val replace = prevRow[j - 1] + subCost
            val insert = prevRow[j] + 0.90f   // Extra letter in target word (user omitted a char)
            val delete = currRow[j - 1] + 0.90f // Extra letter typed by user

            var best = min(replace, min(insert, delete))

            // Adjacent transposition (e.g. "teh" -> "the")
            if (prevPrevRow != null && j >= 2 && currChar == typed[j - 2] && prevChar == typed[j - 1]) {
                val transpose = prevPrevRow[j - 2] + 0.62f
                if (transpose < best) best = transpose
            }

            currRow[j] = best
            if (best < minInRow) minInRow = best
        }

        // Branch-and-bound pruning
        if (minInRow > maxEditCost) return

        val finalEditCost = currRow[m]
        if (node.isWord && node.word != null && finalEditCost <= maxEditCost && finalEditCost > 0.01f) {
            val w = node.word!!
            val ctxBoost = contextScoreProvider(w)
            val hBoost = if (node.isHinglish && isHinglishContext) 2.2f else 0f
            val score = node.freqScore + ctxBoost + hBoost - (finalEditCost * 3.8f)
            results.add(SwipeCandidate(w, score, node.isHinglish))
        }

        for ((nextCh, child) in node.children) {
            searchFuzzyTrie(
                node = child,
                currChar = nextCh,
                prevChar = currChar,
                depth = depth + 1,
                maxDepth = maxDepth,
                typed = typed,
                rowPool = rowPool,
                geometry = geometry,
                maxEditCost = maxEditCost,
                isHinglishContext = isHinglishContext,
                contextScoreProvider = contextScoreProvider,
                results = results
            )
        }
    }

    /**
     * Decodes a continuous swipe gesture path into ranked word candidates using SHARK2 geometry.
     */
    fun getSwipeCandidates(
        rawPoints: List<Point2D>,
        geometry: KeyboardGeometry = KeyboardGeometry.shared,
        isHinglishContext: Boolean = false,
        contextScoreProvider: (String) -> Float = { 0f },
        limit: Int = 4
    ): List<SwipeCandidate> {
        if (!isLoaded) return emptyList()
        return SwipeDecoder.decode(
            rawPoints = rawPoints,
            geometry = geometry,
            wordBuckets = wordBuckets,
            isHinglishContext = isHinglishContext,
            contextScoreProvider = contextScoreProvider,
            limit = limit
        )
    }

    private fun collectTopWords(
        node: TrieNode,
        topHeap: PriorityQueue<Pair<Int, String>>,
        limit: Int
    ) {
        if (topHeap.size >= limit && node.bestSubtreeRank >= topHeap.peek().first) {
            return
        }
        if (node.isWord && node.word != null) {
            if (topHeap.size < limit || node.rank < topHeap.peek().first) {
                topHeap.offer(node.rank to node.word!!)
                if (topHeap.size > limit) {
                    topHeap.poll()
                }
            }
        }
        val sortedChildren = node.children.values.sortedBy { it.bestSubtreeRank }
        for (child in sortedChildren) {
            if (topHeap.size >= limit && child.bestSubtreeRank >= topHeap.peek().first) {
                break
            }
            collectTopWords(child, topHeap, limit)
        }
    }

    private fun collectTopWordNodes(
        node: TrieNode,
        topHeap: PriorityQueue<TrieNode>,
        limit: Int
    ) {
        if (topHeap.size >= limit && node.bestSubtreeRank >= topHeap.peek().rank) {
            return
        }
        if (node.isWord && node.word != null) {
            if (topHeap.size < limit || node.rank < topHeap.peek().rank) {
                topHeap.offer(node)
                if (topHeap.size > limit) {
                    topHeap.poll()
                }
            }
        }
        val sortedChildren = node.children.values.sortedBy { it.bestSubtreeRank }
        for (child in sortedChildren) {
            if (topHeap.size >= limit && child.bestSubtreeRank >= topHeap.peek().rank) {
                break
            }
            collectTopWordNodes(child, topHeap, limit)
        }
    }

    fun getSwipeSuggestion(charSequence: String): String? {
        if (!isLoaded || charSequence.length < 2) return null

        val deduplicated = charSequence.lowercase().replace(Regex("(.)\\1+"), "$1")
        if (deduplicated.length < 2) return null

        val first = deduplicated.first()
        val last = deduplicated.last()
        val bucket = wordBuckets[(first.code shl 8) or last.code] ?: return null

        val regexStr = "^" + deduplicated.map { Regex.escape(it.toString()) }.joinToString(".*") + "$"
        val regex = Regex(regexStr)

        return bucket
            .filter { regex.matches(it.word) }
            .maxByOrNull { it.freqScore - kotlin.math.abs(it.word.length - deduplicated.length) * 0.5f }
            ?.word
    }
}
