package com.kiyp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.data.nlp.KeyboardGeometry
import com.kiyp.app.data.nlp.Point2D
import com.kiyp.app.data.sticker.TextStickerRenderer
import com.kiyp.app.data.translate.TranslationEngine
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.util.FeedbackHelper
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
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
    val latestOnSwipeCommit by rememberUpdatedState(onSwipeCommit)
    val latestOnSwipeLivePreview by rememberUpdatedState(onSwipeLivePreview)
    val latestOnEnterSwipeUpSticker by rememberUpdatedState(onEnterSwipeUpSticker)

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
                    else -> keyboardState = state
                }
            }
        }
    }

    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableStateOf(0) }
    // Isolated overlay state holders prevent recomposing the 35-key grid on key tap
    val previewStateHolder = remember { mutableStateOf<KeyPreviewState?>(null) }
    val enterOverlayHolder = remember { mutableStateOf<EnterActionOverlayState?>(null) }

    LaunchedEffect(resetSessionEvent) {
        if (resetSessionEvent > 0L) {
            previewStateHolder.value = null
            enterOverlayHolder.value = null
        }
    }

    val stableCursorMove: (Int) -> Unit = remember { { steps -> latestOnCursorMove(steps) } }
    val stableBackspaceSwipeSelect: (Int) -> Unit = remember { { count -> latestOnBackspaceSwipeSelect(count) } }
    val stableBackspaceSwipeCommit: (Boolean) -> Unit = remember { { confirm -> latestOnBackspaceSwipeCommit(confirm) } }
    val stableEnterSwipeUpAction: () -> Unit = remember { { latestOnEnterSwipeUpSticker() } }
    val stableSwipeCommit: (List<Point2D>, ShiftState) -> Unit = remember {
        { points, shift ->
            latestOnSwipeCommit(points, shift)
            if (latestKeyboardState.shiftState == ShiftState.UPPER) {
                keyboardState = latestKeyboardState.copy(shiftState = ShiftState.LOWER)
            }
        }
    }
    val stableSwipeLivePreview: (List<Point2D>, ShiftState) -> Unit = remember {
        { points, shift -> latestOnSwipeLivePreview(points, shift) }
    }

    val handleKeyPreviewChanged: (Boolean, String, Rect?) -> Unit = remember {
        { visible, label, rect ->
            previewStateHolder.value = if (visible && rect != null) {
                KeyPreviewState(label, rect)
            } else {
                null
            }
        }
    }

    val handleEnterOverlayChanged: (Boolean, Boolean, Rect?) -> Unit = remember {
        { visible, hovered, rect ->
            enterOverlayHolder.value = if (visible && rect != null) {
                EnterActionOverlayState(hovered, rect)
            } else {
                null
            }
        }
    }

    val handleEmojiTap: (String) -> Unit = remember {
        { emoji ->
            val state = latestKeyboardState
            val newList = (state.selectedFusionEmojis + emoji).takeLast(2)
            keyboardState = state.copy(selectedFusionEmojis = newList)
            latestOnTextCommit(emoji)
        }
    }

    val suggestionsData = remember(suggestions) { SuggestionStripData(suggestions) }

    val sideMargin = theme.keyboardMarginHorizontalDp.dp
    val paddingMod = if (theme.isFloating) {
        Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
    } else if (theme.keyboardMarginHorizontalDp > 0f) {
        Modifier.padding(start = sideMargin, end = sideMargin)
    } else {
        Modifier
    }

    Box(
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
                if (keyboardState.inputMode == InputMode.TRANSLATE) {
                    TranslatorHeaderStrip(
                        keyboardState = keyboardState,
                        theme = theme,
                        onStateChanged = { keyboardState = it },
                        onFinishComposing = onFinishComposing
                    )
                }

                if (theme.toolbarEnabled) {
                    KeyboardToolbar(
                        keyboardState = keyboardState,
                        suggestionsData = suggestionsData,
                        theme = theme,
                        latestClip = latestClip,
                        hasText = hasText,
                        onStateChanged = { newState -> keyboardState = newState },
                        onSuggestionCommit = { word ->
                            onSuggestionCommit(word)
                            onClearLatestClip()
                        }
                    )
                }

                when (keyboardState.inputMode) {
                    InputMode.TEXT, InputMode.RESIZE -> {
                        InteractiveKeyGrid(
                            inputMode = keyboardState.inputMode,
                            layoutType = keyboardState.layoutType,
                            shiftState = keyboardState.shiftState,
                            theme = theme,
                            horizontalPadding = theme.keyboardMarginHorizontalDp.dp,
                            isCustomizingKeys = onAnyKeyTapOverride != null,
                            keyboardGeometry = keyboardGeometry,
                            swipePreviewWord = swipePreviewWord,
                            resetSessionEvent = resetSessionEvent,
                            onKeyPress = handleKeyPress,
                            onKeyPreviewChanged = handleKeyPreviewChanged,
                            onEnterOverlayChanged = handleEnterOverlayChanged,
                            onEnterSwipeUpAction = stableEnterSwipeUpAction,
                            onCursorMove = stableCursorMove,
                            onBackspaceSwipeSelect = stableBackspaceSwipeSelect,
                            onBackspaceSwipeCommit = stableBackspaceSwipeCommit,
                            onSwipeCommit = stableSwipeCommit,
                            onSwipeLivePreview = stableSwipeLivePreview
                        )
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
                        InteractiveKeyGrid(
                            inputMode = InputMode.TRANSLATE,
                            layoutType = keyboardState.layoutType,
                            shiftState = keyboardState.shiftState,
                            theme = theme,
                            horizontalPadding = 9.dp,
                            isCustomizingKeys = false,
                            keyboardGeometry = keyboardGeometry,
                            swipePreviewWord = null,
                            resetSessionEvent = resetSessionEvent,
                            onKeyPress = handleKeyPress,
                            onKeyPreviewChanged = handleKeyPreviewChanged,
                            onEnterOverlayChanged = handleEnterOverlayChanged,
                            onEnterSwipeUpAction = stableEnterSwipeUpAction,
                            onCursorMove = stableCursorMove,
                            onBackspaceSwipeSelect = stableBackspaceSwipeSelect,
                            onBackspaceSwipeCommit = stableBackspaceSwipeCommit,
                            onSwipeCommit = stableSwipeCommit,
                            onSwipeLivePreview = stableSwipeLivePreview
                        )
                    }
                }
            }
        }

        if (keyboardState.inputMode == InputMode.RESIZE) {
            Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f))) {
                Box(modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeKeyHeightDp = (resizeKeyHeightDp - (dragAmount.y / 4f)).coerceIn(30f, 120f)
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(40.dp).height(4.dp).background(Color.White, CircleShape))
                }

                Box(modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeWidthFraction = (resizeWidthFraction + (dragAmount.x / 1000f)).coerceIn(0.5f, 1.0f)
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(4.dp).height(40.dp).background(Color.White, CircleShape))
                }

                Box(modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(32.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            resizeWidthFraction = (resizeWidthFraction - (dragAmount.x / 1000f)).coerceIn(0.5f, 1.0f)
                        }
                    }
                ) {
                    Box(modifier = Modifier.align(Alignment.Center).width(4.dp).height(40.dp).background(Color.White, CircleShape))
                }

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

        // Isolated overlay layers: toggling preview or Enter pill NEVER recomposes the key grid
        KeyPreviewLayer(
            previewStateHolder = previewStateHolder,
            rootOffsetInWindow = rootOffsetInWindow,
            rootWidthPx = rootWidthPx,
            theme = theme
        )

        EnterOverlayLayer(
            overlayHolder = enterOverlayHolder,
            isInstagram = TextStickerRenderer.isInstagramPackage(targetPackageName),
            rootOffsetInWindow = rootOffsetInWindow,
            rootWidthPx = rootWidthPx,
            theme = theme
        )
    }
}

