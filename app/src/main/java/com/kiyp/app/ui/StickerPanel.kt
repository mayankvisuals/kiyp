package com.kiyp.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kiyp.app.theme.KiypTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StickerPanel(
    theme: KiypTheme,
    onSwitchToAlphabet: () -> Unit,
    onCreateStickerClick: () -> Unit,
    onStickerClick: (android.net.Uri) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val stickersDir = java.io.File(context.filesDir, "stickers")
    var allStickers by remember { mutableStateOf<List<String>>(emptyList()) }
    var stickerToDeletePath by remember { mutableStateOf<String?>(null) }
    
    LaunchedEffect(Unit) {
        // Trigger Drive sync when sticker panel opens
        launch(Dispatchers.IO) {
            com.kiyp.app.data.sync.DriveSyncManager.syncStickers(context)
        }
        
        while (true) {
            if (stickersDir.exists()) {
                val files = stickersDir.listFiles { _, name -> name.endsWith(".png") }
                    ?.sortedByDescending { it.lastModified() }
                    ?.map { it.absolutePath } ?: emptyList()
                if (allStickers != files) {
                    allStickers = files
                }
            }
            kotlinx.coroutines.delay(2000)
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenHeightDp = configuration.screenHeightDp.dp
    val panelHeight = screenHeightDp * 0.40f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .background(theme.backgroundColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sticker Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                contentPadding = PaddingValues(bottom = 60.dp), // space for ABC button
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    // Create New Sticker Tile
                    Surface(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(theme.cornerRadiusDp.dp))
                            .clickable { onCreateStickerClick() },
                        color = theme.keyColor.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(theme.cornerRadiusDp.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Create", tint = theme.keyTextColor)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Create", color = theme.keyTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                
                items(allStickers) { stickerPath ->
                    Surface(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(theme.cornerRadiusDp.dp))
                            .combinedClickable(
                                onClick = { onStickerClick(android.net.Uri.fromFile(java.io.File(stickerPath))) },
                                onLongClick = { stickerToDeletePath = stickerPath }
                            )
                            .background(theme.keyColor.copy(alpha = 0.2f)),
                        color = Color.Transparent,
                        shape = RoundedCornerShape(theme.cornerRadiusDp.dp)
                    ) {
                        AsyncImage(
                            model = stickerPath,
                            contentDescription = "Sticker",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Inline Confirmation Overlay (Safe for IME Context, No Window BadTokenException)
        if (stickerToDeletePath != null) {
            val path = stickerToDeletePath!!
            val file = java.io.File(path)
            
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable { stickerToDeletePath = null },
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth(0.85f),
                    shape = RoundedCornerShape(16.dp),
                    color = theme.keyColor,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Delete Sticker?",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = theme.keyTextColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Delete this sticker from device and Google Drive?",
                            fontSize = 13.sp,
                            color = theme.keyTextColor.copy(alpha = 0.8f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { stickerToDeletePath = null }) {
                                Text("Cancel", color = theme.keyTextColor)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val fileName = file.name
                                    if (file.exists()) {
                                        file.delete()
                                    }
                                    allStickers = allStickers.filter { it != path }
                                    stickerToDeletePath = null
                                    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                                        com.kiyp.app.data.sync.DriveSyncManager.deleteSticker(context, fileName)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935))
                            ) {
                                Text("Delete", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Floating ABC Button
        FloatingActionButton(
            onClick = onSwitchToAlphabet,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = theme.specialKeyColor,
            contentColor = theme.keyTextColor,
            shape = CircleShape
        ) {
            Icon(Icons.Outlined.Keyboard, contentDescription = "Keyboard")
        }
    }
}
