package com.kiyp.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.theme.GoogleSansText
import androidx.compose.ui.text.font.FontWeight

import com.kiyp.app.data.translate.TranslationEngine
import androidx.compose.foundation.lazy.itemsIndexed

@Composable
fun KeyboardToolbar(
    keyboardState: KeyboardState,
    theme: KiypTheme,
    latestClip: String? = null,
    hasText: Boolean = false,
    onStateChanged: (KeyboardState) -> Unit,
    onSuggestionCommit: (String) -> Unit
) {
    val currentMode = keyboardState.inputMode
    val suggestions = keyboardState.suggestions
    val isDownloading by TranslationEngine.isDownloadingModel.collectAsState()
    // Automatically manage expanded state based on typing status and smart clip arrival
    var userToggledExpanded by remember { mutableStateOf<Boolean?>(null) }
    val isComposing = hasText || latestClip != null
    
    val isExpanded = if (userToggledExpanded != null) {
        userToggledExpanded!!
    } else {
        !isComposing // Default to open toolbar when not composing
    }
    
    // Reset manual toggle when typing state or clip arrival changes
    LaunchedEffect(latestClip, hasText) {
        userToggledExpanded = null
    }

    val shape = RoundedCornerShape(theme.toolbarCornerRadiusDp.dp)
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
                    animationSpec = androidx.compose.animation.core.tween(300)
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

                    fun lerp(start: Float, stop: Float, fraction: Float): Float {
                        return start + (stop - start) * fraction
                    }

                    // Swap 1 (Top-Left <-> Bottom-Right)
                    val tlX = lerp(xL, xR, swapProgress)
                    val tlY = lerp(yT, yB, swapProgress)
                    val brX = lerp(xR, xL, swapProgress)
                    val brY = lerp(yB, yT, swapProgress)

                    // Swap 2 (Top-Right <-> Bottom-Left)
                    val trX = lerp(xR, xL, swapProgress)
                    val trY = lerp(yT, yB, swapProgress)
                    val blX = lerp(xL, xR, swapProgress)
                    val blY = lerp(yB, yT, swapProgress)

                    // Swap 3 (Mid-Left <-> Mid-Right)
                    val mlX = lerp(xL, xR, swapProgress)
                    val mlY = yM
                    val mrX = lerp(xR, xL, swapProgress)
                    val mrY = yM

                    drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(tlX, tlY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                    drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(trX, trY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                    drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(mlX, mlY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
                    drawRoundRect(color = tint, topLeft = androidx.compose.ui.geometry.Offset(mrX, mrY), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = cornerRadius)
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
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (latestClip != null) {
                    item {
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
                                    Text(
                                        text = "Screenshot",
                                        color = theme.keyTextColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Icon(
                                        Icons.Outlined.ContentPaste,
                                        contentDescription = "Paste",
                                        modifier = Modifier.size(16.dp),
                                        tint = theme.keyTextColor
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (latestClip.length > 20) latestClip.take(20) + "..." else latestClip,
                                        color = theme.keyTextColor,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.height(24.dp).width(1.dp).background(theme.dividerColor))
                    }
                }
                
                itemsIndexed(
                    items = suggestions,
                    key = { index, sugg -> "${index}_$sugg" }
                ) { index, sugg ->
                    if (sugg.isNotEmpty()) {
                        SuggestionItem(sugg, theme) { onSuggestionCommit(sugg) }
                        if (index < suggestions.size - 1) {
                            Box(modifier = Modifier.height(24.dp).width(1.dp).background(theme.dividerColor))
                        }
                    }
                }
            }
        }
    }
}
}



@Composable
fun SuggestionItem(text: String, theme: KiypTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier) {
        Text(
            text = text,
            color = theme.keyTextColor,
            fontSize = 16.sp,
            fontFamily = GoogleSansText,
            fontWeight = FontWeight.Thin,
            maxLines = 1
        )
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
