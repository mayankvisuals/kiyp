package com.kiyp.app.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map

val GoogleSansText = FontFamily.Default

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kiyp_settings")

@Immutable
data class IndividualKeyStyle(
    val backgroundColor: Color? = null,
    val textColor: Color? = null,
    val opacity: Float? = null,
    val cornerRadiusDp: Float? = null,
    val backgroundImageUri: String? = null,
    val isTextVisible: Boolean = true,
    // Nullable for backwards-compatible JSON deserialization
    val widthMultiplier: Float? = null
) {
    fun effectiveWidthMultiplier(): Float = (widthMultiplier ?: 1.0f).coerceIn(0.55f, 1.85f)
}

@Immutable
data class KiypTheme(
    val themeId: String = "light",
    val themeName: String = "Kiyp Light",
    val isDark: Boolean = false,
    
    // Background
    val backgroundColor: Color = Color(0xFFF7F5FF),
    val isFrosted: Boolean = false,
    val backgroundBlurDp: Float = 16f,
    val isAcrylicBlurEnabled: Boolean = false,
    val acrylicBlurRadius: Float = 16f,
    val spacebarText: String = "Kiyp",
    
    // Normal keys
    val keyColor: Color = Color(0xFFFFFFFF),
    val keyTextColor: Color = Color(0xFF202124),
    val hintColor: Color = Color(0xFF5F6368),
    val keyOpacity: Float = 1.0f,
    val keyAcrylicBlurEnabled: Boolean = false,
    val keyCornerRadiusDp: Float = 5f,
    
    // Haptics & Sound Feedback
    val isHapticEnabled: Boolean = true,
    val hapticDurationMs: Int = 45,
    val isSoundEnabled: Boolean = false,
    val soundVolume: Float = 0.5f,
    
    // Background Images
    val backgroundImageUri: String? = null,
    val toolbarBackgroundImageUri: String? = null,
    val keyBackgroundImageUri: String? = null,
    val shareBackgroundImage: Boolean = false,
    val keySpacingDp: Float = 2f,
    val keyHeightDp: Float = 56f,
    
    // Key Shadow
    val keyShadowEnabled: Boolean = true,
    val shadowIntensity: Float = 0.08f,
    val keyElevationDp: Float = 2f,
    
    // Keyboard Overall Sizing
    val keyboardWidthFraction: Float = 1.0f,
    val keyboardMarginHorizontalDp: Float = 0f,
    
    // Key Border
    val keyBorderEnabled: Boolean = false,
    val keyBorderOpacity: Float = 1.0f,
    val keyBorderWidthDp: Float = 1f,
    
    // Toolbar
    val toolbarEnabled: Boolean = true,
    val toolbarHeightDp: Float = 48f,
    val toolbarMarginHorizontalDp: Float = 0f,
    val toolbarMarginTopDp: Float = 0f,
    val toolbarMarginBottomDp: Float = 0f,
    val toolbarCornerRadiusDp: Float = 0f,
    val toolbarIconSizeDp: Float = 24f,
    val toolbarIconOpacity: Float = 1.0f,
    val toolbarBackgroundColor: Color = Color(0xFFF7F5FF),
    val toolbarIconColor: Color = Color(0xFF49454F),
    val toolbarActiveBackground: Color = Color(0xFFE8E0FF),
    val toolbarActiveIconColor: Color = Color(0xFF3F3566),
    val dividerColor: Color = Color(0xFFE5E1EC),
    val toolbarActions: List<String> = listOf("tools", "clipboard", "emoji", "translate", "settings", "more"),
    
    // Special keys
    val specialKeyColor: Color = Color(0xFFE8E0FF),
    val specialKeyTextColor: Color = Color(0xFF3F3566),
    
    // Enter key
    val enterKeyColor: Color = Color(0xFFD0BCFF),
    val enterKeyTextColor: Color = Color(0xFF3F3566),
    
    // Popup
    val popupColor: Color = Color(0xFFE8E0FF),
    val popupTextColor: Color = Color(0xFF2B2340),
    
    // Pressed state
    val pressedKeyColor: Color = Color(0xFFD9CCFF),
    
    // Spacebar text
    val spacebarTextColor: Color = Color(0xFF686868),
    
    // Accent
    val accentColor: Color = Color(0xFF6750A4),
    
    // Global layout
    val cornerRadiusDp: Float = 16f,
    val keyboardHeightDp: Float = 300f,
    val isFloating: Boolean = false,
    val keyboardOpacity: Float = 1.0f,
    val showNumberRow: Boolean = false,

    // Per-row layout controls (nullable for backwards-compatible JSON deserialization)
    val numberRowWidthFraction: Float? = null,
    val qwertyRowWidthFraction: Float? = null,
    val asdfRowWidthFraction: Float? = null,
    val zxcvKeyWidthScale: Float? = null,
    val zxcvRowWidthFraction: Float? = null,
    val bottomRowWidthFraction: Float? = null,
    
    // Advanced
    val individualKeyStyles: Map<String, IndividualKeyStyle> = emptyMap(),
    val autoContrastEnabled: Boolean = false,
    val autoCorrectionEnabled: Boolean? = null,
    
    // Dynamic Mode
    val isDynamicColorDriven: Boolean = false
) {
    fun effectiveNumberRowWidth(): Float = (numberRowWidthFraction ?: 1.0f).coerceIn(0.70f, 1.0f)
    fun effectiveQwertyRowWidth(): Float = (qwertyRowWidthFraction ?: 1.0f).coerceIn(0.70f, 1.0f)
    fun effectiveAsdfRowWidth(): Float = (asdfRowWidthFraction ?: 1.0f).coerceIn(0.65f, 1.0f)
    fun effectiveZxcvKeyWidthScale(): Float = (zxcvKeyWidthScale ?: 1.0f).coerceIn(0.70f, 1.20f)
    fun effectiveZxcvRowWidth(): Float = (zxcvRowWidthFraction ?: 1.0f).coerceIn(0.75f, 1.0f)
    fun effectiveBottomRowWidth(): Float = (bottomRowWidthFraction ?: 1.0f).coerceIn(0.75f, 1.0f)
    fun isAutoCorrectionEnabled(): Boolean = autoCorrectionEnabled == true

    fun styleFor(keyData: com.kiyp.app.ui.KeyData): IndividualKeyStyle? {
        val canonical = keyData.styleKey()
        return individualKeyStyles[canonical]
            ?: if (keyData.action == com.kiyp.app.ui.KeyAction.SPACE) individualKeyStyles[" "] else null
    }
    companion object {
        val Light = KiypTheme()
        val Dark = KiypTheme(
            themeId = "dark",
            themeName = "Kiyp Dark",
            isDark = true,
            backgroundColor = Color(0xFF141218),
            keyColor = Color(0xFF211F26),
            keyTextColor = Color(0xFFE6E0E9),
            hintColor = Color(0xFF8F8996),
            toolbarBackgroundColor = Color(0xFF141218),
            toolbarIconColor = Color(0xFFCAC4D0),
            toolbarActiveBackground = Color(0xFF332E3D),
            toolbarActiveIconColor = Color(0xFFE8DEF8),
            dividerColor = Color(0xFF2B2930),
            specialKeyColor = Color(0xFF332E3D),
            specialKeyTextColor = Color(0xFFE8DEF8),
            enterKeyColor = Color(0xFF4F378B),
            enterKeyTextColor = Color(0xFFE8DEF8),
            popupColor = Color(0xFF4A4059),
            popupTextColor = Color(0xFFF5EEFF),
            pressedKeyColor = Color(0xFF49415A),
            spacebarTextColor = Color(0xFFCAC4D0),
            accentColor = Color(0xFFD0BCFF)
        )

        
        fun deriveDynamicTheme(base: KiypTheme): KiypTheme {
            if (!base.isDynamicColorDriven) return base
            
            val bg = base.backgroundColor
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(bg.toArgb(), hsv)
            
            val luminance = 0.2126 * bg.red + 0.7152 * bg.green + 0.0722 * bg.blue
            val isDark = luminance < 0.5f
            
            // Adjust values for key color
            val keyHsv = hsv.clone()
            if (isDark) {
                keyHsv[2] = (keyHsv[2] + 0.10f).coerceIn(0f, 1f)
            } else {
                keyHsv[1] = (keyHsv[1] * 0.5f).coerceIn(0f, 1f)
                keyHsv[2] = (keyHsv[2] + 0.15f).coerceIn(0f, 1f)
            }
            val keyColor = Color(android.graphics.Color.HSVToColor(keyHsv))
            
            val textColor = if (isDark) Color(0xFFE6E0E9) else Color(0xFF202124)
            val hintColor = if (isDark) Color(0xFF8F8996) else Color(0xFF5F6368)
            
            val specialHsv = hsv.clone()
            specialHsv[1] = (specialHsv[1] * 1.5f).coerceIn(0f, 1f)
            specialHsv[2] = if (isDark) (specialHsv[2] + 0.20f).coerceIn(0f, 1f) else (specialHsv[2] - 0.08f).coerceIn(0f, 1f)
            val specialColor = Color(android.graphics.Color.HSVToColor(specialHsv))
            
            val enterHsv = hsv.clone()
            enterHsv[1] = (enterHsv[1] * 2f).coerceIn(0f, 1f)
            if (enterHsv[1] < 0.1f) enterHsv[1] = 0.5f
            enterHsv[2] = if (isDark) 0.8f else 0.4f
            val enterColor = Color(android.graphics.Color.HSVToColor(enterHsv))
            val enterTextColor = if (isDark) Color(0xFF141218) else Color.White
            
            return base.copy(
                isDark = isDark,
                keyColor = keyColor,
                keyTextColor = textColor,
                hintColor = hintColor,
                toolbarBackgroundColor = bg,
                toolbarIconColor = textColor,
                toolbarActiveBackground = specialColor,
                toolbarActiveIconColor = enterColor,
                dividerColor = specialColor,
                specialKeyColor = specialColor,
                specialKeyTextColor = textColor,
                enterKeyColor = enterColor,
                enterKeyTextColor = enterTextColor,
                popupColor = specialColor,
                popupTextColor = textColor,
                pressedKeyColor = specialColor,
                spacebarTextColor = hintColor,
                accentColor = enterColor
            )
        }
    }
}

