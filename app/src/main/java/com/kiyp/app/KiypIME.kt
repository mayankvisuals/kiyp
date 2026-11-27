package com.kiyp.app

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kiyp.app.data.nlp.AdaptiveNlpEngine
import com.kiyp.app.data.nlp.BackspaceWordSelector
import com.kiyp.app.data.nlp.EmojiPredictor
import com.kiyp.app.data.nlp.HinglishDictionary
import com.kiyp.app.data.nlp.KeyboardGeometry
import com.kiyp.app.data.nlp.Point2D
import com.kiyp.app.data.nlp.PredictionEngine
import com.kiyp.app.data.sticker.TextStickerRenderer
import com.kiyp.app.theme.ThemeManager
import com.kiyp.app.ui.KeyboardView
import com.kiyp.app.ui.ShiftState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.ClipboardManager
import android.content.Context
import com.kiyp.app.data.clipboard.ClipboardRepository
import com.kiyp.app.util.FeedbackHelper
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong

class KiypIME : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowThemeJob: Job? = null
    private var swipeDecodeJob: Job? = null
    private var suggestionJob: Job? = null
    private val keyboardGeometry = KeyboardGeometry()
    private lateinit var themeManager: ThemeManager
    private lateinit var emojiPrefsRepository: com.kiyp.app.data.emoji.PreferencesRepository
    private val _suggestions = MutableStateFlow(listOf("I", "The", "We"))
    private val _swipePreviewWord = MutableStateFlow<String?>(null)
    private val _latestClip = MutableStateFlow<String?>(null)
    private val _hasText = MutableStateFlow(false)
    private val _resetSessionEvent = MutableStateFlow(0L)
    private val _targetPackageName = MutableStateFlow<String?>(null)
    
    private val dismissedClips = mutableSetOf<String>()
    private var lastSwipedCommittedText: String? = null
    private var lastSwipeAlternatives: List<String> = emptyList()
    @Volatile
    private var lastContextWords: List<String> = emptyList()
    private val editGeneration = AtomicLong(0L)
    private val currentTypedWord = StringBuilder(32)
    private var lastAutoCorrectOriginal: String? = null
    private var lastAutoCorrectCommitted: String? = null
    private var backspaceSwipeSnapshotText: String? = null
    private var backspaceSwipeAnchorEnd: Int = -1
    private var backspaceSwipeSelectedChars: Int = 0

    companion object {
        private val WORD_SPLIT_REGEX = Regex("[^\\p{L}'’]+")

        private fun isTextAutoCorrectEligible(editorInfo: android.view.inputmethod.EditorInfo?): Boolean {
            if (editorInfo == null) return true
            val inputType = editorInfo.inputType
            val typeClass = inputType and android.text.InputType.TYPE_MASK_CLASS
            if (typeClass != android.text.InputType.TYPE_CLASS_TEXT) return false
            if ((inputType and android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) return false
            val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
            return variation != android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD &&
                variation != android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD &&
                variation != android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD &&
                variation != android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
                variation != android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS &&
                variation != android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
    }

    private fun formatWordByShift(word: String, shiftState: ShiftState): String {
        return when (shiftState) {
            ShiftState.CAPS_LOCK -> word.uppercase()
            ShiftState.UPPER -> word.replaceFirstChar { it.uppercase() }
            ShiftState.LOWER -> word
        }
    }

    private fun extractTrailingWord(textBefore: String): String {
        if (textBefore.isEmpty()) return ""
        var start = textBefore.length
        while (start > 0) {
            val ch = textBefore[start - 1]
            if (ch.isLetter()) {
                start--
            } else if ((ch == '\'' || ch == '’') && start >= 2 && textBefore[start - 2].isLetter()) {
                start--
            } else {
                break
            }
        }
        return textBefore.substring(start)
    }

    private fun extractWords(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return text.split(WORD_SPLIT_REGEX)
            .map { it.trim('\'', '’') }
            .filter { it.isNotEmpty() }
    }

    private fun consumeLatestClip() {
        val current = _latestClip.value
        if (current != null) {
            android.util.Log.d("KiypIME", "Dismissing smart clip from strip: $current")
            dismissedClips.add(current)
            _latestClip.value = null
        }
    }

    private fun updateSmartClipSuggestion() {
        val topClip = ClipboardRepository.history.value.firstOrNull()
        if (topClip != null && !dismissedClips.contains(topClip)) {
            if (_latestClip.value != topClip) {
                android.util.Log.d("KiypIME", "New smart suggestion chip set on strip: $topClip")
                _latestClip.value = topClip
            }
        } else {
            if (_latestClip.value != null) {
                android.util.Log.d("KiypIME", "Clearing smart suggestion chip from strip (topClip=$topClip)")
                _latestClip.value = null
            }
        }
    }
    
    private var clipboardManager: ClipboardManager? = null
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        android.util.Log.d("KiypIME", "Primary clip changed listener triggered")
        checkPrimaryClip()
    }

    private fun checkPrimaryClip() {
        try {
            clipboardManager?.primaryClip?.let { clip ->
                if (clip.itemCount > 0) {
                    val item = clip.getItemAt(0)
                    val uri = item.uri
                    val isImageMime = clip.description != null && (
                        clip.description.hasMimeType("image/png") ||
                        clip.description.hasMimeType("image/jpeg") ||
                        clip.description.hasMimeType("image/*")
                    )
                    
                    if (uri != null || isImageMime) {
                        val imageUri = uri ?: (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.firstOrNull()
                        if (imageUri != null) {
                            val formatted = "image://$imageUri"
                            ClipboardRepository.addClip(formatted, System.currentTimeMillis())
                            updateSmartClipSuggestion()
                            return
                        }
                    }
                    val text = item.text?.toString() ?: item.coerceToText(this)?.toString()
                    if (!text.isNullOrBlank()) {
                        ClipboardRepository.addClip(text, System.currentTimeMillis())
                        updateSmartClipSuggestion()
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("KiypIME", "Error checking primary clip", e)
        }
    }

    private var screenshotObserver: android.database.ContentObserver? = null

    private fun registerScreenshotObserver() {
        try {
            screenshotObserver = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: android.net.Uri?) {
                    super.onChange(selfChange, uri)
                    serviceScope.launch(Dispatchers.IO) {
                        checkLatestScreenshot()
                    }
                }
            }
            contentResolver.registerContentObserver(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                screenshotObserver!!
            )
        } catch (e: Exception) {
            android.util.Log.e("KiypIME", "Error registering screenshot ContentObserver", e)
        }
    }

    private fun checkLatestScreenshot() {
        try {
            val projection = mutableListOf(
                android.provider.MediaStore.Images.Media._ID,
                android.provider.MediaStore.Images.Media.DATE_ADDED,
                android.provider.MediaStore.Images.Media.DISPLAY_NAME
            ).apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    add(android.provider.MediaStore.Images.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            val sortOrder = "${android.provider.MediaStore.Images.Media.DATE_ADDED} DESC"
            val cursor = contentResolver.query(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )
            cursor?.use {
                var checkedCount = 0
                while (it.moveToNext() && checkedCount < 10) {
                    checkedCount++
                    val id = it.getLong(it.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID))
                    var dateAdded = it.getLong(it.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATE_ADDED))
                    val name = it.getString(it.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DISPLAY_NAME)) ?: ""
                    val relativePath = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        it.getString(it.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.RELATIVE_PATH)) ?: ""
                    } else ""

                    if (dateAdded > 1000000000000L) {
                        dateAdded /= 1000L
                    }

                    val currentTime = System.currentTimeMillis() / 1000
                    val ageInSeconds = kotlin.math.abs(currentTime - dateAdded)

                    if (ageInSeconds < 600) {
                        val isScreenshot = name.contains("screenshot", ignoreCase = true) ||
                                name.contains("screencapture", ignoreCase = true) ||
                                name.contains("screen_capture", ignoreCase = true) ||
                                name.contains("capture", ignoreCase = true) ||
                                name.startsWith("SCR", ignoreCase = true) ||
                                relativePath.contains("screenshot", ignoreCase = true) ||
                                relativePath.contains("screencapture", ignoreCase = true) ||
                                relativePath.contains("screen_capture", ignoreCase = true)

                        if (isScreenshot) {
                            val contentUri = android.content.ContentUris.withAppendedId(
                                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                            )
                            val formatted = "image://$contentUri"
                            val timestampMs = dateAdded * 1000L
                            ClipboardRepository.addClip(formatted, timestampMs)
                            updateSmartClipSuggestion()
                            return
                        }
                    }
                }
            }
            updateSmartClipSuggestion()
        } catch (e: Exception) {
            android.util.Log.e("KiypIME", "Error checking latest screenshot", e)
        }
    }

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        themeManager = ThemeManager(this)
        emojiPrefsRepository = com.kiyp.app.data.emoji.PreferencesRepository(applicationContext)
        
        ClipboardRepository.init(applicationContext)
        serviceScope.launch {
            ClipboardRepository.history.collect { items ->
                if (dismissedClips.isEmpty() && items.isNotEmpty()) {
                    dismissedClips.addAll(items)
                }
            }
        }
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipboardListener)
        registerScreenshotObserver()
        checkPrimaryClip()
        
        serviceScope.launch(Dispatchers.IO) {
            FeedbackHelper.prewarm(applicationContext)
            checkLatestScreenshot()
            com.kiyp.app.data.emoji.EmojiRepository.loadEmojis(applicationContext)
            com.kiyp.app.data.emoji.EmojiKitchenRepository.loadKitchenMap(applicationContext)
            com.kiyp.app.data.nlp.PredictionEngine.loadDictionary(applicationContext)
            com.kiyp.app.data.nlp.AdaptiveNlpEngine.init(applicationContext)
            
            // Sync stickers with Google Drive in the background
            com.kiyp.app.data.sync.DriveSyncManager.syncStickers(applicationContext)
        }
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        editGeneration.incrementAndGet()
        swipeDecodeJob?.cancel()
        suggestionJob?.cancel()
        _swipePreviewWord.value = null
        currentTypedWord.setLength(0)
        lastAutoCorrectOriginal = null
        lastAutoCorrectCommitted = null
        backspaceSwipeSnapshotText = null
        backspaceSwipeAnchorEnd = -1
        backspaceSwipeSelectedChars = 0
        _targetPackageName.value = info?.packageName
        lastSwipedCommittedText = null
        lastSwipeAlternatives = emptyList()
        _suggestions.value = emptyList()
        _resetSessionEvent.value = System.currentTimeMillis()
        updateSuggestions(debounceMs = 0L)
        checkPrimaryClip()
        serviceScope.launch(Dispatchers.IO) {
            checkLatestScreenshot()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        editGeneration.incrementAndGet()
        swipeDecodeJob?.cancel()
        suggestionJob?.cancel()
        _swipePreviewWord.value = null
        currentTypedWord.setLength(0)
        lastAutoCorrectOriginal = null
        lastAutoCorrectCommitted = null
        backspaceSwipeSnapshotText = null
        backspaceSwipeAnchorEnd = -1
        backspaceSwipeSelectedChars = 0
        lastSwipedCommittedText = null
        lastSwipeAlternatives = emptyList()
        _resetSessionEvent.value = System.currentTimeMillis()
    }

    override fun onCreateInputView(): View {
        val composeView = ComposeView(this).apply {
            setContent {
                val rawTheme by themeManager.currentTheme.collectAsState()
                val currentTheme = com.kiyp.app.theme.resolveComposeDynamicTheme(rawTheme)
                val currentSuggestions by _suggestions.collectAsState()
                val swipePreviewWord by _swipePreviewWord.collectAsState()
                val latestClip by _latestClip.collectAsState()
                val hasText by _hasText.collectAsState()
                val resetSessionEvent by _resetSessionEvent.collectAsState()
                val targetPackageName by _targetPackageName.collectAsState()
                val w = this@KiypIME.window?.window
                if (w != null) {
                    w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                    w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
                
                KeyboardView(
                    onTextCommit = { text ->
                        consumeLatestClip()
                        editGeneration.incrementAndGet()
                        lastSwipedCommittedText = null
                        lastSwipeAlternatives = emptyList()
                        val ic = currentInputConnection ?: return@KeyboardView

                        if (text == " " &&
                            currentTypedWord.length >= 2 &&
                            themeManager.currentTheme.value.isAutoCorrectionEnabled() &&
                            isTextAutoCorrectEligible(currentInputEditorInfo)
                        ) {
                            val typed = currentTypedWord.toString()
                            currentTypedWord.setLength(0)
                            val prevWords = lastContextWords
                            val isHinglishCtx = AdaptiveNlpEngine.detectHinglishContext(prevWords) >= 0.45f
                            val corrected = PredictionEngine.findAutoCorrection(
                                typedWord = typed,
                                previousWords = prevWords,
                                geometry = keyboardGeometry,
                                isHinglishContext = isHinglishCtx,
                                contextScoreProvider = { w -> AdaptiveNlpEngine.scoreCandidate(prevWords, w) }
                            )
                            if (corrected != null) {
                                val committed = "$corrected "
                                ic.beginBatchEdit()
                                ic.deleteSurroundingText(typed.length, 0)
                                ic.commitText(committed, 1)
                                ic.endBatchEdit()
                                lastAutoCorrectOriginal = typed
                                lastAutoCorrectCommitted = committed
                                serviceScope.launch(Dispatchers.Default) {
                                    val beforeNow = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
                                    val words = extractWords(beforeNow.trim())
                                    if (words.size >= 2) {
                                        AdaptiveNlpEngine.learnSequence(words)
                                    }
                                }
                                return@KeyboardView
                            }
                        }

                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCommitted = null
                        if (text.length == 1 && text[0].isLetter()) {
                            currentTypedWord.append(text)
                            if (!_hasText.value) _hasText.value = true
                        } else {
                            currentTypedWord.setLength(0)
                        }

                        // Commit immediately with zero synchronous Binder IPC before commitText
                        ic.commitText(text, 1)

                        if (text == " " || text == "\n" || text == "." || text == ",") {
                            serviceScope.launch(Dispatchers.Default) {
                                val beforeNow = ic.getTextBeforeCursor(64, 0)?.toString() ?: return@launch
                                val words = extractWords(beforeNow.trim())
                                if (words.size >= 2) {
                                    AdaptiveNlpEngine.learnSequence(words)
                                }
                            }
                        }
                    },
                    onBackspace = {
                        consumeLatestClip()
                        editGeneration.incrementAndGet()
                        val ic = currentInputConnection ?: return@KeyboardView

                        val autoOrig = lastAutoCorrectOriginal
                        val autoComm = lastAutoCorrectCommitted
                        if (autoOrig != null && autoComm != null) {
                            val textBefore = ic.getTextBeforeCursor(48, 0)?.toString() ?: ""
                            if (textBefore.endsWith(autoComm)) {
                                ic.beginBatchEdit()
                                ic.deleteSurroundingText(autoComm.length, 0)
                                ic.commitText(autoOrig, 1)
                                ic.endBatchEdit()
                                lastAutoCorrectOriginal = null
                                lastAutoCorrectCommitted = null
                                currentTypedWord.setLength(0)
                                currentTypedWord.append(autoOrig)
                                updateSuggestions(debounceMs = 0L)
                                return@KeyboardView
                            }
                        }
                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCommitted = null

                        val swiped = lastSwipedCommittedText
                        if (swiped != null) {
                            val textBefore = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
                            if (textBefore.endsWith(swiped)) {
                                ic.deleteSurroundingText(swiped.length, 0)
                                lastSwipedCommittedText = null
                                lastSwipeAlternatives = emptyList()
                                currentTypedWord.setLength(0)
                                updateSuggestions(debounceMs = 0L)
                                return@KeyboardView
                            }
                        }
                        lastSwipedCommittedText = null
                        lastSwipeAlternatives = emptyList()
                        if (currentTypedWord.isNotEmpty()) {
                            currentTypedWord.deleteCharAt(currentTypedWord.length - 1)
                        }
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                    },
                    onEnter = {
                        consumeLatestClip()
                        editGeneration.incrementAndGet()
                        currentTypedWord.setLength(0)
                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCommitted = null
                        lastSwipedCommittedText = null
                        lastSwipeAlternatives = emptyList()
                        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                    },
                    onImageCommit = { imageUrl ->
                        consumeLatestClip()
                        lastSwipedCommittedText = null
                        lastSwipeAlternatives = emptyList()
                        serviceScope.launch {
                            CommitContentHelper.commitSticker(
                                this@KiypIME,
                                currentInputConnection,
                                currentInputEditorInfo,
                                imageUrl
                            )
                        }
                    },
                    onSuggestionCommit = { word ->
                        editGeneration.incrementAndGet()
                        currentTypedWord.setLength(0)
                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCommitted = null
                        if (word.startsWith("image://")) {
                            lastSwipedCommittedText = null
                            lastSwipeAlternatives = emptyList()
                            val imageUrl = word.removePrefix("image://")
                            consumeLatestClip()
                            if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) {
                                serviceScope.launch {
                                    val success = CommitContentHelper.commitImage(
                                        this@KiypIME,
                                        currentInputConnection,
                                        currentInputEditorInfo,
                                        imageUrl
                                    )
                                    if (!success) {
                                        android.widget.Toast.makeText(this@KiypIME, "Failed to send image", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                val uri = android.net.Uri.parse(imageUrl)
                                CommitContentHelper.commitLocalImage(
                                    this@KiypIME,
                                    currentInputConnection,
                                    currentInputEditorInfo,
                                    uri
                                )
                            }
                        } else {
                            val ic = currentInputConnection ?: return@KeyboardView
                            val textBefore = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""

                            // One-tap swipe alternative swap
                            val swiped = lastSwipedCommittedText
                            if (swiped != null && lastSwipeAlternatives.contains(word) && textBefore.endsWith(swiped)) {
                                val leadingSpace = if (swiped.startsWith(" ")) " " else ""
                                ic.deleteSurroundingText(swiped.length, 0)
                                val newCommitted = "$leadingSpace$word "
                                ic.commitText(newCommitted, 1)
                                lastSwipedCommittedText = newCommitted
                                val wordsAfterSwap = extractWords((textBefore.dropLast(swiped.length) + newCommitted).trim())
                                if (wordsAfterSwap.size >= 2) {
                                    AdaptiveNlpEngine.learnSequence(wordsAfterSwap)
                                }
                                consumeLatestClip()
                                return@KeyboardView
                            }

                            lastSwipedCommittedText = null
                            lastSwipeAlternatives = emptyList()

                            val prefix = extractTrailingWord(textBefore)
                            if (prefix.isNotEmpty()) {
                                ic.deleteSurroundingText(prefix.length, 0)
                            }
                            
                            val wordsBefore = extractWords(textBefore)
                            val emojiLookupWord = if (prefix.isNotEmpty()) prefix else (wordsBefore.lastOrNull() ?: "")
                            val prevWordForEmoji = if (prefix.isNotEmpty()) (wordsBefore.dropLast(1).lastOrNull() ?: "") else ""
                            val isEmoji = EmojiPredictor.predictEmoji(emojiLookupWord).contains(word) ||
                                (prevWordForEmoji.isNotEmpty() && EmojiPredictor.predictEmoji(prevWordForEmoji).contains(word))
                            val textToCommit = if (isEmoji) {
                                serviceScope.launch(Dispatchers.IO) {
                                    emojiPrefsRepository.addRecentEmoji(word)
                                }
                                word
                            } else {
                                word + " "
                            }
                            
                            ic.commitText(textToCommit, 1)
                            consumeLatestClip()
                            
                            // Learn bigram + trigram off UI thread if it's a word prediction
                            if (textToCommit.endsWith(" ")) {
                                val newTextBefore = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
                                serviceScope.launch(Dispatchers.Default) {
                                    val words = extractWords(newTextBefore.trim())
                                    if (words.size >= 2) {
                                        AdaptiveNlpEngine.learnSequence(words)
                                    }
                                }
                            }
                        }
                    },
                    onSwipeLivePreview = { points, shiftState ->
                        val prevWords = lastContextWords
                        swipeDecodeJob?.cancel()
                        swipeDecodeJob = serviceScope.launch(Dispatchers.Default) {
                            val isHinglishCtx = AdaptiveNlpEngine.detectHinglishContext(prevWords) >= 0.45f
                            val top = PredictionEngine.getSwipeCandidates(
                                rawPoints = points,
                                geometry = keyboardGeometry,
                                isHinglishContext = isHinglishCtx,
                                contextScoreProvider = { w -> AdaptiveNlpEngine.scoreCandidate(prevWords, w) },
                                limit = 1
                            ).firstOrNull()
                            _swipePreviewWord.value = top?.let { formatWordByShift(it.word, shiftState) }
                        }
                    },
                    onSwipeCommit = { points, shiftState ->
                        swipeDecodeJob?.cancel()
                        _swipePreviewWord.value = null
                        editGeneration.incrementAndGet()
                        currentTypedWord.setLength(0)
                        lastAutoCorrectOriginal = null
                        lastAutoCorrectCommitted = null
                        consumeLatestClip()
                        val ic = currentInputConnection ?: return@KeyboardView
                        val textBefore = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""

                        serviceScope.launch(Dispatchers.Default) {
                            val prevWords = extractWords(textBefore)
                            lastContextWords = prevWords
                            val isHinglishCtx = AdaptiveNlpEngine.detectHinglishContext(prevWords) >= 0.45f
                            val candidates = PredictionEngine.getSwipeCandidates(
                                rawPoints = points,
                                geometry = keyboardGeometry,
                                isHinglishContext = isHinglishCtx,
                                contextScoreProvider = { w -> AdaptiveNlpEngine.scoreCandidate(prevWords, w) },
                                limit = 4
                            )
                            if (candidates.isEmpty()) return@launch

                            val formatted = candidates.map { formatWordByShift(it.word, shiftState) }.distinct()
                            val topWord = formatted.first()
                            val alternatives = formatted.drop(1)

                            withContext(Dispatchers.Main.immediate) {
                                val conn = currentInputConnection ?: return@withContext
                                val latestBefore = conn.getTextBeforeCursor(64, 0)?.toString() ?: ""
                                val needsLeadingSpace = latestBefore.isNotEmpty() &&
                                    !latestBefore.last().isWhitespace() &&
                                    latestBefore.last() !in listOf('(', '[', '"', '\'', '\n')
                                val leadingSpace = if (needsLeadingSpace) " " else ""
                                val committed = "$leadingSpace$topWord "

                                lastSwipedCommittedText = committed
                                lastSwipeAlternatives = alternatives
                                conn.commitText(committed, 1)

                                serviceScope.launch(Dispatchers.Default) {
                                    val updatedWords = extractWords((latestBefore + committed).trim())
                                    lastContextWords = updatedWords
                                    if (updatedWords.size >= 2) {
                                        AdaptiveNlpEngine.learnSequence(updatedWords)
                                    }

                                    val emojis = EmojiPredictor.predictEmoji(topWord)
                                    _suggestions.value = (emojis + alternatives).distinct()
                                }
                            }
                        }
                    },
                    onEnterSwipeUpSticker = {
                        handleQuickTextStickerCommit()
                    },
                    onCursorMove = { steps ->
                        moveCursorBy(steps)
                    },
                    onBackspaceSwipeSelect = { wordCount ->
                        handleBackspaceSwipeSelect(wordCount)
                    },
                    onBackspaceSwipeCommit = { confirm ->
                        handleBackspaceSwipeCommit(confirm)
                    },
                    targetPackageName = targetPackageName,
                    swipePreviewWord = swipePreviewWord,
                    keyboardGeometry = keyboardGeometry,
                    onComposingText = { text ->
                        val ic = currentInputConnection ?: return@KeyboardView
                        if (text.isEmpty()) {
                            ic.setComposingText("", 1)
                            ic.finishComposingText()
                        } else {
                            ic.setComposingText(text, 1)
                        }
                    },
                    onFinishComposing = {
                        val ic = currentInputConnection ?: return@KeyboardView
                        ic.finishComposingText()
                    },
                    suggestions = currentSuggestions,
                    latestClip = latestClip,
                    onClearLatestClip = { consumeLatestClip() },
                    hasText = hasText,
                    baseTheme = currentTheme,
                    resetSessionEvent = resetSessionEvent,
                    onThemeUpdated = { newTheme ->
                        serviceScope.launch(Dispatchers.IO) {
                            themeManager.updateTheme(newTheme)
                        }
                    }
                )
            }
        }
        
        window?.window?.let { win ->
            win.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            win.decorView.let { decorView ->
                decorView.setViewTreeLifecycleOwner(this)
                decorView.setViewTreeViewModelStoreOwner(this)
                decorView.setViewTreeSavedStateRegistryOwner(this)
            }
            
            windowThemeJob?.cancel()
            windowThemeJob = serviceScope.launch {
                themeManager.currentTheme.collect { theme ->
                    if (theme.isFrosted && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        val blurRadius = theme.backgroundBlurDp.toInt().coerceIn(1, 150)
                        // Use window-level background blur (works on IME windows)
                        win.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        win.attributes = win.attributes.apply {
                            blurBehindRadius = blurRadius
                        }
                        // Also set the window background blur radius directly
                        try {
                            win.setBackgroundBlurRadius(blurRadius)
                        } catch (_: Exception) { }
                        // Ensure DIM is applied behind so blur is visible
                        win.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                        win.attributes = win.attributes.apply {
                            dimAmount = 0f
                        }
                    } else {
                        win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        win.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                        try {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                win.setBackgroundBlurRadius(0)
                            }
                        } catch (_: Exception) { }
                    }
                }
            }
        }

        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        
        return composeView
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (backspaceSwipeSnapshotText == null) {
            val delta = newSelEnd - oldSelEnd
            if (oldSelEnd >= 0 && newSelEnd >= 0 && (delta < -1 || delta > 1)) {
                currentTypedWord.setLength(0)
                lastAutoCorrectOriginal = null
                lastAutoCorrectCommitted = null
            }
            updateSuggestions(debounceMs = 16L)
        }
    }

    private fun updateSuggestions(debounceMs: Long = 16L) {
        val ic = currentInputConnection ?: return
        val gen = editGeneration.get()

        suggestionJob?.cancel()
        suggestionJob = serviceScope.launch(Dispatchers.Default) {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            if (gen != editGeneration.get()) return@launch

            val textBefore = ic.getTextBeforeCursor(64, 0)?.toString() ?: ""
            val hasAnyText = textBefore.isNotEmpty() || !ic.getTextAfterCursor(1, 0).isNullOrEmpty()

            if (_hasText.value != hasAnyText) {
                _hasText.value = hasAnyText
            }

            // Preserve swipe alternatives while user hasn't moved away from the just-swiped word
            val swiped = lastSwipedCommittedText
            val alternativesSnapshot = lastSwipeAlternatives
            if (swiped != null && !textBefore.endsWith(swiped)) {
                lastSwipedCommittedText = null
                lastSwipeAlternatives = emptyList()
            } else if (swiped != null && textBefore.endsWith(swiped) && alternativesSnapshot.isNotEmpty()) {
                val swipedWord = swiped.trim()
                val emojis = EmojiPredictor.predictEmoji(swipedWord)
                _suggestions.value = (emojis + alternativesSnapshot).distinct()
                return@launch
            }

            val prefix = extractTrailingWord(textBefore)
            val isTypingWord = prefix.isNotEmpty()
            val words = extractWords(textBefore)
            lastContextWords = words

            val preds = ArrayList<String>(8)

            if (isTypingWord) {
                val prevWords = words.dropLast(1)
                val isHinglishContext = AdaptiveNlpEngine.detectHinglishContext(prevWords) >= 0.45f
                val smartPreds = PredictionEngine.getSmartSuggestions(
                    prefix = prefix,
                    previousWords = prevWords,
                    geometry = keyboardGeometry,
                    isHinglishContext = isHinglishContext,
                    contextScoreProvider = { w -> AdaptiveNlpEngine.scoreCandidate(prevWords, w) },
                    limit = 4
                )
                preds.addAll(smartPreds)

                val emojis = EmojiPredictor.predictEmoji(prefix)
                if (emojis.isNotEmpty()) {
                    preds.addAll(0, emojis)
                }
            } else {
                val lastWord = words.lastOrNull() ?: ""
                val adaptivePreds = AdaptiveNlpEngine.predictNext(words, 3)
                preds.addAll(adaptivePreds)

                if (preds.isEmpty()) {
                    val basePreds = PredictionEngine.getSuggestions("", 3).toMutableList()
                    if (basePreds.size < 3) {
                        basePreds.addAll(HinglishDictionary.suggest("", 3 - basePreds.size))
                    }
                    preds.addAll(basePreds)
                }

                val emojis = EmojiPredictor.predictEmoji(lastWord)
                if (emojis.isNotEmpty()) {
                    preds.addAll(0, emojis)
                }
            }

            if (gen == editGeneration.get()) {
                _suggestions.value = preds.distinct()
            }
        }
    }

    private fun handleQuickTextStickerCommit() {
        val ic = currentInputConnection ?: return
        val editorInfo = currentInputEditorInfo ?: return

        if (!TextStickerRenderer.supportsQuickMedia(editorInfo)) {
            android.widget.Toast.makeText(
                this,
                "App does not support stickers or images here",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        ic.finishComposingText()
        val extracted = try {
            ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)?.text?.toString()
        } catch (_: Exception) {
            null
        }

        val beforeStr: String
        val afterStr: String
        val textToRender: String
        if (!extracted.isNullOrEmpty()) {
            textToRender = extracted
            beforeStr = ic.getTextBeforeCursor(2000, 0)?.toString() ?: ""
            afterStr = ic.getTextAfterCursor(2000, 0)?.toString() ?: ""
        } else {
            beforeStr = ic.getTextBeforeCursor(500, 0)?.toString() ?: ""
            afterStr = ic.getTextAfterCursor(100, 0)?.toString() ?: ""
            textToRender = beforeStr + afterStr
        }

        if (textToRender.isBlank()) {
            android.widget.Toast.makeText(this, "Type some text first", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        serviceScope.launch {
            val success = CommitContentHelper.commitTextAsMedia(
                this@KiypIME,
                ic,
                editorInfo,
                textToRender
            )
            if (success) {
                val conn = currentInputConnection
                if (conn != null) {
                    conn.beginBatchEdit()
                    val latestBeforeLen = conn.getTextBeforeCursor(2000, 0)?.length ?: beforeStr.length
                    val latestAfterLen = conn.getTextAfterCursor(2000, 0)?.length ?: afterStr.length
                    if (latestBeforeLen > 0 || latestAfterLen > 0) {
                        conn.deleteSurroundingText(latestBeforeLen, latestAfterLen)
                    }
                    conn.endBatchEdit()
                }
                currentTypedWord.setLength(0)
                lastAutoCorrectOriginal = null
                lastAutoCorrectCommitted = null
                lastSwipedCommittedText = null
                lastSwipeAlternatives = emptyList()
                consumeLatestClip()
                updateSuggestions(debounceMs = 0L)
            }
        }
    }

    private fun moveCursorBy(delta: Int) {
        if (delta == 0) return
        editGeneration.incrementAndGet()
        currentTypedWord.setLength(0)
        lastAutoCorrectOriginal = null
        lastAutoCorrectCommitted = null
        val ic = currentInputConnection ?: return
        ic.finishComposingText()
        val extracted = try {
            ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        } catch (_: Exception) {
            null
        }
        if (extracted != null && extracted.selectionStart >= 0 && extracted.selectionEnd >= 0) {
            val len = extracted.text?.length ?: 0
            val current = extracted.selectionEnd
            val target = (current + delta).coerceIn(0, len)
            ic.setSelection(target, target)
        } else {
            val keyCode = if (delta > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            val steps = kotlin.math.abs(delta).coerceAtMost(8)
            repeat(steps) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            }
        }
    }

    private fun handleBackspaceSwipeSelect(wordCount: Int) {
        val ic = currentInputConnection ?: return
        if (backspaceSwipeSnapshotText == null) {
            ic.finishComposingText()
            val extracted = try {
                ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
            } catch (_: Exception) {
                null
            }
            if (extracted != null && extracted.selectionStart >= 0 && extracted.text != null) {
                val anchor = extracted.selectionStart.coerceIn(0, extracted.text.length)
                val startWindow = (anchor - 500).coerceAtLeast(0)
                backspaceSwipeSnapshotText = extracted.text.subSequence(startWindow, anchor).toString()
                backspaceSwipeAnchorEnd = anchor
            } else {
                backspaceSwipeSnapshotText = ic.getTextBeforeCursor(500, 0)?.toString() ?: ""
                backspaceSwipeAnchorEnd = -1
            }
        }

        val snapshot = backspaceSwipeSnapshotText ?: ""
        val selectedChars = BackspaceWordSelector.computeBackwardSelectionLength(snapshot, wordCount)
        backspaceSwipeSelectedChars = selectedChars

        if (wordCount > 0 && selectedChars > 0) {
            if (backspaceSwipeAnchorEnd >= 0) {
                val selStart = (backspaceSwipeAnchorEnd - selectedChars).coerceAtLeast(0)
                ic.setSelection(selStart, backspaceSwipeAnchorEnd)
            }
        } else {
            if (backspaceSwipeAnchorEnd >= 0) {
                ic.setSelection(backspaceSwipeAnchorEnd, backspaceSwipeAnchorEnd)
            }
        }
    }

    private fun handleBackspaceSwipeCommit(confirm: Boolean) {
        val ic = currentInputConnection
        val selectedChars = backspaceSwipeSelectedChars
        val anchorEnd = backspaceSwipeAnchorEnd

        backspaceSwipeSnapshotText = null
        backspaceSwipeAnchorEnd = -1
        backspaceSwipeSelectedChars = 0

        if (ic == null) return
        if (confirm && selectedChars > 0) {
            editGeneration.incrementAndGet()
            currentTypedWord.setLength(0)
            lastAutoCorrectOriginal = null
            lastAutoCorrectCommitted = null
            lastSwipedCommittedText = null
            lastSwipeAlternatives = emptyList()
            consumeLatestClip()
            if (anchorEnd >= 0) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(selectedChars, 0)
            }
            updateSuggestions(debounceMs = 0L)
        } else if (anchorEnd >= 0) {
            ic.setSelection(anchorEnd, anchorEnd)
        }
    }

    override fun onDestroy() {
        swipeDecodeJob?.cancel()
        suggestionJob?.cancel()
        windowThemeJob?.cancel()
        serviceScope.cancel()
        clipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        screenshotObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (e: Exception) {}
        }
        super.onDestroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