/**
 * Shared high-speed multi-touch keyboard grid used by both regular TEXT and TRANSLATE modes.
 * Runs ONE unified pointer-ID tracker with two-thumb rollover early commit and dead-zone snapping.
 */
@Composable
private fun InteractiveKeyGrid(
    inputMode: InputMode,
    layoutType: LayoutType,
    shiftState: ShiftState,
    theme: KiypTheme,
    horizontalPadding: Dp,
    isCustomizingKeys: Boolean,
    keyboardGeometry: KeyboardGeometry,
    swipePreviewWord: String?,
    resetSessionEvent: Long,
    onKeyPress: (KeyData) -> Unit,
    onKeyPreviewChanged: (Boolean, String, Rect?) -> Unit,
    onEnterOverlayChanged: (Boolean, Boolean, Rect?) -> Unit,
    onEnterSwipeUpAction: () -> Unit,
    onCursorMove: (Int) -> Unit,
    onBackspaceSwipeSelect: (Int) -> Unit,
    onBackspaceSwipeCommit: (Boolean) -> Unit,
    onSwipeCommit: (List<Point2D>, ShiftState) -> Unit,
    onSwipeLivePreview: (List<Point2D>, ShiftState) -> Unit
) {
    val rows = remember(layoutType, theme.showNumberRow) {
        when (layoutType) {
            LayoutType.ALPHABET -> if (theme.showNumberRow) {
                listOf(KeyboardLayouts.numberHeaderRow) + KeyboardLayouts.qwertyRows
            } else {
                KeyboardLayouts.qwertyRows
            }
            LayoutType.NUMBERS -> KeyboardLayouts.numberRows
            LayoutType.SYMBOLS -> KeyboardLayouts.symbolRows
        }
    }

    val keyRowHeight = (theme.keyHeightDp + theme.keySpacingDp).dp

    var gridOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    val hitTargetsMap = remember { LinkedHashMap<String, KeyHitTarget>(40) }
    val hitTargetsList = remember { ArrayList<KeyHitTarget>(40) }
    val pressedKeyCounts = remember { mutableStateMapOf<String, Int>() }
    val activeSwipePoints = remember { ArrayList<Offset>(64) }
    val trailTickHolder = remember { mutableStateOf(0) }
    val isSwipingHolder = remember { mutableStateOf(false) }

    // Synchronously prune stale targets from previous layouts BEFORE layout passes register new keys
    remember(rows) {
        val activeTokens = HashSet<String>(48)
        for (r in rows) {
            for (k in r) {
                activeTokens.add(KeyboardHitTester.keyToken(k))
            }
        }
        hitTargetsMap.keys.retainAll(activeTokens)
        hitTargetsList.clear()
        hitTargetsList.addAll(hitTargetsMap.values)
        pressedKeyCounts.clear()
        activeTokens
    }

    DisposableEffect(Unit) {
        onDispose {
            pressedKeyCounts.clear()
            activeSwipePoints.clear()
            trailTickHolder.value = 0
            isSwipingHolder.value = false
            onKeyPreviewChanged(false, "", null)
            onEnterOverlayChanged(false, false, null)
        }
    }

    LaunchedEffect(resetSessionEvent) {
        if (resetSessionEvent > 0L) {
            pressedKeyCounts.clear()
            activeSwipePoints.clear()
            trailTickHolder.value = 0
            isSwipingHolder.value = false
        }
    }

    val currentInputMode by rememberUpdatedState(inputMode)
    val currentLayoutType by rememberUpdatedState(layoutType)
    val currentShiftState by rememberUpdatedState(shiftState)
    val currentTheme by rememberUpdatedState(theme)
    val currentIsCustomizing by rememberUpdatedState(isCustomizingKeys)
    val latestOnKeyPress by rememberUpdatedState(onKeyPress)
    val latestOnKeyPreview by rememberUpdatedState(onKeyPreviewChanged)
    val latestOnEnterOverlay by rememberUpdatedState(onEnterOverlayChanged)
    val latestOnEnterSwipeUp by rememberUpdatedState(onEnterSwipeUpAction)
    val latestOnCursorMove by rememberUpdatedState(onCursorMove)
    val latestOnBackspaceSwipeSelect by rememberUpdatedState(onBackspaceSwipeSelect)
    val latestOnBackspaceSwipeCommit by rememberUpdatedState(onBackspaceSwipeCommit)
    val latestOnSwipeCommit by rememberUpdatedState(onSwipeCommit)
    val latestOnSwipeLivePreview by rememberUpdatedState(onSwipeLivePreview)

    val view = LocalView.current
    val density = LocalDensity.current
    val maxSnapDistancePx = remember(density) { with(density) { 16.dp.toPx() } }
    val dragUpThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }
    val maxHorizontalReachPx = remember(density) { with(density) { 88.dp.toPx() } }
    val trackpadStepPx = remember(density) { with(density) { 11.dp.toPx() } }
    val backspaceWordStepPx = remember(density) { with(density) { 26.dp.toPx() } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val newOffset = coords.positionInWindow()
                if (newOffset != gridOffsetInWindow) {
                    gridOffsetInWindow = newOffset
                    if (hitTargetsMap.isNotEmpty()) {
                        hitTargetsList.clear()
                        val entries = hitTargetsMap.entries.toList()
                        for ((token, target) in entries) {
                            val wr = target.windowRect
                            val localRect = Rect(
                                wr.left - newOffset.x,
                                wr.top - newOffset.y,
                                wr.right - newOffset.x,
                                wr.bottom - newOffset.y
                            )
                            val updated = target.copy(gridRect = localRect)
                            hitTargetsMap[token] = updated
                            hitTargetsList.add(updated)

                            if (currentLayoutType == LayoutType.ALPHABET &&
                                target.keyData.action == KeyAction.INPUT_TEXT &&
                                target.keyData.text.length == 1
                            ) {
                                val ch = target.keyData.text[0].lowercaseChar()
                                if (ch in 'a'..'z') {
                                    keyboardGeometry.updateKey(ch, localRect.left, localRect.top, localRect.right, localRect.bottom)
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                coroutineScope {
                    val scope = this

                    fun incrementPressed(token: String) {
                        pressedKeyCounts[token] = (pressedKeyCounts[token] ?: 0) + 1
                    }

                    fun decrementPressed(token: String) {
                        val cur = pressedKeyCounts[token] ?: 0
                        if (cur <= 1) {
                            pressedKeyCounts.remove(token)
                        } else {
                            pressedKeyCounts[token] = cur - 1
                        }
                    }

                    fun displayLabelFor(key: KeyData, shift: ShiftState, layout: LayoutType): String {
                        return if (key.action == KeyAction.INPUT_TEXT &&
                            layout == LayoutType.ALPHABET &&
                            (shift == ShiftState.UPPER || shift == ShiftState.CAPS_LOCK)
                        ) {
                            key.text.uppercase()
                        } else {
                            key.text
                        }
                    }

                    awaitEachGesture {
                        val activePointers = LinkedHashMap<Long, ActivePointerSession>(4)

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Main)
                            val mode = currentInputMode
                            if (mode == InputMode.RESIZE) {
                                activePointers.clear()
                                pressedKeyCounts.clear()
                                return@awaitEachGesture
                            }

                            val layout = currentLayoutType
                            val shift = currentShiftState
                            val t = currentTheme
                            val customizing = currentIsCustomizing
                            val richGestures = mode == InputMode.TEXT && !customizing

                            for (change in event.changes) {
                                val pointerId = change.id.value

                                // 1. POINTER DOWN
                                if (change.changedToDown()) {
                                    val hit = KeyboardHitTester.findHitTarget(
                                        x = change.position.x,
                                        y = change.position.y,
                                        targets = hitTargetsList,
                                        maxSnapDistancePx = maxSnapDistancePx
                                    ) ?: continue

                                    change.consume()

                                    // If a continuous swipe gesture is active on another finger, ignore secondary taps until lift
                                    val hasActiveSwipe = activePointers.values.any { it.isSwiping }
                                    if (hasActiveSwipe) {
                                        continue
                                    }

                                    // Two-thumb rollover: commit eligible held keys immediately when next finger lands
                                    if (!customizing) {
                                        for (other in activePointers.values) {
                                            if (!other.committedEarly &&
                                                !other.isSwiping &&
                                                !other.isTrackpadActive &&
                                                !other.isBackspaceSwipeActive &&
                                                !other.isEnterOverlayActive &&
                                                !other.isLongPressTriggered &&
                                                other.repeatJob == null &&
                                                KeyboardHitTester.canEarlyCommitOnRollover(
                                                    other.initialTarget.keyData.action,
                                                    hit.keyData.action
                                                )
                                            ) {
                                                other.committedEarly = true
                                                other.longPressJob?.cancel()
                                                decrementPressed(other.initialTarget.token)
                                                latestOnKeyPress(other.initialTarget.keyData)
                                            }
                                        }
                                    }

                                    val session = ActivePointerSession(
                                        pointerId = pointerId,
                                        initialTarget = hit,
                                        downPos = change.position
                                    )
                                    activePointers[pointerId] = session
                                    incrementPressed(hit.token)

                                    FeedbackHelper.playKeyPressFeedback(
                                        view = view,
                                        isHapticEnabled = t.isHapticEnabled,
                                        hapticDurationMs = t.hapticDurationMs,
                                        isSoundEnabled = t.isSoundEnabled,
                                        soundVolume = t.soundVolume
                                    )

                                    if (hit.keyData.action == KeyAction.INPUT_TEXT && !customizing) {
                                        latestOnKeyPreview(
                                            true,
                                            displayLabelFor(hit.keyData, currentShiftState, currentLayoutType),
                                            hit.windowRect
                                        )
                                    }

                                    if (!customizing) {
                                        when (hit.keyData.action) {
                                            KeyAction.BACKSPACE -> {
                                                session.longPressJob = scope.launch {
                                                    delay(380)
                                                    if (!session.isBackspaceSwipeActive && !session.committedEarly) {
                                                        session.isLongPressTriggered = true
                                                        session.repeatJob = scope.launch {
                                                            while (true) {
                                                                latestOnKeyPress(hit.keyData)
                                                                delay(35)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            KeyAction.ENTER -> {
                                                if (richGestures) {
                                                    session.longPressJob = scope.launch {
                                                        delay(380)
                                                        if (!session.committedEarly) {
                                                            session.isEnterOverlayActive = true
                                                            FeedbackHelper.playKeyPressFeedback(
                                                                view = view,
                                                                isHapticEnabled = t.isHapticEnabled,
                                                                hapticDurationMs = 22,
                                                                isSoundEnabled = false,
                                                                soundVolume = 0f
                                                            )
                                                            latestOnEnterOverlay(true, false, hit.windowRect)
                                                        }
                                                    }
                                                }
                                            }
                                            KeyAction.INPUT_TEXT -> {
                                                val hint = hit.keyData.hint
                                                if (hint != null && !t.showNumberRow) {
                                                    session.longPressJob = scope.launch {
                                                        delay(380)
                                                        if (!session.committedEarly && !session.isSwiping) {
                                                            session.isLongPressTriggered = true
                                                            latestOnKeyPreview(true, hint, hit.windowRect)
                                                        }
                                                    }
                                                }
                                            }
                                            else -> {}
                                        }
                                    }
                                    continue
                                }

                                val session = activePointers[pointerId] ?: continue

                                // 2. POINTER UP OR CANCEL
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    activePointers.remove(pointerId)
                                    session.longPressJob?.cancel()
                                    val hadRepeatJob = session.repeatJob != null
                                    session.repeatJob?.cancel()

                                    if (!session.committedEarly && !session.isSwiping) {
                                        decrementPressed(session.initialTarget.token)
                                    }

                                    if (session.initialTarget.keyData.action == KeyAction.INPUT_TEXT) {
                                        val remainingTextSession = activePointers.values.lastOrNull {
                                            !it.committedEarly &&
                                                !it.isSwiping &&
                                                it.initialTarget.keyData.action == KeyAction.INPUT_TEXT
                                        }
                                        if (remainingTextSession != null) {
                                            val hintVal = remainingTextSession.initialTarget.keyData.hint
                                            val lbl = if (remainingTextSession.isLongPressTriggered &&
                                                hintVal != null &&
                                                !t.showNumberRow
                                            ) {
                                                hintVal
                                            } else {
                                                displayLabelFor(remainingTextSession.initialTarget.keyData, currentShiftState, currentLayoutType)
                                            }
                                            latestOnKeyPreview(true, lbl, remainingTextSession.initialTarget.windowRect)
                                        } else {
                                            latestOnKeyPreview(false, "", null)
                                        }
                                    }

                                    if (!session.committedEarly) {
                                        if (session.isSwiping) {
                                            change.consume()
                                            val path2D = activeSwipePoints.toPoint2DList()
                                            latestOnSwipeCommit(path2D, shift)
                                            activeSwipePoints.clear()
                                            trailTickHolder.value = 0
                                            isSwipingHolder.value = false
                                        } else if (session.isTrackpadActive) {
                                            change.consume()
                                        } else if (session.isBackspaceSwipeActive) {
                                            change.consume()
                                            latestOnBackspaceSwipeCommit(session.backspaceSelectedWords > 0)
                                        } else if (session.isEnterOverlayActive) {
                                            latestOnEnterOverlay(false, false, null)
                                            if (session.isEnterPillHovered) {
                                                change.consume()
                                                latestOnEnterSwipeUp()
                                            }
                                        } else if (change.changedToUpIgnoreConsumed()) {
                                            change.consume()
                                            val key = session.initialTarget.keyData
                                            if (session.isLongPressTriggered &&
                                                key.hint != null &&
                                                key.action == KeyAction.INPUT_TEXT &&
                                                !t.showNumberRow
                                            ) {
                                                latestOnKeyPress(key.copy(text = key.hint, action = KeyAction.INPUT_TEXT))
                                            } else if (!hadRepeatJob) {
                                                latestOnKeyPress(key)
                                            }
                                        }
                                    }
                                    continue
                                }

                                // 3. POINTER MOVE
                                val pos = change.position
                                val dx = pos.x - session.lastPos.x
                                session.lastPos = pos

                                if (session.committedEarly || customizing) continue

                                when (session.initialTarget.keyData.action) {
                                    KeyAction.SPACE -> {
                                        if (!session.isTrackpadActive) {
                                            val totalDx = pos.x - session.downPos.x
                                            val threshold = (viewConfiguration.touchSlop * 0.85f).coerceAtLeast(10f)
                                            if (abs(totalDx) >= threshold) {
                                                session.isTrackpadActive = true
                                                session.accumulatedTrackpadDx = totalDx
                                            }
                                        } else {
                                            session.accumulatedTrackpadDx += dx
                                        }

                                        if (session.isTrackpadActive) {
                                            change.consume()
                                            val steps = (session.accumulatedTrackpadDx / trackpadStepPx).toInt()
                                            if (steps != 0) {
                                                session.accumulatedTrackpadDx -= steps * trackpadStepPx
                                                latestOnCursorMove(steps)
                                                FeedbackHelper.playKeyPressFeedback(
                                                    view = view,
                                                    isHapticEnabled = t.isHapticEnabled,
                                                    hapticDurationMs = 10,
                                                    isSoundEnabled = false,
                                                    soundVolume = 0f
                                                )
                                            }
                                        }
                                    }
                                    KeyAction.BACKSPACE -> {
                                        if (richGestures) {
                                            val totalDx = pos.x - session.downPos.x
                                            val swipeStartThreshold = viewConfiguration.touchSlop * 1.1f
                                            if (!session.isBackspaceSwipeActive &&
                                                session.repeatJob == null &&
                                                totalDx <= -swipeStartThreshold
                                            ) {
                                                session.longPressJob?.cancel()
                                                session.isBackspaceSwipeActive = true
                                                FeedbackHelper.playKeyPressFeedback(
                                                    view = view,
                                                    isHapticEnabled = t.isHapticEnabled,
                                                    hapticDurationMs = 18,
                                                    isSoundEnabled = false,
                                                    soundVolume = 0f
                                                )
                                            }

                                            if (session.isBackspaceSwipeActive) {
                                                change.consume()
                                                val targetWords = ((-totalDx - swipeStartThreshold * 0.4f) / backspaceWordStepPx)
                                                    .toInt()
                                                    .coerceAtLeast(0)
                                                if (targetWords != session.backspaceSelectedWords) {
                                                    session.backspaceSelectedWords = targetWords
                                                    latestOnBackspaceSwipeSelect(targetWords)
                                                    FeedbackHelper.playKeyPressFeedback(
                                                        view = view,
                                                        isHapticEnabled = t.isHapticEnabled,
                                                        hapticDurationMs = 12,
                                                        isSoundEnabled = false,
                                                        soundVolume = 0f
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    KeyAction.ENTER -> {
                                        if (session.isEnterOverlayActive) {
                                            change.consume()
                                            val deltaY = pos.y - session.downPos.y
                                            val deltaX = pos.x - session.downPos.x
                                            val nowHovered = deltaY <= -dragUpThresholdPx && abs(deltaX) <= maxHorizontalReachPx
                                            if (nowHovered != session.isEnterPillHovered) {
                                                session.isEnterPillHovered = nowHovered
                                                latestOnEnterOverlay(true, nowHovered, session.initialTarget.windowRect)
                                                if (nowHovered) {
                                                    FeedbackHelper.playKeyPressFeedback(
                                                        view = view,
                                                        isHapticEnabled = t.isHapticEnabled,
                                                        hapticDurationMs = 14,
                                                        isSoundEnabled = false,
                                                        soundVolume = 0f
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    KeyAction.INPUT_TEXT -> {
                                        if (richGestures && layout == LayoutType.ALPHABET) {
                                            if (!session.isSwiping) {
                                                val distFromStart = distance(pos, session.downPos)
                                                val currentHit = KeyboardHitTester.findHitTarget(
                                                    x = pos.x,
                                                    y = pos.y,
                                                    targets = hitTargetsList,
                                                    maxSnapDistancePx = 0f
                                                )
                                                if (KeyboardHitTester.shouldActivateSwipe(
                                                        startTarget = session.initialTarget,
                                                        currentTarget = currentHit,
                                                        distanceFromStartPx = distFromStart,
                                                        touchSlopPx = viewConfiguration.touchSlop,
                                                        activePointerCount = activePointers.size
                                                    )
                                                ) {
                                                    session.isSwiping = true
                                                    session.longPressJob?.cancel()
                                                    decrementPressed(session.initialTarget.token)
                                                    latestOnKeyPreview(false, "", null)
                                                    activeSwipePoints.clear()
                                                    activeSwipePoints.add(session.downPos)
                                                    activeSwipePoints.add(pos)
                                                    isSwipingHolder.value = true
                                                    trailTickHolder.value++
                                                }
                                            }

                                            if (session.isSwiping) {
                                                change.consume()
                                                val lastPt = activeSwipePoints.last()
                                                if (distance(pos, lastPt) >= 4f) {
                                                    activeSwipePoints.add(pos)
                                                    trailTickHolder.value++

                                                    val now = System.currentTimeMillis()
                                                    if (now - session.lastSwipePreviewTimeMs >= 75L && activeSwipePoints.size >= 4) {
                                                        session.lastSwipePreviewTimeMs = now
                                                        latestOnSwipeLivePreview(activeSwipePoints.toPoint2DList(), shift)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    else -> {}
                                }
                            }

                            // Clean up vanished pointers or full release so activePointers never leaks across stolen touches
                            if (activePointers.isNotEmpty()) {
                                if (event.changes.none { it.pressed }) {
                                    for (stale in activePointers.values) {
                                        stale.longPressJob?.cancel()
                                        stale.repeatJob?.cancel()
                                    }
                                    activePointers.clear()
                                    pressedKeyCounts.clear()
                                    latestOnKeyPreview(false, "", null)
                                    latestOnEnterOverlay(false, false, null)
                                } else {
                                    val iter = activePointers.entries.iterator()
                                    while (iter.hasNext()) {
                                        val entry = iter.next()
                                        val stillPresent = event.changes.any { it.id.value == entry.key }
                                        if (!stillPresent) {
                                            entry.value.longPressJob?.cancel()
                                            entry.value.repeatJob?.cancel()
                                            decrementPressed(entry.value.initialTarget.token)
                                            iter.remove()
                                        }
                                    }
                                }
                            }

                            if (activePointers.isEmpty()) {
                                if (isSwipingHolder.value) {
                                    activeSwipePoints.clear()
                                    trailTickHolder.value = 0
                                    isSwipingHolder.value = false
                                }
                                break
                            }
                        }
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 4.dp)
        ) {
            rows.forEach { rowKeys ->
                val firstKey = rowKeys.firstOrNull()
                val isAlphabet = layoutType == LayoutType.ALPHABET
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
                            val token = remember(key) { KeyboardHitTester.keyToken(key) }
                            val isPressedProvider = remember(token) {
                                { (pressedKeyCounts[token] ?: 0) > 0 }
                            }
                            val onPosCallback: (Rect) -> Unit = remember(token, key) {
                                { windowRect ->
                                    val localRect = Rect(
                                        windowRect.left - gridOffsetInWindow.x,
                                        windowRect.top - gridOffsetInWindow.y,
                                        windowRect.right - gridOffsetInWindow.x,
                                        windowRect.bottom - gridOffsetInWindow.y
                                    )
                                    val newTarget = KeyHitTarget(key, token, localRect, windowRect)
                                    val existing = hitTargetsMap[token]
                                    if (existing == null || existing.gridRect != localRect || existing.keyData != key) {
                                        hitTargetsMap[token] = newTarget
                                        hitTargetsList.clear()
                                        hitTargetsList.addAll(hitTargetsMap.values)
                                    }

                                    if (currentLayoutType == LayoutType.ALPHABET &&
                                        key.action == KeyAction.INPUT_TEXT &&
                                        key.text.length == 1
                                    ) {
                                        val ch = key.text[0].lowercaseChar()
                                        if (ch in 'a'..'z') {
                                            keyboardGeometry.updateKey(
                                                char = ch,
                                                left = localRect.left,
                                                top = localRect.top,
                                                right = localRect.right,
                                                bottom = localRect.bottom
                                            )
                                        }
                                    }
                                }
                            }

                            KeyComposable(
                                keyData = key,
                                shiftState = shiftState,
                                theme = theme,
                                isPressedProvider = isPressedProvider,
                                modifier = Modifier.weight(adaptiveWeights[keyIdx]),
                                onKeyPositioned = onPosCallback
                            )
                        }
                    }
                }
            }
        }

        if (inputMode == InputMode.TEXT) {
            SwipeTrailOverlay(
                points = activeSwipePoints,
                trailTickProvider = { trailTickHolder.value },
                accentColor = theme.accentColor,
                modifier = Modifier.matchParentSize()
            )

            SwipeLivePreviewChipLayer(
                isSwipingHolder = isSwipingHolder,
                swipePreviewWord = swipePreviewWord,
                theme = theme,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun TranslatorHeaderStrip(
    keyboardState: KeyboardState,
    theme: KiypTheme,
    onStateChanged: (KeyboardState) -> Unit,
    onFinishComposing: () -> Unit
) {
    val cursorVisible by androidx.compose.runtime.produceState(initialValue = true) {
        while (true) {
            delay(500)
            value = !value
        }
    }
    val isDownloading by TranslationEngine.isDownloadingModel.collectAsState()

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        color = theme.specialKeyColor.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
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
                                    onStateChanged(keyboardState.copy(sourceLanguage = lang))
                                    sourceExpanded = false
                                    TranslationEngine.prepareTranslator(lang, keyboardState.targetLanguage)
                                }
                            )
                        }
                    }
                }

                IconButton(onClick = {
                    val newSource = keyboardState.targetLanguage
                    val newTarget = keyboardState.sourceLanguage
                    onStateChanged(
                        keyboardState.copy(
                            sourceLanguage = newSource,
                            targetLanguage = newTarget
                        )
                    )
                    TranslationEngine.prepareTranslator(newSource, newTarget)
                }) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap", tint = theme.keyTextColor)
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
                                    onStateChanged(keyboardState.copy(targetLanguage = lang))
                                    targetExpanded = false
                                    TranslationEngine.prepareTranslator(keyboardState.sourceLanguage, lang)
                                }
                            )
                        }
                    }
                }

                if (isDownloading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(24.dp).padding(4.dp),
                        color = theme.accentColor,
                        strokeWidth = 2.dp
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = {
                    TranslationEngine.cancelPending()
                    onFinishComposing()
                    onStateChanged(keyboardState.copy(inputMode = InputMode.TEXT, translatorText = ""))
                }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = theme.keyTextColor)
                }
            }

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

@Composable
private fun SwipeLivePreviewChipLayer(
    isSwipingHolder: MutableState<Boolean>,
    swipePreviewWord: String?,
    theme: KiypTheme,
    modifier: Modifier = Modifier
) {
    if (isSwipingHolder.value && !swipePreviewWord.isNullOrBlank()) {
        Surface(
            modifier = modifier,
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

@Composable
private fun KeyPreviewLayer(
    previewStateHolder: MutableState<KeyPreviewState?>,
    rootOffsetInWindow: Offset,
    rootWidthPx: Int,
    theme: KiypTheme
) {
    val preview = previewStateHolder.value ?: return
    val density = LocalDensity.current
    val bubbleWidthPx = with(density) { 52.dp.roundToPx() }
    val bubbleHeightPx = with(density) { 58.dp.roundToPx() }
    val gapPx = with(density) { 6.dp.roundToPx() }

    val centerX = ((preview.windowRect.left + preview.windowRect.right) * 0.5f) - rootOffsetInWindow.x
    val maxX = if (rootWidthPx > bubbleWidthPx) rootWidthPx - bubbleWidthPx else Int.MAX_VALUE
    val xPx = (centerX - bubbleWidthPx * 0.5f).roundToInt().coerceIn(0, maxX)
    val yPx = (preview.windowRect.top - rootOffsetInWindow.y - bubbleHeightPx - gapPx).roundToInt().coerceAtLeast(0)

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
            text = preview.label,
            style = TextStyle(
                color = theme.popupTextColor,
                fontSize = 26.sp,
                fontFamily = GoogleSansText,
                fontWeight = FontWeight.Thin
            )
        )
    }
}

@Composable
private fun EnterOverlayLayer(
    overlayHolder: MutableState<EnterActionOverlayState?>,
    isInstagram: Boolean,
    rootOffsetInWindow: Offset,
    rootWidthPx: Int,
    theme: KiypTheme
) {
    val overlay = overlayHolder.value ?: return
    EnterFloatingActionOverlay(
        isHovered = overlay.hovered,
        isInstagram = isInstagram,
        enterWindowRect = overlay.windowRect,
        rootOffsetInWindow = rootOffsetInWindow,
        rootWidthPx = rootWidthPx,
        theme = theme
    )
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
