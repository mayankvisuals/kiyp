package com.kiyp.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.kiyp.app.data.emoji.EmojiItem
import com.kiyp.app.data.emoji.EmojiRepository
import com.kiyp.app.data.emoji.PreferencesRepository
import com.kiyp.app.data.emoji.SkinVariation
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.util.FeedbackHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

sealed class EmojiGridItem {
    data class Header(val title: String, val tabIndex: Int) : EmojiGridItem()
    data class Emoji(val emojiStr: String) : EmojiGridItem()
}

@Composable
fun EmojiPanel(
    keyboardState: KeyboardState,
    theme: KiypTheme,
    onEmojiTap: (String) -> Unit,
    onEmojiLongPress: (String) -> Unit,
    onClearFusion: () -> Unit,
    onImageCommit: (String) -> Unit,
    onSwitchToAlphabet: () -> Unit,
    onBackspace: () -> Unit
) {
    var selectedTabIndex by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val prefs = remember(context) { PreferencesRepository(context.applicationContext) }
    val recentEmojis = remember { prefs.getRecentEmojis() }
    // Plain mutable list avoids recomposing the entire EmojiPanel on every emoji tap
    val pendingRecentEmojis = remember { mutableListOf<String>() }

    DisposableEffect(Unit) {
        onDispose {
            if (pendingRecentEmojis.isNotEmpty()) {
                val toSave = pendingRecentEmojis.toList()
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    toSave.forEach { prefs.addRecentEmoji(it) }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!EmojiRepository.isLoaded) {
            EmojiRepository.loadEmojis(context)
        }
    }

    val isLoaded by EmojiRepository.isLoadedState.collectAsState()
    val precomputedItems = EmojiRepository.precomputedGridItems

    val configuration = LocalConfiguration.current
    val panelHeight = remember(configuration.screenHeightDp) {
        configuration.screenHeightDp.dp * 0.40f
    }
    val view = LocalView.current
    val density = LocalDensity.current
    val emojiTextStyle = remember { TextStyle(fontSize = 26.sp) }

    Column(modifier = Modifier.fillMaxWidth().height(panelHeight)) {
        var showSkinTonePopupFor by remember { mutableStateOf<EmojiItem?>(null) }

        if (keyboardState.selectedFusionEmojis.isNotEmpty()) {
            EmojiFusionPanel(
                selectedEmojis = keyboardState.selectedFusionEmojis,
                theme = theme,
                onClear = onClearFusion,
                onInsert = onImageCommit
            )
        }

        if (!isLoaded || precomputedItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                Text("Loading Emojis...", color = theme.keyTextColor)
            }
        } else {
            val hasRecents = recentEmojis.isNotEmpty()
            val tabs = remember(EmojiRepository.precomputedTabNames, hasRecents) {
                if (hasRecents) listOf("Recent") + EmojiRepository.precomputedTabNames
                else EmojiRepository.precomputedTabNames
            }

            val listState = rememberLazyGridState()
            val coroutineScope = rememberCoroutineScope()

            val (flattenedItems, itemToTabIndex, headerPositions) = remember(precomputedItems, recentEmojis) {
                val baseTabMap = EmojiRepository.precomputedItemToTab
                val headers = HashMap<Int, Int>(tabs.size)

                if (recentEmojis.isEmpty()) {
                    precomputedItems.forEachIndexed { idx, item ->
                        if (item is EmojiGridItem.Header) {
                            headers[item.tabIndex] = idx
                        }
                    }
                    Triple(precomputedItems, baseTabMap, headers)
                } else {
                    val recentCount = 1 + recentEmojis.size
                    val combined = ArrayList<EmojiGridItem>(recentCount + precomputedItems.size)
                    val mapping = IntArray(recentCount + precomputedItems.size)

                    headers[0] = 0
                    combined.add(EmojiGridItem.Header("Recent", 0))
                    mapping[0] = 0

                    var cursor = 1
                    for (rEmoji in recentEmojis) {
                        combined.add(EmojiGridItem.Emoji(rEmoji))
                        mapping[cursor++] = 0
                    }

                    for (i in precomputedItems.indices) {
                        val item = precomputedItems[i]
                        val shiftedTab = if (i < baseTabMap.size) baseTabMap[i] + 1 else 1
                        if (item is EmojiGridItem.Header) {
                            headers[shiftedTab] = cursor
                        }
                        combined.add(item)
                        mapping[cursor++] = shiftedTab
                    }
                    Triple(combined, mapping, headers)
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
                containerColor = theme.toolbarBackgroundColor,
                contentColor = theme.keyTextColor,
                edgePadding = 8.dp
            ) {
                tabs.forEachIndexed { index, tabName ->
                    val icon = when (tabName) {
                        "Recent" -> Icons.Outlined.Schedule
                        "Smileys & Emotion" -> Icons.Outlined.Face
                        "People & Body" -> Icons.Outlined.Person
                        "Animals & Nature" -> Icons.Outlined.Star
                        "Food & Drink" -> Icons.Outlined.ShoppingCart
                        "Travel & Places" -> Icons.Outlined.Place
                        "Activities" -> Icons.Outlined.PlayArrow
                        "Objects" -> Icons.Outlined.Info
                        "Symbols" -> Icons.Outlined.Warning
                        "Flags" -> Icons.Outlined.Home
                        else -> Icons.Outlined.Face
                    }
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
                            selectedTabIndex = index
                            val headerIdx = headerPositions[index]
                            if (headerIdx != null) {
                                coroutineScope.launch {
                                    listState.scrollToItem(headerIdx)
                                }
                            }
                        },
                        icon = { Icon(imageVector = icon, contentDescription = tabName, tint = theme.keyTextColor) }
                    )
                }
            }

            val currentTabIdx by remember(itemToTabIndex) {
                derivedStateOf {
                    val idx = listState.firstVisibleItemIndex
                    if (idx in itemToTabIndex.indices) itemToTabIndex[idx] else 0
                }
            }
            LaunchedEffect(currentTabIdx) {
                if (currentTabIdx != selectedTabIndex) {
                    selectedTabIndex = currentTabIdx
                }
            }

            val popupEmojiString = showSkinTonePopupFor?.getEmojiString()
            val popupOffsetY = remember(density) { with(density) { (-68).dp.roundToPx() } }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 44.dp),
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp)
            ) {
                items(
                    count = flattenedItems.size,
                    span = { index ->
                        if (flattenedItems[index] is EmojiGridItem.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                    },
                    key = { index ->
                        when (val item = flattenedItems[index]) {
                            is EmojiGridItem.Header -> "h_${item.title}"
                            is EmojiGridItem.Emoji -> "e_${item.emojiStr}_${itemToTabIndex.getOrElse(index) { 0 }}"
                        }
                    },
                    contentType = { index ->
                        if (flattenedItems[index] is EmojiGridItem.Header) "header" else "emoji"
                    }
                ) { index ->
                    when (val item = flattenedItems[index]) {
                        is EmojiGridItem.Header -> {
                            BasicText(
                                text = item.title,
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    color = theme.keyTextColor.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp)
                            )
                        }
                        is EmojiGridItem.Emoji -> {
                            val emojiStr = item.emojiStr
                            val showPopup = popupEmojiString == emojiStr
                            EmojiCell(
                                emojiStr = emojiStr,
                                emojiTextStyle = emojiTextStyle,
                                showPopup = showPopup,
                                skinVariations = if (showPopup) showSkinTonePopupFor?.skinVariations else null,
                                popupOffsetY = popupOffsetY,
                                theme = theme,
                                onTap = { tapped ->
                                    FeedbackHelper.playKeyPressFeedback(
                                        view = view,
                                        isHapticEnabled = theme.isHapticEnabled,
                                        hapticDurationMs = theme.hapticDurationMs,
                                        isSoundEnabled = theme.isSoundEnabled,
                                        soundVolume = theme.soundVolume
                                    )
                                    pendingRecentEmojis.add(tapped)
                                    onEmojiTap(tapped)
                                },
                                onLongPress = {
                                    val eItem = EmojiRepository.getEmojiByString(emojiStr)
                                    if (eItem != null && eItem.skinVariations != null) {
                                        showSkinTonePopupFor = eItem
                                    }
                                },
                                onDismissPopup = { showSkinTonePopupFor = null }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(theme.specialKeyColor)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = {
                    FeedbackHelper.playKeyPressFeedback(
                        view = view,
                        isHapticEnabled = theme.isHapticEnabled,
                        hapticDurationMs = theme.hapticDurationMs,
                        isSoundEnabled = theme.isSoundEnabled,
                        soundVolume = theme.soundVolume
                    )
                    onSwitchToAlphabet()
                }
            ) {
                Text("ABC", color = theme.specialKeyTextColor, fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    FeedbackHelper.playKeyPressFeedback(
                        view = view,
                        isHapticEnabled = theme.isHapticEnabled,
                        hapticDurationMs = theme.hapticDurationMs,
                        isSoundEnabled = theme.isSoundEnabled,
                        soundVolume = theme.soundVolume
                    )
                    onBackspace()
                }
            ) {
                Icon(Icons.Outlined.KeyboardBackspace, contentDescription = "Backspace", tint = theme.specialKeyTextColor)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmojiCell(
    emojiStr: String,
    emojiTextStyle: TextStyle,
    showPopup: Boolean,
    skinVariations: Map<String, SkinVariation>?,
    popupOffsetY: Int,
    theme: KiypTheme,
    onTap: (String) -> Unit,
    onLongPress: () -> Unit,
    onDismissPopup: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .combinedClickable(
                onClick = { onTap(emojiStr) },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text = emojiStr, style = emojiTextStyle)

        if (showPopup) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = androidx.compose.ui.unit.IntOffset(0, popupOffsetY),
                onDismissRequest = onDismissPopup
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = theme.popupColor,
                    shadowElevation = 8.dp
                ) {
                    Row(modifier = Modifier.padding(8.dp)) {
                        Box(
                            modifier = Modifier.size(48.dp).clickable {
                                onTap(emojiStr)
                                onDismissPopup()
                            },
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(text = emojiStr, style = emojiTextStyle)
                        }
                        skinVariations?.values?.forEach { variation ->
                            val vStr = variation.getEmojiString()
                            Box(
                                modifier = Modifier.size(48.dp).clickable {
                                    onTap(vStr)
                                    onDismissPopup()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(text = vStr, style = emojiTextStyle)
                            }
                        }
                    }
                }
            }
        }
    }
}
