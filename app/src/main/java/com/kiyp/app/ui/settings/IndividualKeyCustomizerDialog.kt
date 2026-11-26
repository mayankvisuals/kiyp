package com.kiyp.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiyp.app.theme.IndividualKeyStyle
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.theme.ThemeManager
import com.kiyp.app.ui.KeyboardView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndividualKeyCustomizerDialog(
    themeManager: ThemeManager,
    onDismiss: () -> Unit
) {
    val currentTheme by themeManager.currentTheme.collectAsState()
    var selectedKeyToEdit by remember { mutableStateOf<String?>(null) }
    
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tap any key to customize", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onDismiss) {
                            Text("Done")
                        }
                    }
                }
                
                Box(modifier = Modifier.weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
                    KeyboardView(
                        onTextCommit = {},
                        onBackspace = {},
                        onEnter = {},
                        onImageCommit = {},
                        onAnyKeyTapOverride = { keyData ->
                            selectedKeyToEdit = keyData.styleKey()
                        },
                        baseTheme = currentTheme
                    )
                }
            }
        }
    }
    
    if (selectedKeyToEdit != null) {
        val keyText = if (selectedKeyToEdit == " ") "Space" else selectedKeyToEdit!!
        val existingStyle = currentTheme.individualKeyStyles[keyText] 
            ?: currentTheme.individualKeyStyles[if (keyText == "Space") " " else keyText] 
            ?: IndividualKeyStyle()
        
        var bgColor by remember(keyText) { mutableStateOf(existingStyle.backgroundColor) }
        var textColor by remember(keyText) { mutableStateOf(existingStyle.textColor) }
        var isTextVisible by remember(keyText) { mutableStateOf(existingStyle.isTextVisible) }
        var bgImageUri by remember(keyText) { mutableStateOf(existingStyle.backgroundImageUri) }
        var widthMultiplier by remember(keyText) { mutableStateOf(existingStyle.effectiveWidthMultiplier()) }
        
        var showBgPicker by remember { mutableStateOf(false) }
        var showTextPicker by remember { mutableStateOf(false) }
        val context = androidx.compose.ui.platform.LocalContext.current
        
        val imagePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                try {
                    val keyImagesDir = java.io.File(context.filesDir, "key_images")
                    if (!keyImagesDir.exists()) keyImagesDir.mkdirs()
                    val destFile = java.io.File(keyImagesDir, "key_bg_${System.currentTimeMillis()}.png")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        java.io.FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    bgImageUri = android.net.Uri.fromFile(destFile).toString()
                } catch (e: Exception) {
                    bgImageUri = uri.toString()
                }
            }
        }
        
        if (showBgPicker) {
            ColorPickerDialog(
                initialColor = bgColor ?: currentTheme.keyColor,
                onColorSelected = { bgColor = it },
                onDismiss = { showBgPicker = false }
            )
        }
        
        if (showTextPicker) {
            ColorPickerDialog(
                initialColor = textColor ?: currentTheme.keyTextColor,
                onColorSelected = { textColor = it },
                onDismiss = { showTextPicker = false }
            )
        }
        
        AlertDialog(
            onDismissRequest = { selectedKeyToEdit = null },
            title = { Text("Customize '$keyText'") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Key Width", style = MaterialTheme.typography.bodyMedium)
                            Text("${(widthMultiplier * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = widthMultiplier,
                            onValueChange = { widthMultiplier = it },
                            valueRange = 0.55f..1.85f
                        )
                    }

                    Divider()

                    ColorSettingRow(
                        title = "Background Color",
                        color = bgColor ?: currentTheme.keyColor,
                        onClick = { showBgPicker = true }
                    )
                    ColorSettingRow(
                        title = "Text Color",
                        color = textColor ?: currentTheme.keyTextColor,
                        onClick = { showTextPicker = true }
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Text Visible")
                        Switch(
                            checked = isTextVisible,
                            onCheckedChange = { isTextVisible = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { imagePickerLauncher.launch("image/*") }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Background Image")
                        if (bgImageUri != null) {
                            AsyncImage(
                                model = bgImageUri,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape))
                        }
                    }
                    
                    if (bgImageUri != null) {
                        TextButton(onClick = { bgImageUri = null }) {
                            Text("Remove Image", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val newMap = currentTheme.individualKeyStyles.toMutableMap()
                    newMap[keyText] = existingStyle.copy(
                        backgroundColor = bgColor,
                        textColor = textColor,
                        isTextVisible = isTextVisible,
                        backgroundImageUri = bgImageUri,
                        widthMultiplier = widthMultiplier
                    )
                    themeManager.updateTheme(currentTheme.copy(individualKeyStyles = newMap))
                    selectedKeyToEdit = null
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    // Reset
                    val newMap = currentTheme.individualKeyStyles.toMutableMap()
                    newMap.remove(keyText)
                    themeManager.updateTheme(currentTheme.copy(individualKeyStyles = newMap))
                    selectedKeyToEdit = null
                }) {
                    Text("Reset Key", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}
