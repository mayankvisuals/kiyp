package com.kiyp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardBackspace
import androidx.compose.material.icons.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.util.FeedbackHelper
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun KeyComposable(
    keyData: KeyData,
    shiftState: ShiftState,
    theme: KiypTheme,
    modifier: Modifier = Modifier,
    onKeyPress: (KeyData) -> Unit,
    onKeyPositioned: (Rect) -> Unit = {},
    onKeyPreviewChanged: (Boolean, String, Rect?) -> Unit = { _, _, _ -> },
    onEnterOverlayChanged: (Boolean, Boolean, Rect?) -> Unit = { _, _, _ -> },
    onEnterSwipeUpAction: () -> Unit = {},
    onCursorMove: (Int) -> Unit = {},
    onSpaceTrackpadChanged: (Boolean) -> Unit = {},
    onBackspaceSwipeSelect: (Int) -> Unit = {},
    onBackspaceSwipeCommit: (Boolean) -> Unit = {}
) {
    val displayText = if (keyData.action == KeyAction.INPUT_TEXT &&
        (shiftState == ShiftState.UPPER || shiftState == ShiftState.CAPS_LOCK)
    ) {
        keyData.text.uppercase()
    } else {
        keyData.text
    }

    val shape = remember(theme.keyCornerRadiusDp) {
        RoundedCornerShape(theme.keyCornerRadiusDp.dp)
    }

    val individualStyle = theme.styleFor(keyData)

    val isSpecialKey = keyData.action == KeyAction.BACKSPACE ||
        keyData.action == KeyAction.SHIFT ||
        keyData.action == KeyAction.SWITCH_TO_NUMBERS ||
        keyData.action == KeyAction.SWITCH_TO_SYMBOLS ||
        keyData.action == KeyAction.SWITCH_TO_ALPHABET

    val baseBackgroundColor = when (keyData.action) {
        KeyAction.ENTER -> theme.enterKeyColor
        KeyAction.SHIFT -> if (shiftState != ShiftState.LOWER) theme.accentColor else theme.specialKeyColor
        else -> if (isSpecialKey) theme.specialKeyColor else theme.keyColor
    }

    val backgroundColor = individualStyle?.backgroundColor ?: baseBackgroundColor

    val baseTextColor = when (keyData.action) {
        KeyAction.ENTER -> theme.enterKeyTextColor
        KeyAction.SHIFT -> if (shiftState != ShiftState.LOWER) theme.keyColor else theme.specialKeyTextColor
        KeyAction.SPACE -> theme.spacebarTextColor
        else -> if (isSpecialKey) theme.specialKeyTextColor else theme.keyTextColor
    }

    val textColor = individualStyle?.textColor ?: if (theme.autoContrastEnabled) {
        val luminance = 0.2126f * backgroundColor.red +
            0.7152f * backgroundColor.green +
            0.0722f * backgroundColor.blue
        if (luminance > 0.5f) Color.Black else Color.White
    } else {
        baseTextColor
    }

    var isLongPressing by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var lastWindowRect by remember { mutableStateOf<Rect?>(null) }

    val currentBgColor = if (isPressed) theme.pressedKeyColor else backgroundColor
    val opacity = individualStyle?.opacity ?: theme.keyOpacity
    val baseOpacity = if (theme.keyAcrylicBlurEnabled) 0.45f else opacity
    val finalBgColor = currentBgColor.copy(alpha = baseOpacity)

    val latestOnKeyPress by rememberUpdatedState(onKeyPress)
    val latestOnPreviewChanged by rememberUpdatedState(onKeyPreviewChanged)
    val latestOnEnterOverlayChanged by rememberUpdatedState(onEnterOverlayChanged)
    val latestOnEnterSwipeUp by rememberUpdatedState(onEnterSwipeUpAction)
    val latestOnCursorMove by rememberUpdatedState(onCursorMove)
    val latestOnSpaceTrackpadChanged by rememberUpdatedState(onSpaceTrackpadChanged)
    val latestOnBackspaceSwipeSelect by rememberUpdatedState(onBackspaceSwipeSelect)
    val latestOnBackspaceSwipeCommit by rememberUpdatedState(onBackspaceSwipeCommit)
    val latestDisplayText by rememberUpdatedState(displayText)
    val latestShowNumberRow by rememberUpdatedState(theme.showNumberRow)
    val latestHapticEnabled by rememberUpdatedState(theme.isHapticEnabled)
    val latestHapticDuration by rememberUpdatedState(theme.hapticDurationMs)
    val latestSoundEnabled by rememberUpdatedState(theme.isSoundEnabled)
    val latestSoundVolume by rememberUpdatedState(theme.soundVolume)
    val density = LocalDensity.current
    val dragUpThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }
    val maxHorizontalReachPx = remember(density) { with(density) { 88.dp.toPx() } }
    val trackpadStepPx = remember(density) { with(density) { 11.dp.toPx() } }
    val backspaceWordStepPx = remember(density) { with(density) { 26.dp.toPx() } }

    LaunchedEffect(isLongPressing) {
        if (isLongPressing && keyData.action == KeyAction.BACKSPACE) {
            while (true) {
                latestOnKeyPress(keyData)
                delay(35)
            }
        }
    }

    val paddingMod = remember(theme.keySpacingDp) {
        Modifier.padding((theme.keySpacingDp / 2f).dp)
    }

    val decorationMod = remember(
        theme.keyShadowEnabled,
        theme.keyElevationDp,
        theme.shadowIntensity,
        theme.keyBorderEnabled,
        theme.keyBorderWidthDp,
        theme.dividerColor,
        theme.keyBorderOpacity,
        theme.keyAcrylicBlurEnabled,
        theme.isDark,
        shape
    ) {
        val base = if (theme.keyShadowEnabled && theme.keyElevationDp > 0f) {
            Modifier.shadow(
                elevation = theme.keyElevationDp.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = theme.shadowIntensity),
                spotColor = Color.Black.copy(alpha = theme.shadowIntensity)
            )
        } else {
            Modifier
        }
        when {
            theme.keyBorderEnabled -> base.border(
                width = theme.keyBorderWidthDp.dp,
                color = theme.dividerColor.copy(alpha = theme.keyBorderOpacity),
                shape = shape
            )
            theme.keyAcrylicBlurEnabled -> base.border(
                width = 1.dp,
                color = if (theme.isDark) Color.White.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.4f),
                shape = shape
            )
            else -> base
        }
    }

    val currentView = LocalView.current

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                val rect = coordinates.boundsInWindow()
                if (lastWindowRect != rect) {
                    lastWindowRect = rect
                    onKeyPositioned(rect)
                }
            }
            .pointerInput(keyData.text, keyData.action, keyData.hint) {
                coroutineScope {
                    val scope = this
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        down.consume()
                        isPressed = true
                        var isLongPress = false

                        if (keyData.action == KeyAction.INPUT_TEXT) {
                            latestOnPreviewChanged(true, latestDisplayText, lastWindowRect)
                        }

                        FeedbackHelper.playKeyPressFeedback(
                            currentView,
                            latestHapticEnabled,
                            latestHapticDuration,
                            latestSoundEnabled,
                            latestSoundVolume
                        )

                        if (keyData.action == KeyAction.SPACE) {
                            var trackpadActive = false
                            var accumulatedDeltaX = 0f
                            var lastX = down.position.x
                            val trackpadThresholdPx = (viewConfiguration.touchSlop * 0.85f).coerceAtLeast(10f)

                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    isPressed = false
                                    if (trackpadActive) {
                                        latestOnSpaceTrackpadChanged(false)
                                        change?.consume()
                                    } else if (change != null) {
                                        change.consume()
                                        latestOnKeyPress(keyData)
                                    }
                                    break
                                }

                                val dx = change.position.x - lastX
                                lastX = change.position.x
                                if (!trackpadActive) {
                                    val totalDx = change.position.x - down.position.x
                                    if (abs(totalDx) >= trackpadThresholdPx) {
                                        trackpadActive = true
                                        latestOnSpaceTrackpadChanged(true)
                                        accumulatedDeltaX = totalDx
                                    }
                                } else {
                                    accumulatedDeltaX += dx
                                }

                                if (trackpadActive) {
                                    change.consume()
                                    val steps = (accumulatedDeltaX / trackpadStepPx).toInt()
                                    if (steps != 0) {
                                        accumulatedDeltaX -= steps * trackpadStepPx
                                        latestOnCursorMove(steps)
                                        FeedbackHelper.playKeyPressFeedback(
                                            currentView,
                                            latestHapticEnabled,
                                            10,
                                            false,
                                            0f
                                        )
                                    }
                                }
                            }
                        } else if (keyData.action == KeyAction.BACKSPACE) {
                            var swipeDeleteActive = false
                            var selectedWordCount = 0
                            val swipeStartThresholdPx = viewConfiguration.touchSlop * 1.1f

                            val repeatHoldJob = scope.launch {
                                delay(380)
                                if (!swipeDeleteActive) {
                                    isLongPress = true
                                    isLongPressing = true
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    repeatHoldJob.cancel()
                                    val wasRepeatHolding = isLongPressing
                                    isLongPressing = false
                                    isPressed = false
                                    if (swipeDeleteActive) {
                                        change?.consume()
                                        latestOnBackspaceSwipeCommit(selectedWordCount > 0)
                                    } else if (change != null && !wasRepeatHolding) {
                                        change.consume()
                                        latestOnKeyPress(keyData)
                                    }
                                    break
                                }

                                val totalDx = change.position.x - down.position.x
                                if (!swipeDeleteActive && !isLongPressing && totalDx <= -swipeStartThresholdPx) {
                                    repeatHoldJob.cancel()
                                    isLongPressing = false
                                    swipeDeleteActive = true
                                    FeedbackHelper.playKeyPressFeedback(
                                        currentView,
                                        latestHapticEnabled,
                                        18,
                                        false,
                                        0f
                                    )
                                }

                                if (swipeDeleteActive) {
                                    change.consume()
                                    val targetWords = ((-totalDx - swipeStartThresholdPx * 0.4f) / backspaceWordStepPx)
                                        .toInt()
                                        .coerceAtLeast(0)
                                    if (targetWords != selectedWordCount) {
                                        selectedWordCount = targetWords
                                        latestOnBackspaceSwipeSelect(targetWords)
                                        FeedbackHelper.playKeyPressFeedback(
                                            currentView,
                                            latestHapticEnabled,
                                            12,
                                            false,
                                            0f
                                        )
                                    }
                                }
                            }
                        } else if (keyData.action == KeyAction.ENTER) {
                            var enterOverlayActive = false
                            var enterPillHovered = false

                            val enterHoldJob = scope.launch {
                                delay(380)
                                enterOverlayActive = true
                                FeedbackHelper.playKeyPressFeedback(
                                    currentView,
                                    latestHapticEnabled,
                                    22,
                                    false,
                                    0f
                                )
                                latestOnEnterOverlayChanged(true, false, lastWindowRect)
                            }

                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    enterHoldJob.cancel()
                                    isPressed = false
                                    if (enterOverlayActive) {
                                        latestOnEnterOverlayChanged(false, false, null)
                                        if (enterPillHovered) {
                                            change?.consume()
                                            latestOnEnterSwipeUp()
                                        }
                                    } else if (change != null) {
                                        change.consume()
                                        latestOnKeyPress(keyData)
                                    }
                                    break
                                }

                                if (enterOverlayActive) {
                                    change.consume()
                                    val deltaY = change.position.y - down.position.y
                                    val deltaX = change.position.x - down.position.x
                                    val nowHovered = deltaY <= -dragUpThresholdPx && abs(deltaX) <= maxHorizontalReachPx
                                    if (nowHovered != enterPillHovered) {
                                        enterPillHovered = nowHovered
                                        latestOnEnterOverlayChanged(true, nowHovered, lastWindowRect)
                                        if (nowHovered) {
                                            FeedbackHelper.playKeyPressFeedback(
                                                currentView,
                                                latestHapticEnabled,
                                                14,
                                                false,
                                                0f
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val longPressJob = scope.launch {
                                delay(380)
                                isLongPress = true
                                if (keyData.action == KeyAction.BACKSPACE) {
                                    isLongPressing = true
                                } else if (keyData.action == KeyAction.INPUT_TEXT && keyData.hint != null && !latestShowNumberRow) {
                                    latestOnPreviewChanged(true, keyData.hint, lastWindowRect)
                                }
                            }

                            val up = waitForUpOrCancellation(pass = PointerEventPass.Main)
                            longPressJob.cancel()
                            isLongPressing = false
                            isPressed = false

                            if (keyData.action == KeyAction.INPUT_TEXT) {
                                latestOnPreviewChanged(false, "", null)
                            }

                            if (up != null) {
                                up.consume()
                                if (isLongPress && keyData.hint != null && keyData.action == KeyAction.INPUT_TEXT && !latestShowNumberRow) {
                                    latestOnKeyPress(keyData.copy(text = keyData.hint, action = KeyAction.INPUT_TEXT))
                                } else if (!isLongPress || keyData.action != KeyAction.BACKSPACE) {
                                    latestOnKeyPress(keyData)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val bgImage = individualStyle?.backgroundImageUri ?: theme.keyBackgroundImageUri
        val effectiveSurfaceColor = if (bgImage != null && !isPressed) Color.Transparent else finalBgColor

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .then(paddingMod)
                .then(decorationMod)
                .background(effectiveSurfaceColor, shape)
                .let { if (bgImage != null) it.clip(shape) else it }
        ) {
            if (bgImage != null) {
                coil.compose.AsyncImage(
                    model = bgImage,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = theme.keyOpacity
                )
            }

            val isTextVisible = individualStyle?.isTextVisible != false
            val hintText = keyData.hint

            if (hintText != null && isTextVisible && !theme.showNumberRow) {
                BasicText(
                    text = hintText,
                    style = TextStyle(
                        color = theme.hintColor,
                        fontSize = 10.sp,
                        fontFamily = GoogleSansText,
                        fontWeight = FontWeight.Thin
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 5.dp, top = 3.dp)
                )
            }

            when (keyData.action) {
                KeyAction.SHIFT -> {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = "Shift",
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                KeyAction.BACKSPACE -> {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardBackspace,
                        contentDescription = "Backspace",
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                KeyAction.ENTER -> {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardReturn,
                        contentDescription = "Enter",
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                KeyAction.SPACE -> {
                    BasicText(
                        text = theme.spacebarText,
                        style = TextStyle(
                            color = textColor,
                            fontSize = 16.sp,
                            fontFamily = GoogleSansText,
                            fontWeight = FontWeight.Thin
                        )
                    )
                }
                KeyAction.SWITCH_TO_EMOJI -> {
                    Icon(
                        imageVector = Icons.Outlined.SentimentSatisfied,
                        contentDescription = "Emoji",
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                KeyAction.SWITCH_TO_NUMBERS, KeyAction.SWITCH_TO_SYMBOLS, KeyAction.SWITCH_TO_ALPHABET -> {
                    BasicText(
                        text = displayText,
                        style = TextStyle(
                            color = textColor,
                            fontSize = 14.sp,
                            fontFamily = GoogleSansText,
                            fontWeight = FontWeight.Thin
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
                else -> {
                    if (isTextVisible) {
                        BasicText(
                            text = displayText,
                            style = TextStyle(
                                color = textColor,
                                fontSize = 22.sp,
                                fontFamily = GoogleSansText,
                                fontWeight = FontWeight.Thin
                            )
                        )
                    }
                }
            }
        }
    }
}