class ColorTypeAdapter : TypeAdapter<Color>() {
    override fun write(out: JsonWriter, value: Color?) {
        if (value == null) {
            out.nullValue()
        } else {
            out.value(value.value.toLong())
        }
    }
    override fun read(`in`: JsonReader): Color {
        return Color(`in`.nextLong().toULong())
    }
}

class ThemeManager(private val context: Context) {
    private val dataStore = context.dataStore
    
    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(Color::class.java, ColorTypeAdapter())
        .create()
        
    private val CURRENT_THEME_KEY = stringPreferencesKey("current_theme")
    private val CUSTOM_THEMES_KEY = stringPreferencesKey("custom_themes")
    
    private val _currentTheme = MutableStateFlow(KiypTheme.Light)
    val currentTheme: StateFlow<KiypTheme> = _currentTheme.asStateFlow()
    
    private val _customThemes = MutableStateFlow<List<KiypTheme>>(emptyList())
    val customThemes: StateFlow<List<KiypTheme>> = _customThemes.asStateFlow()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.data.map { prefs ->
                val themeJson = prefs[CURRENT_THEME_KEY]
                if (themeJson != null) {
                    try {
                        gson.fromJson(themeJson, KiypTheme::class.java)
                    } catch (e: Exception) {
                        KiypTheme.Light
                    }
                } else {
                    KiypTheme.Light
                }
            }.collect { loadedTheme ->
                _currentTheme.value = loadedTheme
                android.util.Log.d("ThemeManager", "Settings loaded from DataStore: ${loadedTheme.themeName}")
            }
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.data.map { prefs ->
                val themesJson = prefs[CUSTOM_THEMES_KEY]
                if (themesJson != null) {
                    try {
                        gson.fromJson(themesJson, Array<KiypTheme>::class.java).toList()
                    } catch (e: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }.collect {
                _customThemes.value = it
            }
        }
    }

