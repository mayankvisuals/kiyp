package com.kiyp.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import com.kiyp.app.theme.KiypTheme
import com.kiyp.app.theme.ThemeManager
import com.kiyp.app.ui.KeyboardView
import com.google.firebase.auth.FirebaseUser

data class SettingsCategory(
    val id: Int,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeEditorScreen(
    themeManager: ThemeManager,
    currentUser: FirebaseUser? = null,
    initialSubScreen: Int? = null,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val rawTheme by themeManager.currentTheme.collectAsState()
    val currentTheme = com.kiyp.app.theme.resolveComposeDynamicTheme(rawTheme)
    val customThemes by themeManager.customThemes.collectAsState()
    
    var activeSubScreen by remember(initialSubScreen) { mutableStateOf(initialSubScreen) }
    val categories = remember {
        listOf(
            SettingsCategory(0, "Themes", "Presets, custom themes & visual cards", Icons.Outlined.Palette),
            SettingsCategory(1, "Appearance", "Background color, wallpaper & acrylic blur", Icons.Outlined.FormatPaint),
            SettingsCategory(2, "Layout & Size", "Corner radius, width scale & side padding", Icons.Outlined.AspectRatio),
            SettingsCategory(3, "Keys & Styling", "Key colors, borders, shadows & special keys", Icons.Outlined.Keyboard),
            SettingsCategory(4, "Toolbar", "Toolbar colors, icon colors & actions", Icons.Outlined.Build),
            SettingsCategory(5, "Haptic & Sound", "Vibration duration & typing sound volume", Icons.Outlined.VolumeUp),
            SettingsCategory(6, "Advanced", "Auto-correction, auto contrast & per-key customizer", Icons.Outlined.Tune),
            SettingsCategory(7, "Account & Cloud Sync", "Google sign-in & sticker sync", Icons.Outlined.AccountCircle)
        )
    }

    var colorPickerTarget by remember { mutableStateOf<String?>(null) }
    
    var imagePickerTarget by remember { mutableStateOf<String?>(null) }
    val imagePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        uri?.let {
            val uriStr = it.toString()
            when (imagePickerTarget) {
                "background" -> themeManager.updateTheme(currentTheme.copy(backgroundImageUri = uriStr))
                "keys" -> themeManager.updateTheme(currentTheme.copy(keyBackgroundImageUri = uriStr))
                "toolbar" -> themeManager.updateTheme(currentTheme.copy(toolbarBackgroundImageUri = uriStr))
            }
        }
        imagePickerTarget = null
    }

    if (colorPickerTarget != null) {
        val initialColor = when(colorPickerTarget) {
            "keyboardBackground" -> currentTheme.backgroundColor
            "keyColor" -> currentTheme.keyColor
            "specialKeyColor" -> currentTheme.specialKeyColor
            "enterKeyColor" -> currentTheme.enterKeyColor
            "toolbarBackgroundColor" -> currentTheme.toolbarBackgroundColor
            else -> Color.White
        }
        
        ColorPickerDialog(
            initialColor = initialColor,
            onColorSelected = { color ->
                when(colorPickerTarget) {
                    "keyboardBackground" -> themeManager.updateTheme(currentTheme.copy(backgroundColor = color))
                    "keyColor" -> themeManager.updateTheme(currentTheme.copy(keyColor = color))
                    "specialKeyColor" -> themeManager.updateTheme(currentTheme.copy(specialKeyColor = color))
                    "enterKeyColor" -> themeManager.updateTheme(currentTheme.copy(enterKeyColor = color))
                    "toolbarBackgroundColor" -> themeManager.updateTheme(currentTheme.copy(toolbarBackgroundColor = color))
                }
                
                if (colorPickerTarget?.startsWith("adv_bg_") == true) {
                    val keyChar = colorPickerTarget!!.removePrefix("adv_bg_")
                    val existingStyle = currentTheme.individualKeyStyles[keyChar] ?: com.kiyp.app.theme.IndividualKeyStyle()
                    val updatedMap = currentTheme.individualKeyStyles.toMutableMap()
                    updatedMap[keyChar] = existingStyle.copy(backgroundColor = color)
                    themeManager.updateTheme(currentTheme.copy(individualKeyStyles = updatedMap))
                }
                
                if (colorPickerTarget?.startsWith("adv_txt_") == true) {
                    val keyChar = colorPickerTarget!!.removePrefix("adv_txt_")
                    val existingStyle = currentTheme.individualKeyStyles[keyChar] ?: com.kiyp.app.theme.IndividualKeyStyle()
                    val updatedMap = currentTheme.individualKeyStyles.toMutableMap()
                    updatedMap[keyChar] = existingStyle.copy(textColor = color)
                    themeManager.updateTheme(currentTheme.copy(individualKeyStyles = updatedMap))
                }
            },
            onDismiss = { colorPickerTarget = null }
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        
        // Dynamic Header Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeSubScreen != null) {
                    IconButton(onClick = { activeSubScreen = null }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
                
                Text(
                    text = if (activeSubScreen == null) "Kiyp Settings" 
                           else categories.firstOrNull { it.id == activeSubScreen }?.title ?: "Customize",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Live Preview (Pinned - only for customizable sub-screens: Appearance, Layout, Keys, Toolbar, Haptic, Advanced)
        if (activeSubScreen != null && activeSubScreen !in listOf(0, 7)) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 4.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)) {
                    KeyboardView(
                        onTextCommit = {},
                        onBackspace = {},
                        onEnter = {},
                        onImageCommit = {},
                        baseTheme = currentTheme
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (activeSubScreen == null) {
                Text(
                    text = "Preferences & Customization",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )

                categories.forEach { category ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeSubScreen = category.id },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = category.title,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = category.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Open",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                when (activeSubScreen) {
                    0 -> ThemesTab(currentTheme, customThemes, themeManager)
                    1 -> AppearanceTab(currentTheme, themeManager, onOpenColorPicker = { colorPickerTarget = it }, onOpenImagePicker = { imagePickerTarget = it; imagePickerLauncher.launch("image/*") })
                    2 -> LayoutTab(currentTheme, themeManager)
                    3 -> {
                        KeysTab(currentTheme, themeManager, onOpenColorPicker = { colorPickerTarget = it }, onOpenImagePicker = { imagePickerTarget = it; imagePickerLauncher.launch("image/*") })
                        Spacer(modifier = Modifier.height(16.dp))
                        SpecialKeysTab(currentTheme, themeManager, onOpenColorPicker = { colorPickerTarget = it })
                    }
                    4 -> ToolbarTab(currentTheme, themeManager, onOpenColorPicker = { colorPickerTarget = it }, onOpenImagePicker = { imagePickerTarget = it; imagePickerLauncher.launch("image/*") })
                    5 -> FeedbackTab(currentTheme, themeManager)
                    6 -> AdvancedTab(currentTheme, themeManager)
                    7 -> AccountTab(currentUser, onSignIn, onSignOut)
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (activeSubScreen != 0 && activeSubScreen != 5) {
                    OutlinedButton(
                        onClick = {
                            val defaultTheme = KiypTheme.Light
                            val resetTheme = when (activeSubScreen) {
                                1 -> currentTheme.copy(
                                    backgroundColor = defaultTheme.backgroundColor,
                                    keyboardOpacity = defaultTheme.keyboardOpacity,
                                    isAcrylicBlurEnabled = defaultTheme.isAcrylicBlurEnabled,
                                    acrylicBlurRadius = defaultTheme.acrylicBlurRadius
                                )
                                2 -> currentTheme.copy(
                                    keyboardHeightDp = defaultTheme.keyboardHeightDp,
                                    cornerRadiusDp = defaultTheme.cornerRadiusDp,
                                    keyboardWidthFraction = defaultTheme.keyboardWidthFraction,
                                    keyboardMarginHorizontalDp = defaultTheme.keyboardMarginHorizontalDp,
                                    isFloating = defaultTheme.isFloating,
                                    showNumberRow = defaultTheme.showNumberRow,
                                    numberRowWidthFraction = null,
                                    qwertyRowWidthFraction = null,
                                    asdfRowWidthFraction = null,
                                    zxcvKeyWidthScale = null,
                                    zxcvRowWidthFraction = null,
                                    bottomRowWidthFraction = null
                                )
                                3 -> currentTheme.copy(
                                    keyColor = defaultTheme.keyColor,
                                    keyOpacity = defaultTheme.keyOpacity,
                                    keyTextColor = defaultTheme.keyTextColor,
                                    specialKeyColor = defaultTheme.specialKeyColor,
                                    specialKeyTextColor = defaultTheme.specialKeyTextColor,
                                    enterKeyColor = defaultTheme.enterKeyColor,
                                    enterKeyTextColor = defaultTheme.enterKeyTextColor
                                )
                                4 -> currentTheme.copy(
                                    toolbarBackgroundColor = defaultTheme.toolbarBackgroundColor,
                                    toolbarIconColor = defaultTheme.toolbarIconColor,
                                    toolbarActiveBackground = defaultTheme.toolbarActiveBackground,
                                    toolbarActiveIconColor = defaultTheme.toolbarActiveIconColor
                                )
                                6 -> currentTheme.copy(
                                    individualKeyStyles = emptyMap(),
                                    autoContrastEnabled = false,
                                    autoCorrectionEnabled = false
                                )
                                else -> currentTheme
                            }
                            themeManager.updateTheme(resetTheme)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Section Settings")
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun AppearanceTab(theme: KiypTheme, themeManager: ThemeManager, onOpenColorPicker: (String) -> Unit, onOpenImagePicker: (String) -> Unit = {}) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            ColorSettingRow(
                title = "Keyboard Background",
                color = theme.backgroundColor,
                onClick = { onOpenColorPicker("keyboardBackground") }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Keyboard Opacity",
                value = theme.keyboardOpacity,
                onValueChange = { themeManager.updateTheme(theme.copy(keyboardOpacity = it)) },
                range = 0.0f..1.0f,
                valueText = "${(theme.keyboardOpacity * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SwitchSettingRow(
                title = "Share Background Image",
                subtitle = "Use the same background image for the keyboard and toolbar",
                checked = theme.shareBackgroundImage,
                onCheckedChange = { themeManager.updateTheme(theme.copy(shareBackgroundImage = it)) }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenImagePicker("background") }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Keyboard Background Image", style = MaterialTheme.typography.bodyLarge)
                    Text(if (theme.backgroundImageUri != null) "Custom image set" else "No image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (theme.backgroundImageUri != null) {
                    IconButton(onClick = { themeManager.updateTheme(theme.copy(backgroundImageUri = null)) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Remove Image")
                    }
                } else {
                    Button(onClick = { onOpenImagePicker("background") }) {
                        Text("Pick Image")
                    }
                }
            }
        }
    }
}

@Composable
fun KeysTab(theme: KiypTheme, themeManager: ThemeManager, onOpenColorPicker: (String) -> Unit, onOpenImagePicker: (String) -> Unit = {}) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            ColorSettingRow(
                title = "Key Color",
                color = theme.keyColor,
                onClick = { onOpenColorPicker("keyColor") }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Key Opacity",
                value = theme.keyOpacity,
                onValueChange = { themeManager.updateTheme(theme.copy(keyOpacity = it)) },
                range = 0.0f..1.0f,
                valueText = "${(theme.keyOpacity * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenImagePicker("keys") }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Key Background Image", style = MaterialTheme.typography.bodyLarge)
                    Text(if (theme.keyBackgroundImageUri != null) "Custom image set" else "No image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (theme.keyBackgroundImageUri != null) {
                    IconButton(onClick = { themeManager.updateTheme(theme.copy(keyBackgroundImageUri = null)) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Remove Image")
                    }
                } else {
                    Button(onClick = { onOpenImagePicker("keys") }) {
                        Text("Pick Image")
                    }
                }
            }
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SwitchSettingRow(
                title = "Acrylic Blur Matte (Frost)",
                subtitle = "Makes keys pop with a frosted glass look",
                checked = theme.keyAcrylicBlurEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(keyAcrylicBlurEnabled = it)) }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Key Corner Radius",
                value = theme.keyCornerRadiusDp,
                onValueChange = { themeManager.updateTheme(theme.copy(keyCornerRadiusDp = it)) },
                range = 4f..28f,
                valueText = "${theme.keyCornerRadiusDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Key Spacing",
                subtitle = "Lower spacing = wider keys (0dp = maximum key width)",
                value = theme.keySpacingDp,
                onValueChange = { themeManager.updateTheme(theme.copy(keySpacingDp = it)) },
                range = 0f..16f,
                valueText = "${theme.keySpacingDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Key Height",
                value = theme.keyHeightDp,
                onValueChange = { themeManager.updateTheme(theme.copy(keyHeightDp = it)) },
                range = 36f..100f,
                valueText = "${theme.keyHeightDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SliderSettingRow(
                title = "Side Padding (Left / Right)",
                subtitle = "Set to 0dp for 100% full screen edge-to-edge keys",
                value = theme.keyboardMarginHorizontalDp,
                onValueChange = { themeManager.updateTheme(theme.copy(keyboardMarginHorizontalDp = it)) },
                range = 0f..32f,
                valueText = "${theme.keyboardMarginHorizontalDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SwitchSettingRow(
                title = "Key Shadow",
                subtitle = "Enable shadow for keys",
                checked = theme.keyShadowEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(keyShadowEnabled = it)) }
            )
            
            if (theme.keyShadowEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                SliderSettingRow(
                    title = "Shadow Intensity",
                    value = theme.shadowIntensity,
                    onValueChange = { themeManager.updateTheme(theme.copy(shadowIntensity = it)) },
                    range = 0f..0.2f,
                    valueText = "${(theme.shadowIntensity * 100).toInt()}%"
                )
            }
            
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SwitchSettingRow(
                title = "Key Border",
                subtitle = "Enable border for keys",
                checked = theme.keyBorderEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(keyBorderEnabled = it)) }
            )
        }
    }
}

