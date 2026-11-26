package com.kiyp.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiyp.app.data.clipboard.ClipboardRepository
import com.kiyp.app.theme.GoogleSansText
import com.kiyp.app.theme.KiypTheme

@Composable
fun ClipboardPanel(
    theme: KiypTheme,
    onClipTap: (String) -> Unit,
    onBackTap: () -> Unit
) {
    val history by ClipboardRepository.history.collectAsState()

    val exactHeight = theme.toolbarMarginTopDp + theme.toolbarHeightDp + theme.toolbarMarginBottomDp + (4 * (theme.keyHeightDp + theme.keySpacingDp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(exactHeight.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackTap) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = theme.keyTextColor
                    )
                }
                Text(
                    text = "Clipboard History",
                    color = theme.keyTextColor,
                    fontSize = 14.sp,
                    fontFamily = GoogleSansText,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            if (history.isNotEmpty()) {
                IconButton(onClick = { ClipboardRepository.clearHistory() }) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = "Clear all",
                        tint = theme.keyTextColor
                    )
                }
            }
        }

        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No recent clips",
                    color = theme.hintColor,
                    fontSize = 16.sp,
                    fontFamily = GoogleSansText
                )
            }
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(history) { clip ->
                    Surface(
                        shape = RoundedCornerShape(theme.cornerRadiusDp.dp),
                        color = theme.keyColor.copy(alpha = theme.keyOpacity),
                        shadowElevation = if (theme.keyShadowEnabled) theme.keyElevationDp.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(theme.cornerRadiusDp.dp))
                            .clickable { onClipTap(clip) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            val isImage = clip.startsWith("image://")
                            if (isImage) {
                                val uriString = clip.removePrefix("image://")
                                coil.compose.AsyncImage(
                                    model = uriString,
                                    contentDescription = "Clipboard Image",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = clip,
                                    color = theme.keyTextColor,
                                    fontSize = 14.sp,
                                    fontFamily = GoogleSansText,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { ClipboardRepository.removeClip(clip) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete",
                                        tint = theme.hintColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