    private var persistThemeJob: Job? = null
    private val ioScope = CoroutineScope(Dispatchers.IO)

    fun updateTheme(theme: KiypTheme) {
        val finalTheme = if (theme.isDynamicColorDriven) KiypTheme.deriveDynamicTheme(theme) else theme
        _currentTheme.value = finalTheme
        persistThemeJob?.cancel()
        persistThemeJob = ioScope.launch {
            delay(180)
            dataStore.edit { prefs ->
                prefs[CURRENT_THEME_KEY] = gson.toJson(finalTheme)
            }
            com.kiyp.app.data.sync.DriveSyncManager.syncStickers(context)
        }
    }

    fun applyBaseColors(theme: KiypTheme) {
        val current = _currentTheme.value
        val themeToApply = theme.copy(
            cornerRadiusDp = current.cornerRadiusDp,
            keyboardHeightDp = current.keyboardHeightDp,
            keyboardWidthFraction = current.keyboardWidthFraction,
            keyboardMarginHorizontalDp = current.keyboardMarginHorizontalDp,
            isFloating = current.isFloating,
            keyboardOpacity = current.keyboardOpacity,
            keyCornerRadiusDp = current.keyCornerRadiusDp,
            keySpacingDp = current.keySpacingDp,
            keyHeightDp = current.keyHeightDp,
            keyShadowEnabled = current.keyShadowEnabled,
            shadowIntensity = current.shadowIntensity,
            keyElevationDp = current.keyElevationDp,
            keyBorderEnabled = current.keyBorderEnabled,
            keyBorderOpacity = current.keyBorderOpacity,
            keyBorderWidthDp = current.keyBorderWidthDp,
            isHapticEnabled = current.isHapticEnabled,
            hapticDurationMs = current.hapticDurationMs,
            isSoundEnabled = current.isSoundEnabled,
            soundVolume = current.soundVolume,
            showNumberRow = current.showNumberRow,
            numberRowWidthFraction = current.numberRowWidthFraction,
            qwertyRowWidthFraction = current.qwertyRowWidthFraction,
            asdfRowWidthFraction = current.asdfRowWidthFraction,
            zxcvKeyWidthScale = current.zxcvKeyWidthScale,
            zxcvRowWidthFraction = current.zxcvRowWidthFraction,
            bottomRowWidthFraction = current.bottomRowWidthFraction,
            individualKeyStyles = current.individualKeyStyles
        )
        updateTheme(themeToApply)
    }
    