@Composable
fun SpecialKeysTab(theme: KiypTheme, themeManager: ThemeManager, onOpenColorPicker: (String) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            ColorSettingRow(
                title = "Special Key Color",
                color = theme.specialKeyColor,
                onClick = { onOpenColorPicker("specialKeyColor") }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            ColorSettingRow(
                title = "Enter Key Color",
                color = theme.enterKeyColor,
                onClick = { onOpenColorPicker("enterKeyColor") }
            )
            var spacebarTextValue by remember {
                mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(
                    text = theme.spacebarText,
                    selection = androidx.compose.ui.text.TextRange(theme.spacebarText.length)
                ))
            }
            
            OutlinedTextField(
                value = spacebarTextValue,
                onValueChange = { 
                    spacebarTextValue = it
                    themeManager.updateTheme(theme.copy(spacebarText = it.text))
                },
                label = { Text("Spacebar Text") },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun LayoutTab(theme: KiypTheme, themeManager: ThemeManager) {
    var showIndividualKeys by remember { mutableStateOf(false) }

    if (showIndividualKeys) {
        IndividualKeyCustomizerDialog(
            themeManager = themeManager,
            onDismiss = { showIndividualKeys = false }
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            SliderSettingRow(
                title = "Keyboard Corner Radius",
                value = theme.cornerRadiusDp,
                onValueChange = { themeManager.updateTheme(theme.copy(cornerRadiusDp = it)) },
                range = 0f..32f,
                valueText = "${theme.cornerRadiusDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SliderSettingRow(
                title = "Side Padding (Left / Right)",
                subtitle = "Set to 0dp for 100% full screen edge-to-edge keys",
                value = theme.keyboardMarginHorizontalDp,
                onValueChange = { themeManager.updateTheme(theme.copy(keyboardMarginHorizontalDp = it)) },
                range = 0f..32f,
                valueText = "${theme.keyboardMarginHorizontalDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SliderSettingRow(
                title = "Keyboard Width Scale",
                value = theme.keyboardWidthFraction,
                onValueChange = { themeManager.updateTheme(theme.copy(keyboardWidthFraction = it)) },
                range = 0.70f..1.0f,
                valueText = "${(theme.keyboardWidthFraction * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SwitchSettingRow(
                title = "Floating Keyboard",
                checked = theme.isFloating,
                onCheckedChange = { themeManager.updateTheme(theme.copy(isFloating = it)) }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SwitchSettingRow(
                title = "Dedicated Number Row",
                subtitle = "Show 1-0 row above QWERTY keys",
                checked = theme.showNumberRow,
                onCheckedChange = { themeManager.updateTheme(theme.copy(showNumberRow = it)) }
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Per-Row Width & Superkey Controls",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Adjust each row independently. Changing ZXCV key width automatically expands or compacts Shift & Backspace.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            if (theme.showNumberRow) {
                val numW = theme.effectiveNumberRowWidth()
                SliderSettingRow(
                    title = "Number Row Width (1–0)",
                    value = numW,
                    onValueChange = { themeManager.updateTheme(theme.copy(numberRowWidthFraction = it)) },
                    range = 0.70f..1.0f,
                    valueText = "${(numW * 100).toInt()}%"
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
            }

            val qwertyW = theme.effectiveQwertyRowWidth()
            SliderSettingRow(
                title = "QWERTY Row Width (Q–P)",
                value = qwertyW,
                onValueChange = { themeManager.updateTheme(theme.copy(qwertyRowWidthFraction = it)) },
                range = 0.70f..1.0f,
                valueText = "${(qwertyW * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            val asdfW = theme.effectiveAsdfRowWidth()
            SliderSettingRow(
                title = "ASDF Row Width (A–L)",
                subtitle = "100% = full width comfortable default, lower = compact centered row",
                value = asdfW,
                onValueChange = { themeManager.updateTheme(theme.copy(asdfRowWidthFraction = it)) },
                range = 0.65f..1.0f,
                valueText = "${(asdfW * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            val zxcvKeyScale = theme.effectiveZxcvKeyWidthScale()
            SliderSettingRow(
                title = "ZXCV Keys Width (Auto-Adjusts Shift & Backspace)",
                subtitle = "Narrow Z–M to widen Shift/Backspace, or widen Z–M to compact them",
                value = zxcvKeyScale,
                onValueChange = { themeManager.updateTheme(theme.copy(zxcvKeyWidthScale = it)) },
                range = 0.70f..1.20f,
                valueText = "${(zxcvKeyScale * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            val zxcvRowW = theme.effectiveZxcvRowWidth()
            SliderSettingRow(
                title = "ZXCV Whole Row Width",
                value = zxcvRowW,
                onValueChange = { themeManager.updateTheme(theme.copy(zxcvRowWidthFraction = it)) },
                range = 0.75f..1.0f,
                valueText = "${(zxcvRowW * 100).toInt()}%"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            val bottomW = theme.effectiveBottomRowWidth()
            SliderSettingRow(
                title = "Bottom Row Width (?123, Space, Enter)",
                value = bottomW,
                onValueChange = { themeManager.updateTheme(theme.copy(bottomRowWidthFraction = it)) },
                range = 0.75f..1.0f,
                valueText = "${(bottomW * 100).toInt()}%"
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { showIndividualKeys = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Customize Individual Keys")
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = {
                    themeManager.updateTheme(
                        theme.copy(
                            numberRowWidthFraction = null,
                            qwertyRowWidthFraction = null,
                            asdfRowWidthFraction = null,
                            zxcvKeyWidthScale = null,
                            zxcvRowWidthFraction = null,
                            bottomRowWidthFraction = null
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset Row Widths")
            }
        }
    }
}

@Composable
fun ToolbarTab(theme: KiypTheme, themeManager: ThemeManager, onOpenColorPicker: (String) -> Unit, onOpenImagePicker: (String) -> Unit = {}) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            SwitchSettingRow(
                title = "Enable Toolbar",
                checked = theme.toolbarEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(toolbarEnabled = it)) }
            )
            
            if (theme.toolbarEnabled) {
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                SliderSettingRow(
                    title = "Toolbar Height",
                    value = theme.toolbarHeightDp,
                    onValueChange = { themeManager.updateTheme(theme.copy(toolbarHeightDp = it)) },
                    range = 36f..80f,
                    valueText = "${theme.toolbarHeightDp.toInt()}dp"
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                SliderSettingRow(
                title = "Toolbar Horizontal Margin",
                value = theme.toolbarMarginHorizontalDp,
                onValueChange = { themeManager.updateTheme(theme.copy(toolbarMarginHorizontalDp = it)) },
                range = 0f..32f,
                valueText = "${theme.toolbarMarginHorizontalDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            SliderSettingRow(
                title = "Toolbar Top Margin",
                value = theme.toolbarMarginTopDp,
                onValueChange = { themeManager.updateTheme(theme.copy(toolbarMarginTopDp = it)) },
                range = 0f..32f,
                valueText = "${theme.toolbarMarginTopDp.toInt()}dp"
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                SliderSettingRow(
                    title = "Toolbar Bottom Margin",
                    value = theme.toolbarMarginBottomDp,
                    onValueChange = { themeManager.updateTheme(theme.copy(toolbarMarginBottomDp = it)) },
                    range = 0f..32f,
                    valueText = "${theme.toolbarMarginBottomDp.toInt()}dp"
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                SliderSettingRow(
                    title = "Toolbar Corner Radius",
                    value = theme.toolbarCornerRadiusDp,
                    onValueChange = { themeManager.updateTheme(theme.copy(toolbarCornerRadiusDp = it)) },
                    range = 0f..32f,
                    valueText = "${theme.toolbarCornerRadiusDp.toInt()}dp"
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                SliderSettingRow(
                    title = "Icon Size",
                    value = theme.toolbarIconSizeDp,
                    onValueChange = { themeManager.updateTheme(theme.copy(toolbarIconSizeDp = it)) },
                    range = 16f..36f,
                    valueText = "${theme.toolbarIconSizeDp.toInt()}dp"
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                ColorSettingRow(
                    title = "Toolbar Background Color",
                    color = theme.toolbarBackgroundColor,
                    onClick = { onOpenColorPicker("toolbarBackgroundColor") }
                )
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                if (!theme.shareBackgroundImage) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenImagePicker("toolbar") }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Toolbar Background Image", style = MaterialTheme.typography.bodyLarge)
                            Text(if (theme.toolbarBackgroundImageUri != null) "Custom image set" else "No image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (theme.toolbarBackgroundImageUri != null) {
                            IconButton(onClick = { themeManager.updateTheme(theme.copy(toolbarBackgroundImageUri = null)) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove Image")
                            }
                        } else {
                            Button(onClick = { onOpenImagePicker("toolbar") }) {
                                Text("Pick Image")
                            }
                        }
                    }
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                }
                
                OutlinedButton(
                    onClick = { 
                        themeManager.updateTheme(
                            theme.copy(
                                toolbarBackgroundColor = theme.backgroundColor,
                                toolbarIconColor = theme.keyTextColor,
                                toolbarActiveBackground = theme.specialKeyColor,
                                toolbarActiveIconColor = theme.specialKeyTextColor
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Auto Match Keyboard Colors")
                }
            }
        }
    }
}

@Composable
fun AdvancedTab(theme: KiypTheme, themeManager: ThemeManager) {
    var showIndividualKeys by remember { mutableStateOf(false) }

    if (showIndividualKeys) {
        IndividualKeyCustomizerDialog(
            themeManager = themeManager,
            onDismiss = { showIndividualKeys = false }
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            SwitchSettingRow(
                title = "Auto-Correction",
                subtitle = "Automatically fix typos when pressing Space",
                checked = theme.isAutoCorrectionEnabled(),
                onCheckedChange = { themeManager.updateTheme(theme.copy(autoCorrectionEnabled = it)) }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))

            SwitchSettingRow(
                title = "Auto Contrast",
                subtitle = "Automatically adjust text color based on background",
                checked = theme.autoContrastEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(autoContrastEnabled = it)) }
            )
            Divider(modifier = Modifier.padding(vertical = 8.dp))
            
            OutlinedButton(
                onClick = { showIndividualKeys = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Customize Individual Keys")
            }
        }
    }
}

@Composable
fun FeedbackTab(theme: KiypTheme, themeManager: ThemeManager) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Sound & Vibration Feedback",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Haptic Feedback / Vibration
            SwitchSettingRow(
                title = "Haptic Feedback (Vibration)",
                subtitle = "Vibrate device on key press",
                checked = theme.isHapticEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(isHapticEnabled = it)) }
            )

            if (theme.isHapticEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                SliderSettingRow(
                    title = "Vibration Intensity / Duration",
                    subtitle = "Adjust hardware vibration pulse strength (in ms)",
                    value = theme.hapticDurationMs.toFloat(),
                    onValueChange = { themeManager.updateTheme(theme.copy(hapticDurationMs = it.toInt())) },
                    range = 5f..100f,
                    valueText = "${theme.hapticDurationMs} ms"
                )
            }

            Divider(modifier = Modifier.padding(vertical = 12.dp))

            // Typing Sound
            SwitchSettingRow(
                title = "Typing Sound",
                subtitle = "Play audio click effect on key press",
                checked = theme.isSoundEnabled,
                onCheckedChange = { themeManager.updateTheme(theme.copy(isSoundEnabled = it)) }
            )

            if (theme.isSoundEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                SliderSettingRow(
                    title = "Typing Sound Volume",
                    subtitle = "Adjust key press audio click volume level",
                    value = theme.soundVolume,
                    onValueChange = { themeManager.updateTheme(theme.copy(soundVolume = it)) },
                    range = 0.1f..1.0f,
                    valueText = "${(theme.soundVolume * 100).toInt()}%"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesTab(theme: KiypTheme, customThemes: List<KiypTheme>, themeManager: ThemeManager) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newThemeName by remember { mutableStateOf("") }
    
    // Helper: apply only color properties from a preset onto the current theme
    fun applyColorsOnly(preset: KiypTheme) {
        themeManager.updateTheme(
            theme.copy(
                themeId = preset.themeId,
                themeName = preset.themeName,
                isDark = preset.isDark,
                backgroundColor = preset.backgroundColor,
                keyColor = preset.keyColor,
                keyTextColor = preset.keyTextColor,
                hintColor = preset.hintColor,
                toolbarBackgroundColor = preset.toolbarBackgroundColor,
                toolbarIconColor = preset.toolbarIconColor,
                toolbarActiveBackground = preset.toolbarActiveBackground,
                toolbarActiveIconColor = preset.toolbarActiveIconColor,
                dividerColor = preset.dividerColor,
                specialKeyColor = preset.specialKeyColor,
                specialKeyTextColor = preset.specialKeyTextColor,
                enterKeyColor = preset.enterKeyColor,
                enterKeyTextColor = preset.enterKeyTextColor,
                popupColor = preset.popupColor,
                popupTextColor = preset.popupTextColor,
                pressedKeyColor = preset.pressedKeyColor,
                spacebarTextColor = preset.spacebarTextColor,
                accentColor = preset.accentColor
            )
        )
    }
    
    // Define color-only preset themes
    val presets = remember {
        listOf(
        KiypTheme.Light,
        KiypTheme.Dark,
        KiypTheme(
            themeId = "frost_blue", themeName = "Frost Blue", isDark = false,
            backgroundColor = Color(0xFFE8F4FD),
            keyColor = Color(0xFFFFFFFF),
            keyTextColor = Color(0xFF1A3A4A),
            hintColor = Color(0xFF6B8FA0),
            toolbarBackgroundColor = Color(0xFFE8F4FD),
            toolbarIconColor = Color(0xFF3A7CA5),
            toolbarActiveBackground = Color(0xFFBDE0FE),
            toolbarActiveIconColor = Color(0xFF1A5276),
            dividerColor = Color(0xFFCCE5F5),
            specialKeyColor = Color(0xFFBDE0FE),
            specialKeyTextColor = Color(0xFF1A5276),
            enterKeyColor = Color(0xFF81C3F5),
            enterKeyTextColor = Color(0xFFFFFFFF),
            popupColor = Color(0xFFBDE0FE),
            popupTextColor = Color(0xFF1A3A4A),
            pressedKeyColor = Color(0xFFA3D4F7),
            spacebarTextColor = Color(0xFF6B8FA0),
            accentColor = Color(0xFF3A7CA5)
        ),
        KiypTheme(
            themeId = "midnight_emerald", themeName = "Midnight Emerald", isDark = true,
            backgroundColor = Color(0xFF0D1B1E),
            keyColor = Color(0xFF162A2E),
            keyTextColor = Color(0xFFB8E8D0),
            hintColor = Color(0xFF5A8A72),
            toolbarBackgroundColor = Color(0xFF0D1B1E),
            toolbarIconColor = Color(0xFF7BC4A0),
            toolbarActiveBackground = Color(0xFF1E4035),
            toolbarActiveIconColor = Color(0xFF82EBB5),
            dividerColor = Color(0xFF1A3329),
            specialKeyColor = Color(0xFF1E4035),
            specialKeyTextColor = Color(0xFF82EBB5),
            enterKeyColor = Color(0xFF2D6A4F),
            enterKeyTextColor = Color(0xFFD8F3E6),
            popupColor = Color(0xFF1E4035),
            popupTextColor = Color(0xFFD8F3E6),
            pressedKeyColor = Color(0xFF265740),
            spacebarTextColor = Color(0xFF7BC4A0),
            accentColor = Color(0xFF52B788)
        ),
        KiypTheme(
            themeId = "rose_gold", themeName = "Rose Gold", isDark = false,
            backgroundColor = Color(0xFFFFF0F0),
            keyColor = Color(0xFFFFFFFF),
            keyTextColor = Color(0xFF5C2E2E),
            hintColor = Color(0xFFA07070),
            toolbarBackgroundColor = Color(0xFFFFF0F0),
            toolbarIconColor = Color(0xFFBE6B6B),
            toolbarActiveBackground = Color(0xFFFFD6D6),
            toolbarActiveIconColor = Color(0xFF8B3A3A),
            dividerColor = Color(0xFFFFE0E0),
            specialKeyColor = Color(0xFFFFD6D6),
            specialKeyTextColor = Color(0xFF8B3A3A),
            enterKeyColor = Color(0xFFF4A4A4),
            enterKeyTextColor = Color(0xFFFFFFFF),
            popupColor = Color(0xFFFFD6D6),
            popupTextColor = Color(0xFF5C2E2E),
            pressedKeyColor = Color(0xFFFFBBBB),
            spacebarTextColor = Color(0xFFA07070),
            accentColor = Color(0xFFE57373)
        ),
        KiypTheme(
            themeId = "sunset_amber", themeName = "Sunset Amber", isDark = true,
            backgroundColor = Color(0xFF1A1008),
            keyColor = Color(0xFF2A1C10),
            keyTextColor = Color(0xFFF5DEB3),
            hintColor = Color(0xFF9A7B50),
            toolbarBackgroundColor = Color(0xFF1A1008),
            toolbarIconColor = Color(0xFFD4A054),
            toolbarActiveBackground = Color(0xFF3D2A14),
            toolbarActiveIconColor = Color(0xFFFFD080),
            dividerColor = Color(0xFF2E1F10),
            specialKeyColor = Color(0xFF3D2A14),
            specialKeyTextColor = Color(0xFFFFD080),
            enterKeyColor = Color(0xFFB07620),
            enterKeyTextColor = Color(0xFFFFF5E0),
            popupColor = Color(0xFF3D2A14),
            popupTextColor = Color(0xFFF5DEB3),
            pressedKeyColor = Color(0xFF4A3318),
            spacebarTextColor = Color(0xFFD4A054),
            accentColor = Color(0xFFE8A430)
        ),
        KiypTheme(
            themeId = "lavender_dream", themeName = "Lavender Dream", isDark = false,
            backgroundColor = Color(0xFFF3EDFF),
            keyColor = Color(0xFFFFFFFF),
            keyTextColor = Color(0xFF3B2D5C),
            hintColor = Color(0xFF8B7AAE),
            toolbarBackgroundColor = Color(0xFFF3EDFF),
            toolbarIconColor = Color(0xFF7B68AE),
            toolbarActiveBackground = Color(0xFFE0D4FF),
            toolbarActiveIconColor = Color(0xFF4A2D8C),
            dividerColor = Color(0xFFE8DFFF),
            specialKeyColor = Color(0xFFE0D4FF),
            specialKeyTextColor = Color(0xFF4A2D8C),
            enterKeyColor = Color(0xFFB49AFF),
            enterKeyTextColor = Color(0xFFFFFFFF),
            popupColor = Color(0xFFE0D4FF),
            popupTextColor = Color(0xFF3B2D5C),
            pressedKeyColor = Color(0xFFCFC0FF),
            spacebarTextColor = Color(0xFF8B7AAE),
            accentColor = Color(0xFF7C4DFF)
        ),
        KiypTheme(
            themeId = "charcoal_slate", themeName = "Charcoal Slate", isDark = true,
            backgroundColor = Color(0xFF1C1C1E),
            keyColor = Color(0xFF2C2C2E),
            keyTextColor = Color(0xFFE5E5EA),
            hintColor = Color(0xFF8E8E93),
            toolbarBackgroundColor = Color(0xFF1C1C1E),
            toolbarIconColor = Color(0xFFA0A0A5),
            toolbarActiveBackground = Color(0xFF3A3A3C),
            toolbarActiveIconColor = Color(0xFFE5E5EA),
            dividerColor = Color(0xFF38383A),
            specialKeyColor = Color(0xFF3A3A3C),
            specialKeyTextColor = Color(0xFFE5E5EA),
            enterKeyColor = Color(0xFF505052),
            enterKeyTextColor = Color(0xFFFFFFFF),
            popupColor = Color(0xFF3A3A3C),
            popupTextColor = Color(0xFFE5E5EA),
            pressedKeyColor = Color(0xFF4A4A4C),
            spacebarTextColor = Color(0xFF8E8E93),
            accentColor = Color(0xFF8E8E93)
        ),
        KiypTheme(
            themeId = "ocean_night", themeName = "Ocean Night", isDark = true,
            backgroundColor = Color(0xFF0A192F),
            keyColor = Color(0xFF112240),
            keyTextColor = Color(0xFFCCD6F6),
            hintColor = Color(0xFF6878A0),
            toolbarBackgroundColor = Color(0xFF0A192F),
            toolbarIconColor = Color(0xFF64FFDA),
            toolbarActiveBackground = Color(0xFF172A45),
            toolbarActiveIconColor = Color(0xFF64FFDA),
            dividerColor = Color(0xFF1D3557),
            specialKeyColor = Color(0xFF172A45),
            specialKeyTextColor = Color(0xFF64FFDA),
            enterKeyColor = Color(0xFF1DB98E),
            enterKeyTextColor = Color(0xFF0A192F),
            popupColor = Color(0xFF172A45),
            popupTextColor = Color(0xFFCCD6F6),
            pressedKeyColor = Color(0xFF233554),
            spacebarTextColor = Color(0xFF6878A0),
            accentColor = Color(0xFF64FFDA)
        ),
        KiypTheme(
            themeId = "ruby_radiance", themeName = "Ruby Radiance", isDark = true,
            backgroundColor = Color(0xFF2B0A12),
            keyColor = Color(0xFF3B121C),
            keyTextColor = Color(0xFFFFD9DF),
            hintColor = Color(0xFFB57F89),
            toolbarBackgroundColor = Color(0xFF2B0A12),
            toolbarIconColor = Color(0xFFFFB3C1),
            toolbarActiveBackground = Color(0xFF591C2A),
            toolbarActiveIconColor = Color(0xFFFFE0E5),
            specialKeyColor = Color(0xFF591C2A),
            specialKeyTextColor = Color(0xFFFFB3C1),
            enterKeyColor = Color(0xFFC92A4B),
            enterKeyTextColor = Color(0xFFFFFFFF),
            popupColor = Color(0xFF591C2A),
            popupTextColor = Color(0xFFFFD9DF),
            pressedKeyColor = Color(0xFF4C1824),
            spacebarTextColor = Color(0xFFB57F89),
            accentColor = Color(0xFFC92A4B)
        ),
        KiypTheme(
                themeId = "midnight_emerald", themeName = "Midnight Emerald", isDark = true,
                backgroundColor = Color(0xFF0D1B1E),
                keyColor = Color(0xFF162A2E),
                keyTextColor = Color(0xFFB8E8D0),
                hintColor = Color(0xFF5A8A72),
                toolbarBackgroundColor = Color(0xFF0D1B1E),
                toolbarIconColor = Color(0xFF7BC4A0),
                toolbarActiveBackground = Color(0xFF1E4035),
                toolbarActiveIconColor = Color(0xFF82EBB5),
                dividerColor = Color(0xFF1A3329),
                specialKeyColor = Color(0xFF1E4035),
                specialKeyTextColor = Color(0xFF82EBB5),
                enterKeyColor = Color(0xFF2D6A4F),
                enterKeyTextColor = Color(0xFFD8F3E6),
                popupColor = Color(0xFF1E4035),
                popupTextColor = Color(0xFFD8F3E6),
                pressedKeyColor = Color(0xFF265740),
                spacebarTextColor = Color(0xFF7BC4A0),
                accentColor = Color(0xFF52B788)
            ),
            KiypTheme(
                themeId = "rose_gold", themeName = "Rose Gold", isDark = false,
                backgroundColor = Color(0xFFFFF0F5),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF5C2C3B),
                hintColor = Color(0xFFA86B7E),
                toolbarBackgroundColor = Color(0xFFFFF0F5),
                toolbarIconColor = Color(0xFFB35474),
                toolbarActiveBackground = Color(0xFFFFD1DC),
                toolbarActiveIconColor = Color(0xFF7A2440),
                dividerColor = Color(0xFFFFE0E9),
                specialKeyColor = Color(0xFFFFD1DC),
                specialKeyTextColor = Color(0xFF7A2440),
                enterKeyColor = Color(0xFFD9779B),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFFFD1DC),
                popupTextColor = Color(0xFF5C2C3B),
                pressedKeyColor = Color(0xFFF7C3D0),
                spacebarTextColor = Color(0xFFA86B7E),
                accentColor = Color(0xFFB35474)
            ),
            KiypTheme(
                themeId = "cyberpunk_neon", themeName = "Cyberpunk Neon", isDark = true,
                backgroundColor = Color(0xFF0F0014),
                keyColor = Color(0xFF1F002B),
                keyTextColor = Color(0xFF00FFCC),
                hintColor = Color(0xFFFF0055),
                toolbarBackgroundColor = Color(0xFF0F0014),
                toolbarIconColor = Color(0xFFFF0055),
                toolbarActiveBackground = Color(0xFF330044),
                toolbarActiveIconColor = Color(0xFF00FFCC),
                dividerColor = Color(0xFF2A003B),
                specialKeyColor = Color(0xFF330044),
                specialKeyTextColor = Color(0xFFFF0055),
                enterKeyColor = Color(0xFFFF0055),
                enterKeyTextColor = Color(0xFF0F0014),
                popupColor = Color(0xFF330044),
                popupTextColor = Color(0xFF00FFCC),
                pressedKeyColor = Color(0xFF440055),
                spacebarTextColor = Color(0xFF8844AA),
                accentColor = Color(0xFF00FFCC)
            ),
            KiypTheme(
                themeId = "autumn_forest", themeName = "Autumn Forest", isDark = false,
                backgroundColor = Color(0xFFF4E9D8),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF4A3728),
                hintColor = Color(0xFF8F7A66),
                toolbarBackgroundColor = Color(0xFFF4E9D8),
                toolbarIconColor = Color(0xFF9C5A24),
                toolbarActiveBackground = Color(0xFFE8D5B7),
                toolbarActiveIconColor = Color(0xFF6B3E11),
                dividerColor = Color(0xFFDCC8AA),
                specialKeyColor = Color(0xFFE8D5B7),
                specialKeyTextColor = Color(0xFF9C5A24),
                enterKeyColor = Color(0xFFD67D3E),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFE8D5B7),
                popupTextColor = Color(0xFF4A3728),
                pressedKeyColor = Color(0xFFD6C09F),
                spacebarTextColor = Color(0xFF8F7A66),
                accentColor = Color(0xFFC7692B)
            ),
            KiypTheme(
                themeId = "monochrome_mint", themeName = "Monochrome Mint", isDark = false,
                backgroundColor = Color(0xFFF2FAF6),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF1E362D),
                hintColor = Color(0xFF7B998D),
                toolbarBackgroundColor = Color(0xFFF2FAF6),
                toolbarIconColor = Color(0xFF356953),
                toolbarActiveBackground = Color(0xFFD6EBE1),
                toolbarActiveIconColor = Color(0xFF1E362D),
                dividerColor = Color(0xFFC2DEC1),
                specialKeyColor = Color(0xFFD6EBE1),
                specialKeyTextColor = Color(0xFF356953),
                enterKeyColor = Color(0xFF68A386),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFD6EBE1),
                popupTextColor = Color(0xFF1E362D),
                pressedKeyColor = Color(0xFFC4DFD2),
                spacebarTextColor = Color(0xFF7B998D),
                accentColor = Color(0xFF4C856A)
            ),
            KiypTheme(
                themeId = "oled_contrast", themeName = "OLED Grey & White", isDark = true,
                backgroundColor = Color(0xFF0F0F12),
                keyColor = Color(0xFF22232A),
                keyTextColor = Color(0xFFFFFFFF),
                hintColor = Color(0xFF71717A),
                toolbarBackgroundColor = Color(0xFF0F0F12),
                toolbarIconColor = Color(0xFFE4E4E7),
                toolbarActiveBackground = Color(0xFFE4E4E7),
                toolbarActiveIconColor = Color(0xFF0F0F12),
                dividerColor = Color(0xFF27272A),
                specialKeyColor = Color(0xFFE4E4E7),
                specialKeyTextColor = Color(0xFF0F0F12),
                enterKeyColor = Color(0xFF38BDF8),
                enterKeyTextColor = Color(0xFF0F0F12),
                popupColor = Color(0xFF27272A),
                popupTextColor = Color(0xFFFFFFFF),
                pressedKeyColor = Color(0xFF3F3F46),
                spacebarTextColor = Color(0xFFA1A1AA),
                accentColor = Color(0xFF38BDF8)
            ),
            KiypTheme(
                themeId = "nordic_frost", themeName = "Nordic Frost", isDark = true,
                backgroundColor = Color(0xFF12131C),
                keyColor = Color(0xFF1E202E),
                keyTextColor = Color(0xFFECEFF4),
                hintColor = Color(0xFF7B8194),
                toolbarBackgroundColor = Color(0xFF12131C),
                toolbarIconColor = Color(0xFFD8DEE9),
                toolbarActiveBackground = Color(0xFF2E3146),
                toolbarActiveIconColor = Color(0xFF88C0D0),
                dividerColor = Color(0xFF1E202E),
                specialKeyColor = Color(0xFF2E3146),
                specialKeyTextColor = Color(0xFF81A1C1),
                enterKeyColor = Color(0xFF5E81AC),
                enterKeyTextColor = Color(0xFFECEFF4),
                popupColor = Color(0xFF2E3146),
                popupTextColor = Color(0xFFECEFF4),
                pressedKeyColor = Color(0xFF434C6E),
                spacebarTextColor = Color(0xFFD8DEE9),
                accentColor = Color(0xFF88C0D0)
            ),
            KiypTheme(
                themeId = "pearl_white", themeName = "Clean Pearl White", isDark = false,
                backgroundColor = Color(0xFFF3F4F6),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF111827),
                hintColor = Color(0xFF9CA3AF),
                toolbarBackgroundColor = Color(0xFFF3F4F6),
                toolbarIconColor = Color(0xFF4B5563),
                toolbarActiveBackground = Color(0xFFE5E7EB),
                toolbarActiveIconColor = Color(0xFF1F2937),
                dividerColor = Color(0xFFE5E7EB),
                specialKeyColor = Color(0xFFE5E7EB),
                specialKeyTextColor = Color(0xFF111827),
                enterKeyColor = Color(0xFF2563EB),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFFFFFFF),
                popupTextColor = Color(0xFF111827),
                pressedKeyColor = Color(0xFFD1D5DB),
                spacebarTextColor = Color(0xFF6B7280),
                accentColor = Color(0xFF2563EB)
            ),
            KiypTheme(
                themeId = "pastel_lavender", themeName = "Soft Lavender", isDark = false,
                backgroundColor = Color(0xFFF5F3FF),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF4C1D95),
                hintColor = Color(0xFFA78BFA),
                toolbarBackgroundColor = Color(0xFFF5F3FF),
                toolbarIconColor = Color(0xFF7C3AED),
                toolbarActiveBackground = Color(0xFFDDD6FE),
                toolbarActiveIconColor = Color(0xFF5B21B6),
                dividerColor = Color(0xFFEDE9FE),
                specialKeyColor = Color(0xFFDDD6FE),
                specialKeyTextColor = Color(0xFF4C1D95),
                enterKeyColor = Color(0xFF7C3AED),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFFFFFFF),
                popupTextColor = Color(0xFF4C1D95),
                pressedKeyColor = Color(0xFFC4B5FD),
                spacebarTextColor = Color(0xFF8B5CF6),
                accentColor = Color(0xFF7C3AED)
            ),
            KiypTheme(
                themeId = "sky_mint", themeName = "Crisp Sky Mint", isDark = false,
                backgroundColor = Color(0xFFF0FDFA),
                keyColor = Color(0xFFFFFFFF),
                keyTextColor = Color(0xFF134E4A),
                hintColor = Color(0xFF5EEAD4),
                toolbarBackgroundColor = Color(0xFFF0FDFA),
                toolbarIconColor = Color(0xFF0D9488),
                toolbarActiveBackground = Color(0xFFCCFBF1),
                toolbarActiveIconColor = Color(0xFF115E59),
                dividerColor = Color(0xFFE6FFFA),
                specialKeyColor = Color(0xFFCCFBF1),
                specialKeyTextColor = Color(0xFF115E59),
                enterKeyColor = Color(0xFF0D9488),
                enterKeyTextColor = Color(0xFFFFFFFF),
                popupColor = Color(0xFFCCFBF1),
                popupTextColor = Color(0xFF134E4A),
                pressedKeyColor = Color(0xFF99F6E4),
                spacebarTextColor = Color(0xFF0D9488),
                accentColor = Color(0xFF0D9488)
            )
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Save Custom Theme") },
            text = {
                OutlinedTextField(
                    value = newThemeName,
                    onValueChange = { newThemeName = it },
                    label = { Text("Theme Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val newTheme = theme.copy(
                        themeId = "custom_${System.currentTimeMillis()}",
                        themeName = newThemeName
                    )
                    themeManager.saveCustomTheme(newTheme)
                    themeManager.updateTheme(newTheme)
                    showCreateDialog = false
                    newThemeName = ""
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Preset Themes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Tap any theme to instantly preview & apply its visual style", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            
            val chunkedPresets = presets.chunked(2)
            for (pair in chunkedPresets) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (preset in pair) {
                        Box(modifier = Modifier.weight(1f)) {
                            ThemePreviewCard(
                                preset = preset,
                                isSelected = (theme.themeId == preset.themeId),
                                onSelect = { applyColorsOnly(preset) }
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            
            Divider(modifier = Modifier.padding(vertical = 16.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Custom Themes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Your saved personalized keyboard styles", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showCreateDialog = true }) {
                    Text("+ Save Current")
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            if (customThemes.isEmpty()) {
                Text("No custom themes saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                val chunkedCustom = customThemes.chunked(2)
                for (pair in chunkedCustom) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (cTheme in pair) {
                            Box(modifier = Modifier.weight(1f)) {
                                ThemePreviewCard(
                                    preset = cTheme,
                                    isSelected = (theme.themeId == cTheme.themeId),
                                    onSelect = { applyColorsOnly(cTheme) },
                                    onDelete = { themeManager.deleteCustomTheme(cTheme.themeId) }
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
fun ThemePreviewCard(
    preset: KiypTheme,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .then(
                if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            // Mini Keyboard Frame (rendered with ultra-fast GPU Canvas)
            val textPaintColor = preset.keyTextColor.toArgb()
            val specialTextPaintColor = preset.specialKeyTextColor.toArgb()
            val enterTextPaintColor = preset.enterKeyTextColor.toArgb()
            val spacebarTextPaintColor = preset.spacebarTextColor.toArgb()
            val toolbarTextPaintColor = preset.toolbarIconColor.toArgb()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(115.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(preset.backgroundColor)
                    .padding(5.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // 1. Mini Toolbar
                    val toolbarH = 12.dp.toPx()
                    drawRoundRect(
                        color = preset.toolbarBackgroundColor,
                        size = androidx.compose.ui.geometry.Size(w, toolbarH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                    )

                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textSize = 8.dp.toPx()
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                    }

                    // Key Rows setup
                    val keyGap = 1.5.dp.toPx()
                    val startY = toolbarH + 3.dp.toPx()
                    val availableH = h - startY
                    val rowH = (availableH - (keyGap * 3)) / 4f
                    val cornerR = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())

                    // Row 1 (QWERTYUIOP - 10 keys)
                    val r1 = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
                    val keyW1 = (w - (keyGap * 9)) / 10f

                    r1.forEachIndexed { i, _ ->
                        val keyX = i * (keyW1 + keyGap)
                        drawRoundRect(
                            color = preset.keyColor,
                            topLeft = androidx.compose.ui.geometry.Offset(keyX, startY),
                            size = androidx.compose.ui.geometry.Size(keyW1, rowH),
                            cornerRadius = cornerR
                        )
                    }

                    // Row 2 (ASDFGHJKL - 9 keys centered)
                    val y2 = startY + rowH + keyGap
                    val r2 = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
                    val row2SideMargin = 3.dp.toPx()
                    val keyW2 = (w - (row2SideMargin * 2) - (keyGap * 8)) / 9f

                    r2.forEachIndexed { i, _ ->
                        val keyX = row2SideMargin + i * (keyW2 + keyGap)
                        drawRoundRect(
                            color = preset.keyColor,
                            topLeft = androidx.compose.ui.geometry.Offset(keyX, y2),
                            size = androidx.compose.ui.geometry.Size(keyW2, rowH),
                            cornerRadius = cornerR
                        )
                    }

                    // Row 3 (Shift, ZXCVBNM, Del)
                    val y3 = y2 + rowH + keyGap
                    val r3 = listOf("Z", "X", "C", "V", "B", "N", "M")
                    val specW3 = keyW1 * 1.3f
                    val totalMidW3 = w - (specW3 * 2) - (keyGap * 8)
                    val keyW3 = totalMidW3 / 7f

                    // Shift
                    drawRoundRect(
                        color = preset.specialKeyColor,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, y3),
                        size = androidx.compose.ui.geometry.Size(specW3, rowH),
                        cornerRadius = cornerR
                    )

                    // Letters
                    r3.forEachIndexed { i, _ ->
                        val keyX = specW3 + keyGap + i * (keyW3 + keyGap)
                        drawRoundRect(
                            color = preset.keyColor,
                            topLeft = androidx.compose.ui.geometry.Offset(keyX, y3),
                            size = androidx.compose.ui.geometry.Size(keyW3, rowH),
                            cornerRadius = cornerR
                        )
                    }

                    // Del
                    val delX = w - specW3
                    drawRoundRect(
                        color = preset.specialKeyColor,
                        topLeft = androidx.compose.ui.geometry.Offset(delX, y3),
                        size = androidx.compose.ui.geometry.Size(specW3, rowH),
                        cornerRadius = cornerR
                    )

                    // Row 4 (Bottom Row: ?123, Space, Enter)
                    val y4 = y3 + rowH + keyGap
                    val specW4 = keyW1 * 1.5f
                    val enterW4 = keyW1 * 1.8f
                    val spaceW4 = w - specW4 - enterW4 - (keyGap * 2)

                    // ?123
                    drawRoundRect(
                        color = preset.specialKeyColor,
                        topLeft = androidx.compose.ui.geometry.Offset(0f, y4),
                        size = androidx.compose.ui.geometry.Size(specW4, rowH),
                        cornerRadius = cornerR
                    )

                    // Spacebar
                    val spaceX = specW4 + keyGap
                    drawRoundRect(
                        color = preset.keyColor,
                        topLeft = androidx.compose.ui.geometry.Offset(spaceX, y4),
                        size = androidx.compose.ui.geometry.Size(spaceW4, rowH),
                        cornerRadius = cornerR
                    )

                    // Enter
                    val enterX = spaceX + spaceW4 + keyGap
                    drawRoundRect(
                        color = preset.enterKeyColor,
                        topLeft = androidx.compose.ui.geometry.Offset(enterX, y4),
                        size = androidx.compose.ui.geometry.Size(enterW4, rowH),
                        cornerRadius = cornerR
                    )

                    // Native text drawing pass
                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas

                        // Toolbar text
                        paint.color = toolbarTextPaintColor
                        paint.textSize = 8.dp.toPx()
                        nativeCanvas.drawText("Kiyp", 6.dp.toPx(), 9.dp.toPx(), paint)

                        // Row 1 text
                        paint.textSize = 7.dp.toPx()
                        paint.color = textPaintColor
                        r1.forEachIndexed { i, char ->
                            val keyX = i * (keyW1 + keyGap)
                            val textW = paint.measureText(char)
                            val textX = keyX + (keyW1 - textW) / 2f
                            val textY = startY + rowH / 2f + 2.5.dp.toPx()
                            nativeCanvas.drawText(char, textX, textY, paint)
                        }

                        // Row 2 text
                        r2.forEachIndexed { i, char ->
                            val keyX = row2SideMargin + i * (keyW2 + keyGap)
                            val textW = paint.measureText(char)
                            val textX = keyX + (keyW2 - textW) / 2f
                            val textY = y2 + rowH / 2f + 2.5.dp.toPx()
                            nativeCanvas.drawText(char, textX, textY, paint)
                        }

                        // Row 3 text
                        paint.color = specialTextPaintColor
                        val shiftW = paint.measureText("⇧")
                        nativeCanvas.drawText("⇧", (specW3 - shiftW) / 2f, y3 + rowH / 2f + 2.5.dp.toPx(), paint)

                        paint.color = textPaintColor
                        r3.forEachIndexed { i, char ->
                            val keyX = specW3 + keyGap + i * (keyW3 + keyGap)
                            val textW = paint.measureText(char)
                            val textX = keyX + (keyW3 - textW) / 2f
                            val textY = y3 + rowH / 2f + 2.5.dp.toPx()
                            nativeCanvas.drawText(char, textX, textY, paint)
                        }

                        paint.color = specialTextPaintColor
                        val delW = paint.measureText("⌫")
                        nativeCanvas.drawText("⌫", delX + (specW3 - delW) / 2f, y3 + rowH / 2f + 2.5.dp.toPx(), paint)

                        // Row 4 text
                        paint.textSize = 6.dp.toPx()
                        val numW = paint.measureText("?123")
                        nativeCanvas.drawText("?123", (specW4 - numW) / 2f, y4 + rowH / 2f + 2.dp.toPx(), paint)

                        paint.color = spacebarTextPaintColor
                        val spaceText = preset.spacebarText.ifEmpty { "Kiyp" }
                        val spaceW = paint.measureText(spaceText)
                        nativeCanvas.drawText(spaceText, spaceX + (spaceW4 - spaceW) / 2f, y4 + rowH / 2f + 2.dp.toPx(), paint)

                        paint.color = enterTextPaintColor
                        paint.textSize = 8.dp.toPx()
                        val enterW = paint.measureText("↵")
                        nativeCanvas.drawText("↵", enterX + (enterW4 - enterW) / 2f, y4 + rowH / 2f + 2.5.dp.toPx(), paint)
                    }
                }

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = preset.themeName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

// Reusable Settings Components

@Composable
fun ColorSettingRow(title: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

@Composable
fun SliderSettingRow(
    title: String,
    subtitle: String? = null,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    valueText: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SwitchSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun AccountTab(
    currentUser: FirebaseUser?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (currentUser != null) {
                coil.compose.AsyncImage(
                    model = currentUser.photoUrl,
                    contentDescription = "Profile Picture",
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(text = currentUser.displayName ?: "User", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(text = currentUser.email ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(32.dp))
                
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign Out")
                }
            } else {
                Icon(
                    Icons.Filled.Person, 
                    contentDescription = "Guest", 
                    modifier = Modifier.size(100.dp), 
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Welcome to Kiyp", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Sign in to backup your stickers and theme preferences automatically to Google Drive.", 
                     style = MaterialTheme.typography.bodyMedium, 
                     color = MaterialTheme.colorScheme.onSurfaceVariant,
                     textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(modifier = Modifier.height(32.dp))
                
                Button(
                    onClick = onSignIn,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign In with Google")
                }
            }
        }
    }
}
