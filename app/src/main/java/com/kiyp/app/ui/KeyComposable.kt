package com.kiyp.app.ui

import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme

/**
 * Pure presentation composable for a single keyboard key.
 * All pointer gestures are handled by the unified multi-touch grid controller in [KeyboardView],
 * and press highlights are read strictly inside the draw phase so key taps trigger ZERO recompositions.
 */
@Composable
fun KeyComposable(
    keyData: KeyData,
    shiftState: ShiftState,
    theme: KiypTheme,
    isPressedProvider: () -> Boolean,
    modifier: Modifier = Modifier,
    onKeyPositioned: (Rect) -> Unit = {}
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

    val backgroundColor = individualStyle?.backgroundColor ?: when (keyData.action) {
        KeyAction.ENTER -> theme.enterKeyColor
        KeyAction.SHIFT -> if (shiftState != ShiftState.LOWER) theme.accentColor else theme.specialKeyColor
        else -> if (isSpecialKey) theme.specialKeyColor else theme.keyColor
    }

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

    var lastWindowRect by remember { mutableStateOf<Rect?>(null) }
    var lastReportedKey by remember { mutableStateOf<KeyData?>(null) }
    val latestOnKeyPositioned by rememberUpdatedState(onKeyPositioned)

    val opacity = individualStyle?.opacity ?: theme.keyOpacity
    val baseOpacity = if (theme.keyAcrylicBlurEnabled) 0.45f else opacity
    val normalBgColor = backgroundColor.copy(alpha = baseOpacity)
    val pressedBgColor = theme.pressedKeyColor.copy(alpha = baseOpacity)
    val bgImage = individualStyle?.backgroundImageUri ?: theme.keyBackgroundImageUri

    val paddingMod = remember(theme.keySpacingDp) {
        Modifier.padding((theme.keySpacingDp / 2f).dp)
    }

    val borderMod = remember(
        theme.keyBorderEnabled,
        theme.keyBorderWidthDp,
        theme.dividerColor,
        theme.keyBorderOpacity,
        theme.keyAcrylicBlurEnabled,
        theme.isDark,
        shape
    ) {
        when {
            theme.keyBorderEnabled -> Modifier.border(
                width = theme.keyBorderWidthDp.dp,
                color = theme.dividerColor.copy(alpha = theme.keyBorderOpacity),
                shape = shape
            )
            theme.keyAcrylicBlurEnabled -> Modifier.border(
                width = 1.dp,
                color = if (theme.isDark) Color.White.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.4f),
                shape = shape
            )
            else -> Modifier
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                val rect = coordinates.boundsInWindow()
                if (lastWindowRect != rect || lastReportedKey != keyData) {
                    lastWindowRect = rect
                    lastReportedKey = keyData
                    latestOnKeyPositioned(rect)
                }
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .then(paddingMod)
                .drawBehind {
                    val cornerPx = theme.keyCornerRadiusDp.dp.toPx()
                    val cr = CornerRadius(cornerPx, cornerPx)

                    // Lightweight GPU-friendly keycap drop bevel (replaces 35 heavy HWUI shadow RenderNodes)
                    if (theme.keyShadowEnabled && theme.keyElevationDp > 0f && baseOpacity >= 0.35f) {
                        val bevelOffsetPx = (theme.keyElevationDp.coerceIn(0.5f, 4f) * 0.65f).dp.toPx()
                        val shadowAlpha = (theme.shadowIntensity * 2.4f * baseOpacity).coerceIn(0.05f, 0.28f)
                        drawRoundRect(
                            color = Color.Black.copy(alpha = shadowAlpha),
                            topLeft = Offset(0f, bevelOffsetPx),
                            size = size,
                            cornerRadius = cr
                        )
                    }

                    if (bgImage == null) {
                        drawRoundRect(
                            color = if (isPressedProvider()) pressedBgColor else normalBgColor,
                            cornerRadius = cr
                        )
                    }
                }
                .then(borderMod)
                .let { mod ->
                    if (bgImage != null) {
                        mod
                            .clip(shape)
                            .drawWithContent {
                                drawContent()
                                if (isPressedProvider()) {
                                    drawRect(pressedBgColor.copy(alpha = 0.45f))
                                }
                            }
                    } else {
                        mod
                    }
                }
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