    fun saveCustomTheme(theme: KiypTheme) {
        val currentList = _customThemes.value.toMutableList()
        val existingIndex = currentList.indexOfFirst { it.themeId == theme.themeId }
        if (existingIndex >= 0) {
            currentList[existingIndex] = theme
        } else {
            currentList.add(theme)
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.edit { prefs ->
                prefs[CUSTOM_THEMES_KEY] = gson.toJson(currentList.toTypedArray())
            }
        }
    }
    
    fun deleteCustomTheme(themeId: String) {
        val currentList = _customThemes.value.toMutableList()
        currentList.removeAll { it.themeId == themeId }
        
        CoroutineScope(Dispatchers.IO).launch {
            dataStore.edit { prefs ->
                prefs[CUSTOM_THEMES_KEY] = gson.toJson(currentList.toTypedArray())
            }
            if (_currentTheme.value.themeId == themeId) {
                updateTheme(KiypTheme.Light)
            }
        }
    }
}

@Composable
fun resolveComposeDynamicTheme(base: KiypTheme): KiypTheme {
    if (!base.isDynamicColorDriven) return base
    
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        val context = LocalContext.current
        val isDark = isSystemInDarkTheme()
        val colorScheme = if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        
        return base.copy(
            isDark = isDark,
            backgroundColor = colorScheme.surface,
            keyColor = colorScheme.surfaceVariant,
            keyTextColor = colorScheme.onSurface,
            specialKeyColor = colorScheme.secondaryContainer,
            specialKeyTextColor = colorScheme.onSecondaryContainer,
            enterKeyColor = colorScheme.primary,
            enterKeyTextColor = colorScheme.onPrimary,
            toolbarBackgroundColor = colorScheme.surface,
            toolbarIconColor = colorScheme.onSurface,
            toolbarActiveBackground = colorScheme.secondaryContainer,
            toolbarActiveIconColor = colorScheme.onSecondaryContainer,
            popupColor = colorScheme.secondaryContainer,
            popupTextColor = colorScheme.onSecondaryContainer,
            pressedKeyColor = colorScheme.secondaryContainer,
            accentColor = colorScheme.primary
        )
    }
    return base
}
