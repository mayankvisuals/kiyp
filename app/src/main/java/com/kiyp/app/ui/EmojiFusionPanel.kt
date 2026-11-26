package com.kiyp.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.data.emoji.EmojiKitchenRepository

@Composable
fun EmojiFusionPanel(
    selectedEmojis: List<String>,
    theme: KiypTheme,
    onClear: () -> Unit,
    onInsert: (String) -> Unit
) {
    val context = LocalContext.current
    
    LaunchedEffect(Unit) {
        if (!EmojiKitchenRepository.isLoaded) {
            EmojiKitchenRepository.loadKitchenMap(context)
        }
    }

    if (selectedEmojis.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (EmojiKitchenRepository.isLoaded) {
                    val base = selectedEmojis.last()
                    val baseHex = stringToHex(base)
                    
                    val urlsToShow = mutableSetOf<String>()
                    val supportedUrls = EmojiKitchenRepository.getSupportedCombinations(baseHex)
                    
                    if (selectedEmojis.size >= 2) {
                        val prev = selectedEmojis[selectedEmojis.size - 2]
                        val prevHex = stringToHex(prev)
                        
                        val specificFusionUrl = supportedUrls.firstOrNull { 
                            it.contains("/u$prevHex/u${prevHex}_u$baseHex.png") || 
                            it.contains("/u$baseHex/u${baseHex}_u$prevHex.png")
                        }
                        
                        if (specificFusionUrl != null) {
                            urlsToShow.add(specificFusionUrl)
                        }
                    } else {
                        val specificFusionUrl = supportedUrls.firstOrNull { 
                            it.contains("/u$baseHex/u${baseHex}_u$baseHex.png")
                        }
                        if (specificFusionUrl != null) {
                            urlsToShow.add(specificFusionUrl)
                        }
                    }
                    
                    val finalUrls = urlsToShow.toList()
                    
                    items(finalUrls.size) { index ->
                        val url = finalUrls[index]
                        val vercelUrl = try {
                            if (url.contains("gstatic.com")) {
                                val filename = url.substringAfterLast("/").substringBeforeLast(".png")
                                val sanitized = filename.replace("u", "")
                                "https://emojik.vercel.app/s/$sanitized"
                            } else {
                                url
                            }
                        } catch (e: Exception) {
                            url
                        }
                        MockFusionResult(vercelUrl, theme) { imageUrl ->
                            onInsert(imageUrl)
                            onClear() // Auto-clear after insertion
                        }
                    }
                } else {
                    item {
                        Text("Loading Kitchen...", color = theme.keyTextColor)
                    }
                }
            }
        }
    }
}

fun stringToHex(str: String): String {
    val hexes = mutableListOf<String>()
    var i = 0
    while (i < str.length) {
        val codePoint = str.codePointAt(i)
        hexes.add(Integer.toHexString(codePoint))
        i += Character.charCount(codePoint)
    }
    return hexes.filter { it != "fe0f" }.joinToString("-")
}

@Composable
fun MockFusionResult(imageUrl: String, theme: KiypTheme, onClick: (String) -> Unit) {
    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(true)
            .build()
    )
    val state = painter.state
    
    if (state !is AsyncImagePainter.State.Error) {
        Surface(
            shape = RoundedCornerShape(theme.cornerRadiusDp.dp),
            color = theme.accentColor.copy(alpha = 0.2f),
            modifier = Modifier
                .size(60.dp)
                .clickable { onClick(imageUrl) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(
                    painter = painter,
                    contentDescription = "Fused Emoji",
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            }
        }
    }
}
