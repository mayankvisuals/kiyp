package com.kiyp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.data.translate.TranslationEngine
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme

@Immutable
data class SuggestionStripData(
    val items: List<String>
)

@Composable
fun KeyboardToolbar(
    keyboardState: KeyboardState,
    suggestionsData: SuggestionStripData,
    theme: KiypTheme,
    latestClip: String? = null,
    hasText: Boolean = false,
    onStateChanged: (KeyboardState) -> Unit,
    onSuggestionCommit: (String) -> Unit
) {
    val currentMode = keyboardState.inputMode
    val suggestions = suggestionsData.items
    var userToggledExpanded by remember { mutableStateOf<Boolean?>(null) }
    val isComposing = hasText || latestClip != null

    val isExpanded = if (userToggledExpanded != null) {
        userToggledExpanded!!
    } else {
        !isComposing
    }

    LaunchedEffect(latestClip, hasText) {
        userToggledExpanded = null
    }

    val shape = remember(theme.toolbarCornerRadiusDp) {
        RoundedCornerShape(theme.toolbarCornerRadiusDp.dp)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = theme.toolbarMarginHorizontalDp.dp,
                end = theme.toolbarMarginHorizontalDp.dp,
                top = theme.toolbarMarginTopDp.dp,
                bottom = theme.toolbarMarginBottomDp.dp
            )
            .height(theme.toolbarHeightDp.dp)
            .then(
                if (theme.shareBackgroundImage && theme.backgroundImageUri != null) {
                    Modifier.background(Color.Transparent, shape)
                } else {
                    Modifier.background(theme.toolbarBackgroundColor, shape)
                }
            )
            .clip(shape)
    ) {
        if (!theme.shareBackgroundImage && theme.toolbarBackgroundImageUri != null) {
            coil.compose.AsyncImage(
                model = theme.toolbarBackgroundImageUri,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ToolbarIcon(
                customIcon = { tint ->
                    val swapProgress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (isExpanded) 1f else 0f,
                        animationSpec = androidx.compose.animation.core.tween(240),
                        label = "toolbarSwap"
                    )
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(24.dp)) {
                        val cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.9f.dp.toPx(), 2.9f.dp.toPx())
                        val w = 9.0f.dp.toPx()
                        val h = 5.8f.dp.toPx()

                        val xL = 2f.dp.toPx()
                        val xR = 13f.dp.toPx()
                        val yT = 2f.dp.toPx()
                        val yM = 9.1f.dp.toPx()
                        val yB = 16.2f.dp.toPx()

                        fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

                        val tlX = lerp(xL, xR, swapProgress)
                        val tlY = lerp(yT, yB, swapProgress)
                        val brX = lerp(xR, xL, swapProgress)
                        val brY = lerp(yB, yT, swapProgress)

                        val trX = lerp(xR, xL, swapProgress)
                        val trY = lerp(yT, yB, swapProgress)
                        val blX = lerp(xL, xR, swapProgress)
                        val blY = lerp(yB, yT, swapProgress)

                        val mlX = lerp(xL, xR, swapProgress)
                        val mrX = lerp(xR, xL, swapProgress)

                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(tlX, tlY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(trX, trY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(mlX, yM), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(mrX, yM), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(blX, blY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                        drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(brX, brY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                    }
                },
                isSelected = isExpanded,
                theme = theme
            ) { userToggledExpanded = !isExpanded }

            if (isExpanded) {
                ToolbarIcon(
                    icon = Icons.Outlined.ContentPaste,
                    isSelected = currentMode == InputMode.CLIPBOARD,
                    theme = theme
                ) { onStateChanged(keyboardState.copy(inputMode = InputMode.CLIPBOARD)) }

                ToolbarIcon(
                    icon = Icons.Outlined.StickyNote2,
                    isSelected = currentMode == InputMode.STICKER,
                    theme = theme
                ) { onStateChanged(keyboardState.copy(inputMode = InputMode.STICKER)) }

                ToolbarIcon(
                    icon = Icons.Outlined.Translate,
                    isSelected = currentMode == InputMode.TRANSLATE,
                    theme = theme
                ) {
                    onStateChanged(keyboardState.copy(inputMode = InputMode.TRANSLATE))
                    TranslationEngine.prepareTranslator(keyboardState.sourceLanguage, keyboardState.targetLanguage)
                }

                ToolbarIcon(
                    icon = Icons.Outlined.OpenWith,
                    isSelected = currentMode == InputMode.RESIZE,
                    theme = theme
                ) { onStateChanged(keyboardState.copy(inputMode = InputMode.RESIZE)) }

                val context = androidx.compose.ui.platform.LocalContext.current
                ToolbarIcon(
                    icon = Icons.Outlined.Settings,
                    isSelected = false,
                    theme = theme
                ) {
                    val intent = android.content.Intent(context, com.kiyp.app.MainActivity::class.java).apply {
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    context.startActivity(intent)
                }
            } else {
                // Static fixed-slot suggestion strip (zero LazyRow subcomposition overhead)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (latestClip != null) {
                        val isImage = latestClip.startsWith("image://")
                        Surface(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(32.dp)
                                .clickable { onSuggestionCommit(latestClip) },
                            shape = CircleShape,
                            color = theme.specialKeyColor.copy(alpha = 0.35f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, theme.dividerColor)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                if (isImage) {
                                    val imageUrl = latestClip.removePrefix("image://")
                                    coil.compose.AsyncImage(
                                        model = imageUrl,
                                        contentDescription = "Screenshot preview",
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    BasicText(
                                        text = "Screenshot",
                                        style = TextStyle(
                                            color = theme.keyTextColor,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    )
                                } else {
                                    Icon(
                                        Icons.Outlined.ContentPaste,
                                        contentDescription = "Paste",
                                        modifier = Modifier.size(16.dp),
                                        tint = theme.keyTextColor
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    BasicText(
                                        text = if (latestClip.length > 18) latestClip.take(18) + "..." else latestClip,
                                        style = TextStyle(
                                            color = theme.keyTextColor,
                                            fontSize = 14.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.height(22.dp).width(1.dp).background(theme.dividerColor))
                    }

                    val maxSlots = if (latestClip != null) 3 else 4
                    val visibleCount = suggestions.size.coerceAtMost(maxSlots)
                    for (index in 0 until visibleCount) {
                        val sugg = suggestions[index]
                        if (sugg.isNotEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { onSuggestionCommit(sugg) }
                                    .padding(horizontal = 4.dp)
                            ) {
                                BasicText(
                                    text = sugg,
                                    style = TextStyle(
                                        color = theme.keyTextColor,
                                        fontSize = 15.sp,
                                        fontFamily = GoogleSansText,
                                        fontWeight = if (index == 0) FontWeight.Medium else FontWeight.Thin,
                                        textAlign = TextAlign.Center
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index < visibleCount - 1) {
                                Box(modifier = Modifier.height(22.dp).width(1.dp).background(theme.dividerColor))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolbarIcon(
    icon: ImageVector? = null,
    customIcon: @Composable ((tint: Color) -> Unit)? = null,
    isSelected: Boolean,
    theme: KiypTheme,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(theme.toolbarIconSizeDp.dp + 16.dp)
            .background(
                color = if (isSelected) theme.toolbarActiveBackground else Color.Transparent,
                shape = CircleShape
            )
    ) {
        val tint = if (isSelected) theme.toolbarActiveIconColor else theme.toolbarIconColor
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = theme.toolbarIconOpacity),
                modifier = Modifier.size(theme.toolbarIconSizeDp.dp)
            )
        } else if (customIcon != null) {
            customIcon(tint.copy(alpha = theme.toolbarIconOpacity))
        }
    }
}
