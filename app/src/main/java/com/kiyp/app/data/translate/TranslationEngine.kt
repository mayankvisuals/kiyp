package com.kiyp.app.data.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object TranslationEngine {

    private var currentTranslator: Translator? = null
    private var currentSourceLanguage: String = "English"

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pendingTranslateJob: Job? = null
    @Volatile
    private var latestRequestId: Long = 0L

    private val _isDownloadingModel = MutableStateFlow(false)
    val isDownloadingModel: StateFlow<Boolean> = _isDownloadingModel

    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError

    val availableLanguages = mapOf(
        "English" to TranslateLanguage.ENGLISH,
        "Spanish" to TranslateLanguage.SPANISH,
        "Hindi" to TranslateLanguage.HINDI,
        "French" to TranslateLanguage.FRENCH,
        "German" to TranslateLanguage.GERMAN,
        "Arabic" to TranslateLanguage.ARABIC,
        "Bengali" to TranslateLanguage.BENGALI,
        "Russian" to TranslateLanguage.RUSSIAN,
        "Portuguese" to TranslateLanguage.PORTUGUESE,
        "Japanese" to TranslateLanguage.JAPANESE,
        "Korean" to TranslateLanguage.KOREAN,
        "Chinese" to TranslateLanguage.CHINESE,
        "Italian" to TranslateLanguage.ITALIAN,
        "Urdu" to TranslateLanguage.URDU,
        "Vietnamese" to TranslateLanguage.VIETNAMESE
    )

    fun cancelPending() {
        latestRequestId++
        pendingTranslateJob?.cancel()
        pendingTranslateJob = null
    }

    fun prepareTranslator(sourceLanguageName: String, targetLanguageName: String) {
        cancelPending()
        currentSourceLanguage = sourceLanguageName
        val sourceCode = availableLanguages[sourceLanguageName] ?: TranslateLanguage.ENGLISH
        val targetCode = availableLanguages[targetLanguageName] ?: TranslateLanguage.SPANISH

        if (sourceCode == targetCode) {
            currentTranslator?.close()
            currentTranslator = null
            _isDownloadingModel.value = false
            return
        }

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build()

        currentTranslator?.close()
        currentTranslator = Translation.getClient(options)

        _isDownloadingModel.value = true
        _downloadError.value = null

        val conditions = DownloadConditions.Builder()
            .build()

        currentTranslator?.downloadModelIfNeeded(conditions)
            ?.addOnSuccessListener {
                _isDownloadingModel.value = false
            }
            ?.addOnFailureListener { exception ->
                _isDownloadingModel.value = false
                _downloadError.value = exception.message ?: "Failed to download language model."
            }
    }

    fun translate(text: String, debounceMs: Long = 150L, onResult: (String) -> Unit) {
        val requestId = ++latestRequestId
        pendingTranslateJob?.cancel()

        if (text.isBlank()) {
            onResult("")
            return
        }

        val translator = currentTranslator
        if (translator == null) {
            onResult(text)
            return
        }

        if (_isDownloadingModel.value) {
            onResult("...")
            return
        }

        val sourceLangSnapshot = currentSourceLanguage

        pendingTranslateJob = engineScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            if (requestId != latestRequestId) return@launch

            val textToTranslate = if (sourceLangSnapshot == "Hindi" && text.any { it.isLetter() && it.code in 0x41..0x7A }) {
                withContext(Dispatchers.IO) {
                    transliterateHinglish(text)
                }
            } else {
                text
            }

            if (requestId != latestRequestId) return@launch

            translator.translate(textToTranslate)
                .addOnSuccessListener { translatedText ->
                    if (requestId == latestRequestId) {
                        onResult(translatedText)
                    }
                }
                .addOnFailureListener {
                    if (requestId == latestRequestId) {
                        onResult(text)
                    }
                }
        }
    }

    private fun transliterateHinglish(text: String): String {
        var devanagariText = text
        var connection: java.net.HttpURLConnection? = null
        try {
            val encodedText = java.net.URLEncoder.encode(text, "UTF-8")
            val url = java.net.URL("https://inputtools.google.com/request?text=${encodedText}&itc=hi-t-i0-und&num=1")
            connection = url.openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 3000
            connection.readTimeout = 3000

            if (connection.responseCode == java.net.HttpURLConnection.HTTP_OK) {
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val jsonArray = org.json.JSONArray(response)
                if (jsonArray.getString(0) == "SUCCESS") {
                    val results = jsonArray.getJSONArray(1)
                    if (results.length() > 0) {
                        val resultObj = results.getJSONArray(0)
                        val candidates = resultObj.getJSONArray(1)
                        if (candidates.length() > 0) {
                            devanagariText = candidates.getString(0)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            connection?.disconnect()
        }
        return devanagariText
    }

    fun close() {
        cancelPending()
        currentTranslator?.close()
        currentTranslator = null
    }
}
