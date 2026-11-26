package com.kiyp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.data.nlp.KeyboardGeometry
import com.kiyp.app.data.nlp.Point2D
import com.kiyp.app.data.sticker.TextStickerRenderer
import com.kiyp.app.data.translate.TranslationEngine
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme
import kotlin.math.roundToInt

private data class KeyPreviewState(
    val label: String,
    val windowRect: Rect
)

private data class EnterActionOverlayState(
    val hovered: Boolean,
    val windowRect: Rect
)

@Composable
fun KeyboardView(
    onTextCommit: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onImageCommit: (String) -> Unit,
    onSuggestionCommit: (String) -> Unit = {},
    onComposingText: (String) -> Unit = {},
    onFinishComposing: () -> Unit = {},
    onSwipeCommit: (List<Point2D>, ShiftState) -> Unit = { _, _ -> },
    onSwipeLivePreview: (List<Point2D>, ShiftState) -> Unit = { _, _ -> },
    onEnterSwipeUpSticker: () -> Unit = {},
    onCursorMove: (Int) -> Unit = {},
    onBackspaceSwipeSelect: (Int) -> Unit = {},
    onBackspaceSwipeCommit: (Boolean) -> Unit = {},
    onAnyKeyTapOverride: ((KeyData) -> Unit)? = null,
    targetPackageName: String? = null,
    swipePreviewWord: String? = null,
    keyboardGeometry: KeyboardGeometry = remember { KeyboardGeometry() },
    suggestions: List<String> = listOf("I", "The", "We"),
    latestClip: String? = null,
    onClearLatestClip: () -> Unit = {},
    hasText: Boolean = false,
    baseTheme: KiypTheme,
    resetSessionEvent: Long = 0L,
    onThemeUpdated: (KiypTheme) -> Unit = {}
) {
    var keyboardState by remember { mutableStateOf(KeyboardState()) }

    LaunchedEffect(resetSessionEvent) {
        if (resetSessionEvent > 0L) {
            TranslationEngine.cancelPending()
            onFinishComposing()
            keyboardState = KeyboardState(
                inputMode = InputMode.TEXT,
                layoutType = LayoutType.ALPHABET,
                shiftState = ShiftState.LOWER
            )
        }
    }

    var wasTranslateMode by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardState.inputMode) {
        if (wasTranslateMode && keyboardState.inputMode != InputMode.TRANSLATE) {
            TranslationEngine.cancelPending()
            onFinishComposing()
            if (keyboardState.translatorText.isNotEmpty()) {
                keyboardState = keyboardState.copy(translatorText = "")
            }
        }
        wasTranslateMode = (keyboardState.inputMode == InputMode.TRANSLATE)
    }

    var resizeKeyHeightDp by remember(baseTheme.keyHeightDp) { mutableStateOf(baseTheme.keyHeightDp) }
    var resizeWidthFraction by remember(baseTheme.keyboardWidthFraction) { mutableStateOf(baseTheme.keyboardWidthFraction) }

    val theme = if (keyboardState.inputMode == InputMode.RESIZE) {
        baseTheme.copy(
            keyHeightDp = resizeKeyHeightDp,
            keyboardWidthFraction = resizeWidthFraction
        )
    } else {
        baseTheme
    }

    val latestKeyboardState by rememberUpdatedState(keyboardState)
    val latestOnTextCommit by rememberUpdatedState(onTextCommit)
    val latestOnBackspace by rememberUpdatedState(onBackspace)
    val latestOnEnter by rememberUpdatedState(onEnter)
    val latestOnComposingText by rememberUpdatedState(onComposingText)
    val latestOnFinishComposing by rememberUpdatedState(onFinishComposing)
    val latestOnClearLatestClip by rememberUpdatedState(onClearLatestClip)
    val latestOnCursorMove by rememberUpdatedState(onCursorMove)
    val latestOnBackspaceSwipeSelect by rememberUpdatedState(onBackspaceSwipeSelect)
    val latestOnBackspaceSwipeCommit by rememberUpdatedState(onBackspaceSwipeCommit)
    val latestOnAnyKeyTapOverride by rememberUpdatedState(onAnyKeyTapOverride)

    val handleKeyPress: (KeyData) -> Unit = remember {
        { key ->
            val override = latestOnAnyKeyTapOverride
            if (override != null) {
                override(key)
            } else {
                val state = latestKeyboardState
                when (key.action) {
                    KeyAction.INPUT_TEXT -> {
                        val rawText = if (state.shiftState != ShiftState.LOWER && state.layoutType == LayoutType.ALPHABET) {
                            key.text.uppercase()
                        } else {
                            key.text
                        }

                        if (state.inputMode == InputMode.TRANSLATE) {
                            val newTranslatorText = state.translatorText + rawText
                            keyboardState = state.copy(
                                translatorText = newTranslatorText,
                                shiftState = if (state.shiftState == ShiftState.UPPER) ShiftState.LOWER else state.shiftState
                            )
                            TranslationEngine.translate(newTranslatorText) { translated ->
                                latestOnComposingText(translated)
                            }
                        } else {
                            latestOnClearLatestClip()
                            latestOnTextCommit(rawText)
                            if (state.shiftState == ShiftState.UPPER) {
                                keyboardState = state.copy(shiftState = ShiftState.LOWER)
                            }
                        }
                    }
                    KeyAction.SPACE -> {
                        if (state.inputMode == InputMode.TRANSLATE) {
                            val newTranslatorText = state.translatorText + " "
                            keyboardState = state.copy(translatorText = newTranslatorText)
                            TranslationEngine.translate(newTranslatorText) { translated ->
                                latestOnComposingText(translated)
                            }
                        } else {
                            latestOnClearLatestClip()
                            latestOnTextCommit(" ")
                        }
                    }
                    KeyAction.COMMA -> {
                        if (state.inputMode == InputMode.TRANSLATE) {
                            val newTranslatorText = state.translatorText + ","
                            keyboardState = state.copy(translatorText = newTranslatorText)
                            TranslationEngine.translate(newTranslatorText) { translated ->
                                latestOnComposingText(translated)
                            }
                        } else {
                            latestOnTextCommit(",")
                        }
                    }
                    KeyAction.PERIOD -> {
                        if (state.inputMode == InputMode.TRANSLATE) {
                            val newTranslatorText = state.translatorText + "."
                            keyboardState = state.copy(translatorText = newTranslatorText)
                            TranslationEngine.translate(newTranslatorText) { translated ->
                                latestOnComposingText(translated)
                            }
                        } else {
                            latestOnTextCommit(".")
                        }
                    }
                    KeyAction.BACKSPACE -> {
                        if (state.inputMode == InputMode.TRANSLATE && state.translatorText.isNotEmpty()) {
                            val newTranslatorText = state.translatorText.dropLast(1)
                            keyboardState = state.copy(translatorText = newTranslatorText)
                            if (newTranslatorText.isEmpty()) {
                                TranslationEngine.cancelPending()
                                latestOnComposingText("")
                            } else {
                                TranslationEngine.translate(newTranslatorText) { translated ->
                                    latestOnComposingText(translated)
                                }
                            }
                        } else {
                            latestOnClearLatestClip()
                            latestOnBackspace()
                        }
                    }
                    KeyAction.ENTER -> {
                        if (state.inputMode == InputMode.TRANSLATE) {
                            val textToCommit = state.translatorText
                            keyboardState = state.copy(translatorText = "")
                            if (textToCommit.isNotEmpty()) {
                                TranslationEngine.translate(textToCommit, debounceMs = 0L) { translated ->
                                    latestOnComposingText(translated)
                                    latestOnFinishComposing()
                                    latestOnEnter()
                                }
                            } else {
                                latestOnFinishComposing()
                                latestOnEnter()
                            }
                        } else {
                            latestOnClearLatestClip()
                            latestOnEnter()
                        }
                    }
                    KeyAction.SHIFT -> {
                        keyboardState = state.copy(
                            shiftState = when (state.shiftState) {
                                ShiftState.LOWER -> ShiftState.UPPER
                                ShiftState.UPPER -> ShiftState.CAPS_LOCK
                                ShiftState.CAPS_LOCK -> ShiftState.LOWER
                            }
                        )
                    }
                    KeyAction.SWITCH_TO_NUMBERS -> keyboardState = state.copy(layoutType = LayoutType.NUMBERS)
                    KeyAction.SWITCH_TO_SYMBOLS -> keyboardState = state.copy(layoutType = LayoutType.SYMBOLS)
                    KeyAction.SWITCH_TO_ALPHABET -> keyboardState = state.copy(layoutType = LayoutType.ALPHABET)
                    KeyAction.SWITCH_TO_EMOJI -> {
                        keyboardState = state.copy(inputMode = InputMode.EMOJI)
                    }
                    else -> {}
                }
            }
        }
    }

    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableStateOf(0) }
    var activeKeyPreview by remember { mutableStateOf<KeyPreviewState?>(null) }
    var enterOverlayState by remember { mutableStateOf<EnterActionOverlayState?>(null) }
    val latestOnEnterSwipeUpSticker by rememberUpdatedState(onEnterSwipeUpSticker)

    LaunchedEffect(resetSessionEvent) {
        if (resetSessionEvent > 0L) {
            activeKeyPreview = null
            enterOverlayState = null
        }
    }

    val stableCursorMove: (Int) -> Unit = remember { { steps -> latestOnCursorMove(steps) } }
    val stableBackspaceSwipeSelect: (Int) -> Unit = remember { { count -> latestOnBackspaceSwipeSelect(count) } }
    val stableBackspaceSwipeCommit: (Boolean) -> Unit = remember { { confirm -> latestOnBackspaceSwipeCommit(confirm) } }

    val handleKeyPreviewChanged: (Boolean, String, Rect?) -> Unit = remember {
        { visible, label, rect ->
            activeKeyPreview = if (visible && rect != null) {
                KeyPreviewState(label, rect)
            } else {
                null
            }
        }
    }

    val handleEnterOverlayChanged: (Boolean, Boolean, Rect?) -> Unit = remember {
        { visible, hovered, rect ->
            enterOverlayState = if (visible && rect != null) {
                EnterActionOverlayState(hovered, rect)
            } else {
                null
            }
        }
    }

    val stableEnterSwipeUpAction: () -> Unit = remember {
        { latestOnEnterSwipeUpSticker() }
    }
    val noopEnterOverlay: (Boolean, Boolean, Rect?) -> Unit = remember { { _, _, _ -> } }

    val handleEmojiTap: (String) -> Unit = { emoji ->
        val newList = (keyboardState.selectedFusionEmojis + emoji).takeLast(2)
        keyboardState = keyboardState.copy(
            selectedFusionEmojis = newList
        )
        onTextCommit(emoji)
    }

    val sideMargin = theme.keyboardMarginHorizontalDp.dp
    val paddingMod = if (theme.isFloating) {
        Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
    } else if (theme.keyboardMarginHorizontalDp > 0f) {
        Modifier.padding(start = sideMargin, end = sideMargin)
    } else {
        Modifier
    }
    
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                if (pos != rootOffsetInWindow) rootOffsetInWindow = pos
                val w = coords.size.width
                if (w != rootWidthPx) rootWidthPx = w
            }
            .then(paddingMod)
    ) {
        val cornerShape = RoundedCornerShape(
            topStart = theme.cornerRadiusDp.dp,
            topEnd = theme.cornerRadiusDp.dp,
            bottomStart = if (theme.isFloating) theme.cornerRadiusDp.dp else 0.dp,
            bottomEnd = if (theme.isFloating) theme.cornerRadiusDp.dp else 0.dp
        )
        val bgModifier = Modifier
            .background(theme.backgroundColor.copy(alpha = theme.keyboardOpacity), cornerShape)
            .clip(cornerShape)

        Box(
            modifier = Modifier
                .fillMaxWidth(theme.keyboardWidthFraction)
                .align(Alignment.BottomCenter)
                .wrapContentHeight()
                .then(bgModifier)
        ) {
            if (theme.backgroundImageUri != null) {
                coil.compose.AsyncImage(
                    model = theme.backgroundImageUri,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    alpha = theme.keyboardOpacity
                )
            }
            
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
        
        // Translator text preview strip (moved ABOVE toolbar)
        if (keyboardState.inputMode == InputMode.TRANSLATE) {
            val cursorVisible by androidx.compose.runtime.produceState(initialValue = true) {
                while (true) {
                    kotlinx.coroutines.delay(500)
                    value = !value
                }
            }
            val isDownloading by TranslationEngine.isDownloadingModel.collectAsState()
            
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                color = theme.specialKeyColor.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                    // Top Row: Lang1 <-> Lang2 | Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        var sourceExpanded by remember { mutableStateOf(false) }
                        var targetExpanded by remember { mutableStateOf(false) }
                        
                        Box {
                            androidx.compose.material3.TextButton(onClick = { sourceExpanded = true }) {
                                androidx.compose.material3.Text(keyboardState.sourceLanguage, color = theme.keyTextColor)
                            }
                            androidx.compose.material3.DropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                                TranslationEngine.availableLanguages.keys.forEach { lang ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { androidx.compose.material3.Text(lang) },
                                        onClick = { 
                                            keyboardState = keyboardState.copy(sourceLanguage = lang)
                                            sourceExpanded = false
                                            TranslationEngine.prepareTranslator(lang, keyboardState.targetLanguage)
                                        }
                                    )
                                }
                            }
                        }
                        
                        androidx.compose.material3.IconButton(onClick = { 
                            val newSource = keyboardState.targetLanguage
                            val newTarget = keyboardState.sourceLanguage
                            keyboardState = keyboardState.copy(
                                sourceLanguage = newSource, 
                                targetLanguage = newTarget
                            )
                            TranslationEngine.prepareTranslator(newSource, newTarget)
                        }) {
                            androidx.compose.material3.Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap", tint = theme.keyTextColor)
                        }
                        
                        Box {
                            androidx.compose.material3.TextButton(onClick = { targetExpanded = true }) {
                                androidx.compose.material3.Text(keyboardState.targetLanguage, color = theme.keyTextColor)
                            }
                            androidx.compose.material3.DropdownMenu(expanded = targetExpanded, onDismissRequest = { targetExpanded = false }) {
                                TranslationEngine.availableLanguages.keys.forEach { lang ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { androidx.compose.material3.Text(lang) },
                                        onClick = { 
                                            keyboardState = keyboardState.copy(targetLanguage = lang)
                                            targetExpanded = false
                                            TranslationEngine.prepareTranslator(keyboardState.sourceLanguage, lang)
                                        }
                                    )
                                }
                            }
                        }
                        
                        if (isDownloading) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp).padding(4.dp), color = theme.accentColor, strokeWidth = 2.dp)
                        }
                        
                        Spacer(modifier = Modifier.weight(1f))
                        
                        androidx.compose.material3.IconButton(onClick = { 
                            TranslationEngine.cancelPending()
                            onFinishComposing()
                            keyboardState = keyboardState.copy(inputMode = InputMode.TEXT, translatorText = "") 
                        }) {
                            androidx.compose.material3.Icon(Icons.Outlined.Close, contentDescription = "Close", tint = theme.keyTextColor)
                        }
                    }
                    
                    // Bottom Row: Text input display with cursor
                    val displayText = if (keyboardState.translatorText.isEmpty()) "Translate..." else keyboardState.translatorText
                    val cursorStr = if (cursorVisible) "|" else " "
                    
                    androidx.compose.material3.Text(
                        text = displayText + cursorStr,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = if (keyboardState.translatorText.isEmpty()) theme.hintColor else theme.keyTextColor,
                        fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp),
                        maxLines = 2
                    )
                }
            }
        }

        if (theme.toolbarEnabled) {
            // Toolbar
            KeyboardToolbar(
                keyboardState = keyboardState.copy(suggestions = suggestions),
                theme = theme,
                latestClip = latestClip,
                hasText = hasText,
                onStateChanged = { newState ->
                    keyboardState = newState
                },
                onSuggestionCommit = { word ->
                    onSuggestionCommit(word)
                    onClearLatestClip()
                }
            )
        }

        when (keyboardState.inputMode) {
            InputMode.TEXT, InputMode.RESIZE -> {
                val rows = when (keyboardState.layoutType) {
                    LayoutType.ALPHABET -> if (theme.showNumberRow) {
                        listOf(KeyboardLayouts.numberHeaderRow) + KeyboardLayouts.qwertyRows
                    } else {
                        KeyboardLayouts.qwertyRows
                    }
                    LayoutType.NUMBERS -> KeyboardLayouts.numberRows
                    LayoutType.SYMBOLS -> KeyboardLayouts.symbolRows
                }

                val keyRowHeight = (theme.keyHeightDp + theme.keySpacingDp).dp

                var gridOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
                val keyWindowRects = remember { HashMap<Char, Rect>(32) }
                // Plain list + draw-only tick keeps Canvas at 60/120fps with ZERO recompositions
                val activeSwipePoints = remember { ArrayList<Offset>(64) }
                var trailTick by remember { mutableStateOf(0) }
                var isSwiping by remember { mutableStateOf(false) }

                val currentShiftState by rememberUpdatedState(keyboardState.shiftState)
                val currentInputMode by rememberUpdatedState(keyboardState.inputMode)
                val currentLayoutType by rememberUpdatedState(keyboardState.layoutType)
                val latestOnSwipeCommit by rememberUpdatedState(onSwipeCommit)
                val latestOnSwipeLivePreview by rememberUpdatedState(onSwipeLivePreview)
                val noopKeyPress: (KeyData) -> Unit = remember { {} }
                val effectiveKeyPress = if (keyboardState.inputMode == InputMode.RESIZE) noopKeyPress else handleKeyPress

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            val newOffset = coords.positionInWindow()
                            if (newOffset != gridOffsetInWindow) {
                                gridOffsetInWindow = newOffset
                                for ((ch, rect) in keyWindowRects) {
                                    keyboardGeometry.updateKey(
                                        char = ch,
                                        left = rect.left - newOffset.x,
                                        top = rect.top - newOffset.y,
                                        right = rect.right - newOffset.x,
                                        bottom = rect.bottom - newOffset.y
                                    )
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                if (currentInputMode != InputMode.TEXT || currentLayoutType != LayoutType.ALPHABET) {
                                    return@awaitEachGesture
                                }
                                if (currentEvent.changes.count { it.pressed } > 1) {
                                    return@awaitEachGesture
                                }
                                val startPos = down.position
                                if (!keyboardGeometry.isPointOnAlphabetKey(startPos.x, startPos.y)) {
                                    return@awaitEachGesture
                                }

                                val swipeThreshold = viewConfiguration.touchSlop * 1.6f
                                var swipingActive = false
                                var lastPreviewTime = 0L
                                activeSwipePoints.clear()
                                activeSwipePoints.add(startPos)

                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    // Multi-touch fast typing: if a second thumb touches down before swipe starts, abort swipe immediately
                                    if (!swipingActive && event.changes.count { it.pressed } > 1) {
                                        activeSwipePoints.clear()
                                        trailTick = 0
                                        isSwiping = false
                                        return@awaitEachGesture
                                    }

                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break

                                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                        if (swipingActive) {
                                            change.consume()
                                            val path2D = activeSwipePoints.map { Point2D(it.x, it.y) }
                                            latestOnSwipeCommit(path2D, currentShiftState)
                                            if (currentShiftState == ShiftState.UPPER) {
                                                keyboardState = keyboardState.copy(shiftState = ShiftState.LOWER)
                                            }
                                        }
                                        activeSwipePoints.clear()
                                        trailTick = 0
                                        isSwiping = false
                                        break
                                    }

                                    val pos = change.position
                                    if (!swipingActive && (pos - startPos).getDistance() >= swipeThreshold) {
                                        swipingActive = true
                                        isSwiping = true
                                        activeKeyPreview = null
                                    }

                                    if (swipingActive) {
                                        change.consume()
                                        val lastPt = activeSwipePoints.last()
                                        if ((pos - lastPt).getDistance() >= 4f) {
                                            activeSwipePoints.add(pos)
                                            trailTick++

                                            val now = System.currentTimeMillis()
                                            if (now - lastPreviewTime >= 75L && activeSwipePoints.size >= 4) {
                                                lastPreviewTime = now
                                                val path2D = activeSwipePoints.map { Point2D(it.x, it.y) }
                                                latestOnSwipeLivePreview(path2D, currentShiftState)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = theme.keyboardMarginHorizontalDp.dp, vertical = 4.dp)
                    ) {
                        rows.forEach { rowKeys ->
                            val firstKey = rowKeys.firstOrNull()
                            val isAlphabet = keyboardState.layoutType == LayoutType.ALPHABET
                            val isNumberRow = isAlphabet && firstKey?.text == "1"
                            val isQwertyRow = isAlphabet && firstKey?.text == "q"
                            val isAsdfRow = isAlphabet && firstKey?.text == "a"
                            val isZxcvRow = isAlphabet && firstKey?.action == KeyAction.SHIFT
                            val isBottomRow = firstKey?.action == KeyAction.SWITCH_TO_NUMBERS ||
                                firstKey?.action == KeyAction.SWITCH_TO_ALPHABET

                            val rowWidthFraction = when {
                                isNumberRow -> theme.effectiveNumberRowWidth()
                                isQwertyRow -> theme.effectiveQwertyRowWidth()
                                isAsdfRow -> theme.effectiveAsdfRowWidth()
                                isZxcvRow -> theme.effectiveZxcvRowWidth()
                                isBottomRow -> theme.effectiveBottomRowWidth()
                                else -> 1.0f
                            }
                            val adaptiveWeights = remember(rowKeys, theme, isZxcvRow) {
                                KeyboardLayouts.computeAdaptiveRowWeights(
                                    rowKeys = rowKeys,
                                    theme = theme,
                                    isAlphabetZxcvRow = isZxcvRow
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(keyRowHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth(rowWidthFraction)
                                        .fillMaxHeight()
                                ) {
                                    rowKeys.forEachIndexed { keyIdx, key ->
                                        val onPosCallback: (Rect) -> Unit = remember(key.text, key.action, keyboardState.layoutType) {
                                            { windowRect ->
                                                if (currentLayoutType == LayoutType.ALPHABET &&
                                                    key.action == KeyAction.INPUT_TEXT &&
                                                    key.text.length == 1
                                                ) {
                                                    val ch = key.text[0].lowercaseChar()
                                                    if (ch in 'a'..'z') {
                                                        keyWindowRects[ch] = windowRect
                                                        keyboardGeometry.updateKey(
                                                            char = ch,
                                                            left = windowRect.left - gridOffsetInWindow.x,
                                                            top = windowRect.top - gridOffsetInWindow.y,
                                                            right = windowRect.right - gridOffsetInWindow.x,
                                                            bottom = windowRect.bottom - gridOffsetInWindow.y
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        val isCustomizingKeys = onAnyKeyTapOverride != null
                                        KeyComposable(
                                            keyData = key,
                                            shiftState = keyboardState.shiftState,
                                            theme = theme,
                                            modifier = Modifier.weight(adaptiveWeights[keyIdx]),
                                            onKeyPress = effectiveKeyPress,
                                            onKeyPositioned = onPosCallback,
                                            onKeyPreviewChanged = handleKeyPreviewChanged,
                                            onEnterOverlayChanged = if (!isCustomizingKeys && key.action == KeyAction.ENTER && keyboardState.inputMode == InputMode.TEXT) {
                                                handleEnterOverlayChanged
                                            } else {
                                                noopEnterOverlay
                                            },
                                            onEnterSwipeUpAction = stableEnterSwipeUpAction,
                                            onCursorMove = if (!isCustomizingKeys && key.action == KeyAction.SPACE) stableCursorMove else { _ -> },
                                            onBackspaceSwipeSelect = if (!isCustomizingKeys && key.action == KeyAction.BACKSPACE) stableBackspaceSwipeSelect else { _ -> },
                                            onBackspaceSwipeCommit = if (!isCustomizingKeys && key.action == KeyAction.BACKSPACE) stableBackspaceSwipeCommit else { _ -> }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Draw-phase-only Bezier Swipe Trail Overlay (zero recomposition per move frame)
                    SwipeTrailOverlay(
                        points = activeSwipePoints,
                        trailTickProvider = { trailTick },
                        accentColor = theme.accentColor,
                        modifier = Modifier.matchParentSize()
                    )

                    // Live Swiped Word Preview Chip
                    if (isSwiping && !swipePreviewWord.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = theme.popupColor.copy(alpha = 0.95f),
                            shadowElevation = 4.dp
                        ) {
                            BasicText(
                                text = swipePreviewWord,
                                style = TextStyle(
                                    color = theme.popupTextColor,
                                    fontSize = 15.sp,
                                    fontFamily = GoogleSansText
                                ),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            InputMode.EMOJI -> {
                EmojiPanel(
                    keyboardState = keyboardState,
                    theme = theme,
                    onEmojiTap = handleEmojiTap,
                    onEmojiLongPress = { },
                    onClearFusion = {
                        keyboardState = keyboardState.copy(selectedFusionEmojis = emptyList())
                    },
                    onImageCommit = { url ->
                        onImageCommit(url)
                        keyboardState = keyboardState.copy(selectedFusionEmojis = emptyList())
                    },
                    onSwitchToAlphabet = {
                        keyboardState = keyboardState.copy(inputMode = InputMode.TEXT, layoutType = LayoutType.ALPHABET)
                    },
                    onBackspace = onBackspace
                )
            }
            InputMode.CLIPBOARD -> {
                ClipboardPanel(
                    theme = theme,
                    onClipTap = { text ->
                        if (text.startsWith("image://")) {
                            onSuggestionCommit(text)
                        } else {
                            onTextCommit(text)
                        }
                        keyboardState = keyboardState.copy(inputMode = InputMode.TEXT, layoutType = LayoutType.ALPHABET)
                    },
                    onBackTap = {
                        keyboardState = keyboardState.copy(inputMode = InputMode.TEXT, layoutType = LayoutType.ALPHABET)
                    }
                )
            }
            InputMode.STICKER -> {
                val context = androidx.compose.ui.platform.LocalContext.current
                StickerPanel(
                    theme = theme,
                    onSwitchToAlphabet = {
                        keyboardState = keyboardState.copy(inputMode = InputMode.TEXT, layoutType = LayoutType.ALPHABET)
                    },
                    onCreateStickerClick = {
                        val intent = android.content.Intent(context, com.kiyp.app.StickerPickerActivity::class.java)
                        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        context.startActivity(intent)
                    },
                    onStickerClick = { uri -> onImageCommit(uri.toString()) }
                )
            }
            InputMode.TRANSLATE -> {
                val rows = when (keyboardState.layoutType) {
                    LayoutType.ALPHABET -> if (theme.showNumberRow) {
                        listOf(KeyboardLayouts.numberHeaderRow) + KeyboardLayouts.qwertyRows
                    } else {
                        KeyboardLayouts.qwertyRows
                    }
                    LayoutType.NUMBERS -> KeyboardLayouts.numberRows
                    LayoutType.SYMBOLS -> KeyboardLayouts.symbolRows
                }
                val keyRowHeight = (theme.keyHeightDp + theme.keySpacingDp).dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    rows.forEach { rowKeys ->
                        val firstKey = rowKeys.firstOrNull()
                        val isAlphabet = keyboardState.layoutType == LayoutType.ALPHABET
                        val rowWidthFraction = when {
                            isAlphabet && firstKey?.text == "1" -> theme.effectiveNumberRowWidth()
                            isAlphabet && firstKey?.text == "q" -> theme.effectiveQwertyRowWidth()
                            isAlphabet && firstKey?.text == "a" -> theme.effectiveAsdfRowWidth()
                            isAlphabet && firstKey?.action == KeyAction.SHIFT -> theme.effectiveZxcvRowWidth()
                            firstKey?.action == KeyAction.SWITCH_TO_NUMBERS || firstKey?.action == KeyAction.SWITCH_TO_ALPHABET -> theme.effectiveBottomRowWidth()
                            else -> 1.0f
                        }
                        val isZxcvRow = isAlphabet && firstKey?.action == KeyAction.SHIFT
                        val adaptiveWeights = remember(rowKeys, theme, isZxcvRow) {
                            KeyboardLayouts.computeAdaptiveRowWeights(rowKeys, theme, isZxcvRow)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(keyRowHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth(rowWidthFraction)
                                    .fillMaxHeight()
                            ) {
                                rowKeys.forEachIndexed { keyIdx, key ->
                                    KeyComposable(
                                        keyData = key,
                                        shiftState = keyboardState.shiftState,
                                        theme = theme,
                                        modifier = Modifier.weight(adaptiveWeights[keyIdx]),
                                        onKeyPress = handleKeyPress,
                                        onKeyPreviewChanged = handleKeyPreviewChanged,
                                        onCursorMove = if (key.action == KeyAction.SPACE) stableCursorMove else { _ -> }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        } // End of Column
        } // End of bg Box
        
        // Add Resize Overlay ON TOP of everything (Inside root Box)
        if (keyboardState.inputMode == InputMode.RESIZE) {
            Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f))) {
                // Top Drag Handle (Adjust Height)
                Box(modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeKeyHeightDp -= (dragAmount.y / 4f)
                            if (resizeKeyHeightDp < 30f) resizeKeyHeightDp = 30f
                            if (resizeKeyHeightDp > 120f) resizeKeyHeightDp = 120f
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(40.dp).height(4.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape))
                }
                
                // Right Drag Handle (Adjust Width)
                Box(modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeWidthFraction += (dragAmount.x / 1000f)
                            if (resizeWidthFraction < 0.5f) resizeWidthFraction = 0.5f
                            if (resizeWidthFraction > 1.0f) resizeWidthFraction = 1.0f
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(4.dp).height(40.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape))
                }
                
                // Left Drag Handle (Adjust Width)
                Box(modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeWidthFraction -= (dragAmount.x / 1000f)
                            if (resizeWidthFraction < 0.5f) resizeWidthFraction = 0.5f
                            if (resizeWidthFraction > 1.0f) resizeWidthFraction = 1.0f
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(4.dp).height(40.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape))
                }

                // Save & Customize Layout Controls
                val resizeCtx = androidx.compose.ui.platform.LocalContext.current
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            onThemeUpdated(theme)
                            keyboardState = keyboardState.copy(inputMode = InputMode.TEXT)
                        },
                        modifier = Modifier.background(theme.accentColor, CircleShape)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = "Save Size", tint = Color.White)
                    }

                    androidx.compose.material3.TextButton(
                        onClick = {
                            onThemeUpdated(theme)
                            keyboardState = keyboardState.copy(inputMode = InputMode.TEXT)
                            val intent = android.content.Intent(resizeCtx, com.kiyp.app.MainActivity::class.java).apply {
                                putExtra("open_tab", 2)
                                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                            }
                            resizeCtx.startActivity(intent)
                        },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    ) {
                        BasicText(
                            text = "Rows & Keys",
                            style = TextStyle(color = Color.White, fontSize = 12.sp, fontFamily = GoogleSansText)
                        )
                    }
                }
            }
        }

        // Single in-window key preview bubble (zero WindowManager.addView overhead)
        activeKeyPreview?.let { preview ->
            KeyPreviewOverlay(
                label = preview.label,
                keyWindowRect = preview.windowRect,
                rootOffsetInWindow = rootOffsetInWindow,
                rootWidthPx = rootWidthPx,
                theme = theme
            )
        }

        // Quick Sticker floating pill triggered by holding Enter and sliding upward
        enterOverlayState?.let { overlay ->
            EnterFloatingActionOverlay(
                isHovered = overlay.hovered,
                isInstagram = TextStickerRenderer.isInstagramPackage(targetPackageName),
                enterWindowRect = overlay.windowRect,
                rootOffsetInWindow = rootOffsetInWindow,
                rootWidthPx = rootWidthPx,
                theme = theme
            )
        }
    } // End of root Box
}

@Composable
private fun EnterFloatingActionOverlay(
    isHovered: Boolean,
    isInstagram: Boolean,
    enterWindowRect: Rect,
    rootOffsetInWindow: Offset,
    rootWidthPx: Int,
    theme: KiypTheme
) {
    val density = LocalDensity.current
    val pillWidthPx = with(density) { 108.dp.roundToPx() }
    val pillHeightPx = with(density) { 42.dp.roundToPx() }
    val gapPx = with(density) { 12.dp.roundToPx() }
    val edgeMarginPx = with(density) { 8.dp.roundToPx() }

    val centerX = ((enterWindowRect.left + enterWindowRect.right) * 0.5f) - rootOffsetInWindow.x
    val maxX = if (rootWidthPx > pillWidthPx + edgeMarginPx) rootWidthPx - pillWidthPx - edgeMarginPx else Int.MAX_VALUE
    val xPx = (centerX - pillWidthPx * 0.5f).roundToInt().coerceIn(edgeMarginPx, maxX)
    val yPx = (enterWindowRect.top - rootOffsetInWindow.y - pillHeightPx - gapPx).roundToInt().coerceAtLeast(4)

    val bgColor = if (isHovered) theme.accentColor else theme.popupColor
    val contentColor = if (isHovered) Color.White else theme.popupTextColor
    val scale = if (isHovered) 1.08f else 1.0f
    val label = if (isInstagram) "Image" else "Sticker"
    val icon = if (isInstagram) Icons.Outlined.Image else Icons.Outlined.AutoAwesome

    Surface(
        shape = RoundedCornerShape(21.dp),
        color = bgColor,
        shadowElevation = if (isHovered) 10.dp else 5.dp,
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(108.dp, 42.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            BasicText(
                text = label,
                style = TextStyle(
                    color = contentColor,
                    fontSize = 14.sp,
                    fontFamily = GoogleSansText,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun SwipeTrailOverlay(
    points: List<Offset>,
    trailTickProvider: () -> Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val trailPath = remember { Path() }
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val tick = trailTickProvider()
        val count = points.size
        if (tick <= 0 || count < 2) return@Canvas

        trailPath.rewind()
        val startIdx = (count - 48).coerceAtLeast(0)
        val first = points[startIdx]
        trailPath.moveTo(first.x, first.y)
        for (i in (startIdx + 1) until count) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = (prev.x + curr.x) * 0.5f
            val midY = (prev.y + curr.y) * 0.5f
            trailPath.quadraticBezierTo(prev.x, prev.y, midX, midY)
        }
        val last = points[count - 1]
        trailPath.lineTo(last.x, last.y)

        drawPath(
            path = trailPath,
            color = accentColor.copy(alpha = 0.25f),
            style = Stroke(
                width = 14.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            path = trailPath,
            color = accentColor.copy(alpha = 0.90f),
            style = Stroke(
                width = 5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun KeyPreviewOverlay(
    label: String,
    keyWindowRect: Rect,
    rootOffsetInWindow: Offset,
    rootWidthPx: Int,
    theme: KiypTheme
) {
    val density = LocalDensity.current
    val bubbleWidthPx = with(density) { 52.dp.roundToPx() }
    val bubbleHeightPx = with(density) { 58.dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }

    val centerX = ((keyWindowRect.left + keyWindowRect.right) * 0.5f) - rootOffsetInWindow.x
    val maxX = if (rootWidthPx > bubbleWidthPx) rootWidthPx - bubbleWidthPx else Int.MAX_VALUE
    val xPx = (centerX - bubbleWidthPx * 0.5f).roundToInt().coerceIn(0, maxX)
    val yPx = (keyWindowRect.top - rootOffsetInWindow.y - bubbleHeightPx - gapPx).roundToInt().coerceAtLeast(0)

    val shape = remember(theme.cornerRadiusDp) { RoundedCornerShape(theme.cornerRadiusDp.dp) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(52.dp, 58.dp)
            .shadow(
                elevation = 3.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.14f)
            )
            .background(theme.popupColor, shape)
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = theme.popupTextColor,
                fontSize = 26.sp,
                fontFamily = GoogleSansText,
                fontWeight = FontWeight.Thin
            )
        )
    }
}
