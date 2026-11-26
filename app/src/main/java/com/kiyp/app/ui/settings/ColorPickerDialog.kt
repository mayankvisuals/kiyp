package com.kiyp.app.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

val presetColors = listOf(
    Color(0xFFF7F5FF), Color(0xFF141218), Color(0xFFFFFFFF), Color(0xFF211F26),
    Color(0xFFE8E0FF), Color(0xFFD0BCFF), Color(0xFF6750A4), Color(0xFF4F378B),
    Color(0xFFF44336), Color(0xFFE91E63), Color(0xFF9C27B0), Color(0xFF673AB7),
    Color(0xFF3F51B5), Color(0xFF2196F3), Color(0xFF03A9F4), Color(0xFF00BCD4),
    Color(0xFF009688), Color(0xFF4CAF50), Color(0xFF8BC34A), Color(0xFFCDDC39),
    Color(0xFFFFEB3B), Color(0xFFFFC107), Color(0xFFFF9800), Color(0xFFFF5722),
    Color(0xFF795548), Color(0xFF9E9E9E), Color(0xFF607D8B), Color(0xFF000000)
)

fun Color.toHexString(): String {
    return String.format("#%06X", (0xFFFFFF and this.toArgb()))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerDialog(
    initialColor: Color,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember { mutableStateOf(initialColor) }
    var hexInput by remember { mutableStateOf(initialColor.toHexString().removePrefix("#")) }
    var isHexError by remember { mutableStateOf(false) }

    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(initialColor.toArgb(), hsv)
    var hue by remember { mutableStateOf(hsv[0]) }
    var saturation by remember { mutableStateOf(hsv[1]) }
    var value by remember { mutableStateOf(hsv[2]) }

    fun updateColorFromHsv() {
        selectedColor = Color.hsv(hue, saturation, value)
        hexInput = selectedColor.toHexString().removePrefix("#")
        isHexError = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Select Color", style = MaterialTheme.typography.titleLarge)
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Color Preview
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(selectedColor)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
                
                Spacer(modifier = Modifier.height(16.dp))

                // SV Box (saturation X, value Y)
                Canvas(modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            saturation = (offset.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                            updateColorFromHsv()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                            value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            updateColorFromHsv()
                        }
                    }
                ) {
                    val hueColor = Color.hsv(hue, 1f, 1f)
                    val satGradient = Brush.horizontalGradient(colors = listOf(Color.White, hueColor))
                    val valGradient = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black))
                    drawRect(satGradient)
                    drawRect(valGradient)
                    
                    val thumbX = saturation * size.width
                    val thumbY = (1f - value) * size.height
                    drawCircle(Color.White, radius = 12f, center = Offset(thumbX, thumbY))
                    drawCircle(Color.Black, radius = 12f, center = Offset(thumbX, thumbY), style = Stroke(2f))
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Hue bar (horizontal)
                Canvas(modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            hue = (offset.x / size.width).coerceIn(0f, 1f) * 360f
                            updateColorFromHsv()
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            val percent = (change.position.x / size.width).coerceIn(0f, 1f)
                            hue = percent * 360f
                            updateColorFromHsv()
                        }
                    }
                ) {
                    val sweep = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                        )
                    )
                    drawRect(sweep)
                    val thumbX = (hue / 360f) * size.width
                    drawCircle(Color.White, radius = 12f, center = Offset(thumbX, size.height / 2))
                    drawCircle(Color.Black, radius = 12f, center = Offset(thumbX, size.height / 2), style = Stroke(2f))
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                // Hex Input
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { input ->
                        val cleanInput = input.replace(Regex("[^0-9a-fA-F]"), "")
                        val limitedInput = if (cleanInput.length > 8) cleanInput.substring(0, 8) else cleanInput
                        hexInput = limitedInput
                        
                        try {
                            var toParse = limitedInput
                            if (toParse.length == 3) {
                                toParse = toParse.map { "$it$it" }.joinToString("")
                            }
                            if (toParse.length == 6 || toParse.length == 8) {
                                val parsedColor = android.graphics.Color.parseColor("#$toParse")
                                selectedColor = Color(parsedColor)
                                android.graphics.Color.colorToHSV(parsedColor, hsv)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                                isHexError = false
                            } else {
                                isHexError = true
                            }
                        } catch (e: Exception) {
                            isHexError = true
                        }
                    },
                    label = { Text("HEX Code") },
                    prefix = { Text("#") },
                    isError = isHexError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Preset Grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(32.dp),
                    modifier = Modifier.height(80.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(presetColors) { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedColor == color) 2.dp else 1.dp,
                                    color = if (selectedColor == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedColor = color
                                    hexInput = color.toHexString().removePrefix("#")
                                    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    value = hsv[2]
                                    isHexError = false
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { 
                            if (!isHexError) {
                                onColorSelected(selectedColor) 
                                onDismiss()
                            }
                        },
                        enabled = !isHexError
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
