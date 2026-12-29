package com.apple.preview.android.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.android.R
import com.apple.preview.android.viewer.SfSymbols
import com.apple.preview.liquidglass.AppleActionButton
import com.apple.preview.liquidglass.AppleGlassPopoverPanel
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleIcon
import com.apple.preview.liquidglass.AppleSwitch
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.LiquidGlassCircleButton
import com.apple.preview.liquidglass.LiquidGlassHost
import com.apple.preview.liquidglass.PreviewColors
import com.apple.preview.liquidglass.PreviewMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class SidebarHighlightMode(val label: String, val desc: String) {
    FOCUS_AWARE("随焦点切换", "点击侧边栏为高亮色，点击正文自动切换为柔和灰蓝"),
    ALWAYS_ACCENT("始终高亮", "点击正文时侧边栏也保持高亮色")
}

enum class ToastFeedbackLevel {
    ESSENTIAL,
    ALL,
    OFF
}

enum class StartupHomeTab {
    RECENTS,
    ON_DEVICE
}

enum class SettingsEntryLocation {
    HEADER,
    SIDEBAR
}

enum class UiFontSize(val scale: Float, val percent: Int) {
    EXTRA_SMALL(0.85f, 85),
    SMALL(0.92f, 92),
    DEFAULT(1.0f, 100),
    LARGE(1.12f, 112),
    EXTRA_LARGE(1.25f, 125);

    fun label(s: AppStrings): String = when (this) {
        EXTRA_SMALL -> s.uiFontSizeExtraSmall
        SMALL -> s.uiFontSizeSmall
        DEFAULT -> s.uiFontSizeDefault
        LARGE -> s.uiFontSizeLarge
        EXTRA_LARGE -> s.uiFontSizeExtraLarge
    }

    fun formattedLabel(s: AppStrings): String = "${label(s)} · $percent%"
}

enum class SidebarHighlightColor(
    val label: String,
    val lightColor: Color,
    val darkColor: Color,
    val lightOnColor: Color = Color.White,
    val darkOnColor: Color = Color.White
) {
    BLUE("经典蓝", Color(0xFF0070F5), Color(0xFF0A84FF)),
    GRAPHITE(
        label = "中性灰",
        lightColor = Color(0xFFD6D6DB),
        darkColor = Color(0xFF444448),
        lightOnColor = Color(0xFF1D1D1F),
        darkOnColor = Color(0xFFF5F5F7)
    ),
    SLATE_BLUE(
        label = "柔和灰蓝",
        lightColor = Color(0xFFAAB4C8),
        darkColor = Color(0xFF565C6B),
        lightOnColor = Color(0xFF1D1D1F),
        darkOnColor = Color(0xFFF5F5F7)
    ),
    PURPLE("紫色", Color(0xFF9B51E0), Color(0xFFBF5AF2)),
    PINK("粉色", Color(0xFFFF2D55), Color(0xFFFF375F)),
    ORANGE("橙色", Color(0xFFFF9500), Color(0xFFFF9F0A)),
    GREEN("绿色", Color(0xFF34C759), Color(0xFF30D158));

    val isSubtleNeutral: Boolean
        get() = this == GRAPHITE || this == SLATE_BLUE

    fun resolveBg(darkTheme: Boolean): Color = if (darkTheme) darkColor else lightColor
    fun resolveText(darkTheme: Boolean): Color = if (darkTheme) darkOnColor else lightOnColor
}

data class PreviewSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val darkThemeOverride: Boolean? = null,
    val sidebarHighlightMode: SidebarHighlightMode = SidebarHighlightMode.FOCUS_AWARE,
    val sidebarHighlightColor: SidebarHighlightColor = SidebarHighlightColor.BLUE,
    val toastFeedbackLevel: ToastFeedbackLevel = ToastFeedbackLevel.ESSENTIAL,
    val showReadingProgressBar: Boolean = false,
    val fullSizeFolderCard: Boolean = true,
    val homeSidebarDefaultOpen: Boolean = true,
    val startupHomeTab: StartupHomeTab = StartupHomeTab.RECENTS,
    val enableCustomSort: Boolean = true,
    val tapToToggleFullScreen: Boolean = false,
    val settingsEntryLocation: SettingsEntryLocation = SettingsEntryLocation.HEADER,
    val uiFontSize: UiFontSize = UiFontSize.DEFAULT
) {
    fun resolveThumbnailHighlight(sidebarFocused: Boolean, darkTheme: Boolean): Pair<Color, Color> {
        val useUnfocusedGray = sidebarHighlightMode == SidebarHighlightMode.FOCUS_AWARE && !sidebarFocused
        return if (useUnfocusedGray) {
            val inactive = if (sidebarHighlightColor == SidebarHighlightColor.GRAPHITE) {
                SidebarHighlightColor.GRAPHITE
            } else {
                SidebarHighlightColor.SLATE_BLUE
            }
            inactive.resolveBg(darkTheme) to inactive.resolveText(darkTheme)
        } else {
            sidebarHighlightColor.resolveBg(darkTheme) to sidebarHighlightColor.resolveText(darkTheme)
        }
    }
}

class PreviewSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("preview_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<PreviewSettings> = _settings.asStateFlow()

    private fun load(): PreviewSettings {
        val lang = runCatching {
            AppLanguage.valueOf(prefs.getString("app_language", AppLanguage.SYSTEM.name)!!)
        }.getOrDefault(AppLanguage.SYSTEM)
        val mode = runCatching {
            SidebarHighlightMode.valueOf(prefs.getString("sidebar_hl_mode", SidebarHighlightMode.FOCUS_AWARE.name)!!)
        }.getOrDefault(SidebarHighlightMode.FOCUS_AWARE)
        val color = runCatching {
            SidebarHighlightColor.valueOf(prefs.getString("sidebar_hl_color", SidebarHighlightColor.BLUE.name)!!)
        }.getOrDefault(SidebarHighlightColor.BLUE)
        val toastLevel = runCatching {
            ToastFeedbackLevel.valueOf(prefs.getString("toast_feedback_level", ToastFeedbackLevel.ESSENTIAL.name)!!)
        }.getOrDefault(ToastFeedbackLevel.ESSENTIAL)
        val darkPref = prefs.getInt("dark_theme_override", -1)
        val darkOverride = when (darkPref) {
            1 -> true
            0 -> false
            else -> null
        }
        val showProgress = prefs.getBoolean("show_reading_progress_bar", false)
        val fullSizeFolder = prefs.getBoolean("full_size_folder_card", true)
        val homeSidebarOpen = prefs.getBoolean("home_sidebar_default_open", true)
        val startupTab = runCatching {
            StartupHomeTab.valueOf(prefs.getString("startup_home_tab", StartupHomeTab.RECENTS.name)!!)
        }.getOrDefault(StartupHomeTab.RECENTS)
        val customSortEnabled = prefs.getBoolean("enable_custom_sort", true)
        val tapFullScreen = prefs.getBoolean("tap_to_toggle_full_screen", false)
        val settingsEntry = runCatching {
            SettingsEntryLocation.valueOf(prefs.getString("settings_entry_location", SettingsEntryLocation.HEADER.name)!!)
        }.getOrDefault(SettingsEntryLocation.HEADER)
        val uiFontSize = runCatching {
            UiFontSize.valueOf(prefs.getString("ui_font_size", UiFontSize.DEFAULT.name)!!)
        }.getOrDefault(UiFontSize.DEFAULT)
        return PreviewSettings(
            language = lang,
            darkThemeOverride = darkOverride,
            sidebarHighlightMode = mode,
            sidebarHighlightColor = color,
            toastFeedbackLevel = toastLevel,
            showReadingProgressBar = showProgress,
            fullSizeFolderCard = fullSizeFolder,
            homeSidebarDefaultOpen = homeSidebarOpen,
            startupHomeTab = startupTab,
            enableCustomSort = customSortEnabled,
            tapToToggleFullScreen = tapFullScreen,
            settingsEntryLocation = settingsEntry,
            uiFontSize = uiFontSize
        )
    }

    fun setUiFontSize(size: UiFontSize) {
        prefs.edit().putString("ui_font_size", size.name).apply()
        _settings.update { it.copy(uiFontSize = size) }
    }

    fun setSettingsEntryLocation(location: SettingsEntryLocation) {
        prefs.edit().putString("settings_entry_location", location.name).apply()
        _settings.update { it.copy(settingsEntryLocation = location) }
    }

    fun setTapToToggleFullScreen(enabled: Boolean) {
        prefs.edit().putBoolean("tap_to_toggle_full_screen", enabled).apply()
        _settings.update { it.copy(tapToToggleFullScreen = enabled) }
    }

    fun setEnableCustomSort(enabled: Boolean) {
        prefs.edit().putBoolean("enable_custom_sort", enabled).apply()
        _settings.update { it.copy(enableCustomSort = enabled) }
    }

    fun setShowReadingProgressBar(show: Boolean) {
        prefs.edit().putBoolean("show_reading_progress_bar", show).apply()
        _settings.update { it.copy(showReadingProgressBar = show) }
    }

    fun setFullSizeFolderCard(enabled: Boolean) {
        prefs.edit().putBoolean("full_size_folder_card", enabled).apply()
        _settings.update { it.copy(fullSizeFolderCard = enabled) }
    }

    fun setHomeSidebarDefaultOpen(open: Boolean) {
        prefs.edit().putBoolean("home_sidebar_default_open", open).apply()
        _settings.update { it.copy(homeSidebarDefaultOpen = open) }
    }

    fun setStartupHomeTab(tab: StartupHomeTab) {
        prefs.edit().putString("startup_home_tab", tab.name).apply()
        _settings.update { it.copy(startupHomeTab = tab) }
    }

    fun setDarkTheme(dark: Boolean) {
        setDarkThemeOverride(dark)
    }

    fun setDarkThemeOverride(dark: Boolean?) {
        val v = when (dark) {
            true -> 1
            false -> 0
            null -> -1
        }
        prefs.edit().putInt("dark_theme_override", v).apply()
        _settings.update { it.copy(darkThemeOverride = dark) }
    }

    fun setLanguage(lang: AppLanguage) {
        prefs.edit().putString("app_language", lang.name).apply()
        _settings.update { it.copy(language = lang) }
    }

    fun setHighlightMode(mode: SidebarHighlightMode) {
        prefs.edit().putString("sidebar_hl_mode", mode.name).apply()
        _settings.update { it.copy(sidebarHighlightMode = mode) }
    }

    fun setHighlightColor(color: SidebarHighlightColor) {
        prefs.edit().putString("sidebar_hl_color", color.name).apply()
        _settings.update { it.copy(sidebarHighlightColor = color) }
    }

    fun setToastFeedbackLevel(level: ToastFeedbackLevel) {
        prefs.edit().putString("toast_feedback_level", level.name).apply()
        _settings.update { it.copy(toastFeedbackLevel = level) }
    }
}

@Composable
fun SidebarHighlightSettingsSection(
    settings: PreviewSettings,
    darkTheme: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectMode: (SidebarHighlightMode) -> Unit,
    onSelectColor: (SidebarHighlightColor) -> Unit,
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit = {}
) {
    val s = appStrings()
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight

    // Language 3-segment native capsule switcher (System / 简体中文 / English)
    AppleText(
        text = s.languageTitle,
        color = primaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(7.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (darkTheme) Color(0x24FFFFFF) else Color(0x10000000))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val langOptions = listOf(
            AppLanguage.SYSTEM to s.langSystem,
            AppLanguage.ZH to s.langZh,
            AppLanguage.EN to s.langEn
        )
        langOptions.forEach { (lang, label) ->
            val selected = settings.language == lang
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(2.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x18000000), spotColor = Color(0x22000000))
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (darkTheme) Color(0x3DFFFFFF) else Color.White)
                        } else {
                            Modifier.clip(RoundedCornerShape(8.dp))
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectLanguage(lang) }
                    .padding(vertical = 6.5.dp),
                contentAlignment = Alignment.Center
            ) {
                AppleText(
                    text = label,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppleText(
            text = s.uiFontSizeTitle,
            color = primaryText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        AppleText(
            text = settings.uiFontSize.formattedLabel(s),
            color = secondaryText,
            fontSize = 11.5.sp,
            fontFeatureSettings = "tnum"
        )
    }
    Spacer(Modifier.height(6.dp))
    UiFontSizeSlider(
        selected = settings.uiFontSize,
        darkTheme = darkTheme,
        primaryText = primaryText,
        secondaryText = secondaryText,
        onSelect = onSelectUiFontSize,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(12.dp))
    AppleText(
        text = s.sidebarHighlightModeTitle,
        color = primaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(7.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (darkTheme) Color(0x24FFFFFF) else Color(0x10000000))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        SidebarHighlightMode.entries.forEach { mode ->
            val selected = settings.sidebarHighlightMode == mode
            val label = if (mode == SidebarHighlightMode.FOCUS_AWARE) s.modeFocusAware else s.modeAlwaysAccent
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(2.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x18000000), spotColor = Color(0x22000000))
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (darkTheme) Color(0x3DFFFFFF) else Color.White)
                        } else {
                            Modifier.clip(RoundedCornerShape(8.dp))
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectMode(mode) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                AppleText(
                    text = label,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    Spacer(Modifier.height(5.dp))
    AppleText(
        text = if (settings.sidebarHighlightMode == SidebarHighlightMode.FOCUS_AWARE) s.modeFocusAwareDesc else s.modeAlwaysAccentDesc,
        color = secondaryText,
        fontSize = 11.sp,
        lineHeight = 14.5.sp
    )

    Spacer(Modifier.height(12.dp))
    AppleText(
        text = s.sidebarHighlightColorTitle,
        color = primaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SidebarHighlightColor.entries.forEach { option ->
            val selected = settings.sidebarHighlightColor == option
            val swatch = option.resolveBg(darkTheme)
            val colorLabel = when (option) {
                SidebarHighlightColor.BLUE -> s.colorBlue
                SidebarHighlightColor.GRAPHITE -> s.colorGraphite
                SidebarHighlightColor.SLATE_BLUE -> s.colorSlateBlue
                SidebarHighlightColor.PURPLE -> s.colorPurple
                SidebarHighlightColor.PINK -> s.colorPink
                SidebarHighlightColor.ORANGE -> s.colorOrange
                SidebarHighlightColor.GREEN -> s.colorGreen
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectColor(option) }
                    .padding(horizontal = 2.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .then(
                            if (selected) {
                                Modifier.border(2.dp, if (darkTheme) Color.White else PreviewColors.AppleBlue, CircleShape)
                            } else {
                                Modifier.border(0.75.dp, if (darkTheme) Color(0x33FFFFFF) else Color(0x22000000), CircleShape)
                            }
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(swatch)
                )
                Spacer(Modifier.height(3.dp))
                AppleText(
                    text = colorLabel,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    AppleText(
        text = s.toastLevelTitle,
        color = primaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(7.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (darkTheme) Color(0x24FFFFFF) else Color(0x10000000))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val toastOptions = listOf(
            ToastFeedbackLevel.ESSENTIAL to s.toastEssential,
            ToastFeedbackLevel.ALL to s.toastAll,
            ToastFeedbackLevel.OFF to s.toastOff
        )
        toastOptions.forEach { (level, label) ->
            val selected = settings.toastFeedbackLevel == level
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(2.dp, RoundedCornerShape(8.dp), ambientColor = Color(0x18000000), spotColor = Color(0x22000000))
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (darkTheme) Color(0x3DFFFFFF) else Color.White)
                        } else {
                            Modifier.clip(RoundedCornerShape(8.dp))
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectToastLevel(level) }
                    .padding(vertical = 6.5.dp),
                contentAlignment = Alignment.Center
            ) {
                AppleText(
                    text = label,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    Spacer(Modifier.height(5.dp))
    AppleText(
        text = when (settings.toastFeedbackLevel) {
            ToastFeedbackLevel.ESSENTIAL -> s.toastEssentialDesc
            ToastFeedbackLevel.ALL -> s.toastAllDesc
            ToastFeedbackLevel.OFF -> s.toastOffDesc
        },
        color = secondaryText,
        fontSize = 11.sp,
        lineHeight = 14.5.sp
    )
}

@Composable
fun PreviewSettingsPopover(
    settings: PreviewSettings,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectMode: (SidebarHighlightMode) -> Unit,
    onSelectColor: (SidebarHighlightColor) -> Unit,
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit = {},
    onDismiss: () -> Unit
) {
    val s = appStrings()
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    AppleGlassPopoverPanel(
        title = s.previewSettings,
        darkTheme = darkTheme,
        alignment = Alignment.TopEnd,
        topMargin = 56.dp,
        horizontalMargin = 16.dp,
        minWidth = 312.dp,
        maxWidth = 362.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton(s.done, onClick = onDismiss, primary = true, darkTheme = darkTheme)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleText(s.darkAppearance, color = primaryText, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            AppleSwitch(checked = darkTheme, onCheckedChange = { onToggleTheme() }, darkTheme = darkTheme)
        }
        Spacer(Modifier.height(10.dp))
        AppleHairlineDivider(darkTheme)
        Spacer(Modifier.height(10.dp))
        SidebarHighlightSettingsSection(
            settings = settings,
            darkTheme = darkTheme,
            onSelectLanguage = onSelectLanguage,
            onSelectUiFontSize = onSelectUiFontSize,
            onSelectMode = onSelectMode,
            onSelectColor = onSelectColor,
            onSelectToastLevel = onSelectToastLevel
        )
        Spacer(Modifier.height(6.dp))
        AppleHairlineDivider(darkTheme)
    }
}

/**
 * Authentic macOS 27 / iPadOS 26 Full-Screen Inset-Grouped Settings Page:
 * - Translucent top navigation bar with tactile `< Back` Liquid Glass pill and centered title
 * - Zero awkward empty sidebar: balanced centered inset-grouped Apple cards (`maxWidth = 720dp`)
 * - 3 realistic macOS Tahoe wallpaper + miniature Preview window cards (Light / Dark / Auto)
 * - Authentic right-aligned compact macOS segmented controls & jewel-like Accent Color dots
 */
@Composable
fun PreviewSettingsPage(
    settings: PreviewSettings,
    darkTheme: Boolean,
    onSelectThemeOverride: (Boolean?) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectUiFontSize: (UiFontSize) -> Unit = {},
    onSelectMode: (SidebarHighlightMode) -> Unit,
    onSelectColor: (SidebarHighlightColor) -> Unit,
    onSelectToastLevel: (ToastFeedbackLevel) -> Unit,
    onToggleReadingProgressBar: (Boolean) -> Unit = {},
    onToggleFullSizeFolderCard: (Boolean) -> Unit = {},
    onToggleHomeSidebarDefault: (Boolean) -> Unit = {},
    onSelectStartupHomeTab: (StartupHomeTab) -> Unit = {},
    onToggleCustomSort: (Boolean) -> Unit = {},
    onToggleTapFullScreen: (Boolean) -> Unit = {},
    onSelectSettingsEntryLocation: (SettingsEntryLocation) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = appStrings()
    val isWide = LocalConfiguration.current.screenWidthDp >= 640

    val pageBg = if (darkTheme) Color(0xFF141414) else Color(0xFFF5F5F5)
    val cardBg = if (darkTheme) Color(0xFF1F1F1F) else Color.White
    val cardBorder = if (darkTheme) Color(0x18FFFFFF) else Color(0x0C000000)
    val dividerColor = if (darkTheme) Color(0x22FFFFFF) else Color(0x14000000)
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val cardShape = RoundedCornerShape(16.dp)

    val selectedColorName = when (settings.sidebarHighlightColor) {
        SidebarHighlightColor.BLUE -> s.colorBlue
        SidebarHighlightColor.GRAPHITE -> s.colorGraphite
        SidebarHighlightColor.SLATE_BLUE -> s.colorSlateBlue
        SidebarHighlightColor.PURPLE -> s.colorPurple
        SidebarHighlightColor.PINK -> s.colorPink
        SidebarHighlightColor.ORANGE -> s.colorOrange
        SidebarHighlightColor.GREEN -> s.colorGreen
    }

    LiquidGlassHost(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        backdrop = {
            // Centered Apple Inset-Grouped Scroll Body (glides under the floating Liquid Glass back button!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageBg),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(
                            start = if (isWide) 28.dp else 16.dp,
                            end = if (isWide) 28.dp else 16.dp,
                            top = if (isWide) 66.dp else 62.dp,
                            bottom = if (isWide) 24.dp else 18.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                // === SECTION 1: APPEARANCE (macOS Tahoe 3-card Light / Dark / Auto + Sidebar Highlight) ===
                SettingsSectionBlock(
                    header = if (s.isEn) "APPEARANCE" else "外观",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    cardShape = cardShape,
                    secondaryText = secondaryText
                ) {
                    // 3 realistic macOS Tahoe wallpaper + miniature Preview window cards
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 10.dp)
                    ) {
                        MacTahoeAppearanceCard(
                            label = if (s.isEn) "Light" else "浅色",
                            mode = ThemeCardMode.LIGHT,
                            selected = settings.darkThemeOverride == false,
                            darkTheme = darkTheme,
                            secondaryText = secondaryText,
                            onClick = { onSelectThemeOverride(false) },
                            modifier = Modifier.weight(1f)
                        )
                        MacTahoeAppearanceCard(
                            label = if (s.isEn) "Dark" else "深色",
                            mode = ThemeCardMode.DARK,
                            selected = settings.darkThemeOverride == true,
                            darkTheme = darkTheme,
                            secondaryText = secondaryText,
                            onClick = { onSelectThemeOverride(true) },
                            modifier = Modifier.weight(1f)
                        )
                        MacTahoeAppearanceCard(
                            label = if (s.isEn) "Auto" else "自动",
                            mode = ThemeCardMode.AUTO,
                            selected = settings.darkThemeOverride == null,
                            darkTheme = darkTheme,
                            secondaryText = secondaryText,
                            onClick = { onSelectThemeOverride(null) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    // Row: UI Text Size (Apple iPadOS/macOS stepped A—A slider)
                    SettingsPreferenceRow(
                        title = s.uiFontSizeTitle,
                        subtitle = settings.uiFontSize.formattedLabel(s),
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        UiFontSizeSlider(
                            selected = settings.uiFontSize,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectUiFontSize,
                            modifier = if (isWide) Modifier.width(236.dp) else Modifier.fillMaxWidth()
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    // Row: Sidebar Highlight Mode (label left + compact macOS segmented pill right)
                    SettingsPreferenceRow(
                        title = s.sidebarHighlightModeTitle,
                        subtitle = if (settings.sidebarHighlightMode == SidebarHighlightMode.FOCUS_AWARE) {
                            s.modeFocusAwareDesc
                        } else {
                            s.modeAlwaysAccentDesc
                        },
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        CompactSegmentedControl(
                            options = listOf(
                                SidebarHighlightMode.FOCUS_AWARE to s.modeFocusAware,
                                SidebarHighlightMode.ALWAYS_ACCENT to s.modeAlwaysAccent
                            ),
                            selected = settings.sidebarHighlightMode,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectMode
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    // Row: Sidebar Highlight Accent Color (macOS 7 jewel dots)
                    SettingsPreferenceRow(
                        title = s.sidebarHighlightColorTitle,
                        subtitle = selectedColorName,
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SidebarHighlightColor.entries.forEach { option ->
                                val selected = settings.sidebarHighlightColor == option
                                val swatch = option.resolveBg(darkTheme)
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 2.dp,
                                                    color = if (darkTheme) Color.White else PreviewColors.AppleBlue,
                                                    shape = CircleShape
                                                )
                                            } else {
                                                Modifier.border(
                                                    width = 0.75.dp,
                                                    color = if (darkTheme) Color(0x30FFFFFF) else Color(0x1E000000),
                                                    shape = CircleShape
                                                )
                                            }
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { onSelectColor(option) }
                                        .padding(3.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (option == SidebarHighlightColor.GRAPHITE && !darkTheme) {
                                                        Color(0xFF1D1D1F)
                                                    } else {
                                                        Color.White
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // === SECTION 2: GENERAL (Language & Toast Feedback) ===
                SettingsSectionBlock(
                    header = if (s.isEn) "GENERAL" else "通用",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    cardShape = cardShape,
                    secondaryText = secondaryText
                ) {
                    SettingsPreferenceRow(
                        title = if (s.isEn) "Language" else "界面语言",
                        subtitle = null,
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        CompactSegmentedControl(
                            options = listOf(
                                AppLanguage.SYSTEM to s.langSystem,
                                AppLanguage.ZH to s.langZh,
                                AppLanguage.EN to s.langEn
                            ),
                            selected = settings.language,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectLanguage
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = s.toastLevelTitle,
                        subtitle = when (settings.toastFeedbackLevel) {
                            ToastFeedbackLevel.ESSENTIAL -> s.toastEssentialDesc
                            ToastFeedbackLevel.ALL -> s.toastAllDesc
                            ToastFeedbackLevel.OFF -> s.toastOffDesc
                        },
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        CompactSegmentedControl(
                            options = listOf(
                                ToastFeedbackLevel.ESSENTIAL to s.toastEssential,
                                ToastFeedbackLevel.ALL to s.toastAll,
                                ToastFeedbackLevel.OFF to s.toastOff
                            ),
                            selected = settings.toastFeedbackLevel,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectToastLevel
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Cover Reading Progress" else "封面阅读进度条",
                        subtitle = if (s.isEn) "Show a subtle blue progress bar on document covers" else "在首页文稿封面底部显示蓝色阅读进度条",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        AppleSwitch(
                            checked = settings.showReadingProgressBar,
                            onCheckedChange = onToggleReadingProgressBar,
                            darkTheme = darkTheme
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Full-Size Folder Cards" else "等大文件夹卡片",
                        subtitle = if (s.isEn) "Match folder size to PDF covers; turn off to use classic folder icon" else "使用与 PDF 封面等大的档案夹卡片；关闭则使用经典文件夹图标",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        AppleSwitch(
                            checked = settings.fullSizeFolderCard,
                            onCheckedChange = onToggleFullSizeFolderCard,
                            darkTheme = darkTheme
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Default Launch View" else "启动默认页面",
                        subtitle = if (s.isEn) "Choose which location opens when launching Preview" else "指定打开应用时首页默认选中的位置",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        CompactSegmentedControl(
                            options = listOf(
                                StartupHomeTab.RECENTS to s.recents,
                                StartupHomeTab.ON_DEVICE to s.onDevice
                            ),
                            selected = settings.startupHomeTab,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectStartupHomeTab
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Show Sidebar on Launch" else "启动时展开首页侧边栏",
                        subtitle = if (s.isEn) "Keep the left navigation panel open when opening the app" else "控制打开应用时首页左侧边栏默认展开或隐藏",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        AppleSwitch(
                            checked = settings.homeSidebarDefaultOpen,
                            onCheckedChange = onToggleHomeSidebarDefault,
                            darkTheme = darkTheme
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Custom Order Sorting" else "自定义排序",
                        subtitle = if (s.isEn) "Allow long-press dragging to manually reorder documents" else "开启后可在排序菜单中启用长按拖拽手动调整文稿顺序",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        AppleSwitch(
                            checked = settings.enableCustomSort,
                            onCheckedChange = onToggleCustomSort,
                            darkTheme = darkTheme
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Tap to Enter Full Screen" else "轻点画面进入全屏",
                        subtitle = if (s.isEn) "Tap the document canvas while reading to hide or show toolbars" else "阅读时轻点 PDF 画面自动隐藏或显示工具栏",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        AppleSwitch(
                            checked = settings.tapToToggleFullScreen,
                            onCheckedChange = onToggleTapFullScreen,
                            darkTheme = darkTheme
                        )
                    }

                    SettingsInsetDivider(dividerColor)

                    SettingsPreferenceRow(
                        title = if (s.isEn) "Settings Button Location" else "设置入口位置",
                        subtitle = if (s.isEn) "Place the Settings button in the top toolbar or sidebar" else "选择将设置入口放在首页顶部工具栏或左侧边栏底部",
                        isWide = isWide,
                        primaryText = primaryText,
                        secondaryText = secondaryText
                    ) {
                        CompactSegmentedControl(
                            options = listOf(
                                SettingsEntryLocation.HEADER to (if (s.isEn) "Header" else "顶部工具栏"),
                                SettingsEntryLocation.SIDEBAR to (if (s.isEn) "Sidebar" else "侧边栏")
                            ),
                            selected = settings.settingsEntryLocation,
                            darkTheme = darkTheme,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onSelect = onSelectSettingsEntryLocation
                        )
                    }
                }
            }
            }
        },
        overlay = {
            // Authentic iPadOS 26 / macOS 27 Floating Liquid Glass Navigation Bar with true AGSL circular Back button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                pageBg.copy(alpha = 0.94f),
                                pageBg.copy(alpha = 0.72f),
                                pageBg.copy(alpha = 0f)
                            )
                        )
                    )
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = if (isWide) 20.dp else 14.dp)
            ) {
                LiquidGlassCircleButton(
                    onClick = onBack,
                    darkTheme = darkTheme,
                    size = 38.dp,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    AppleIcon(
                        drawableRes = SfSymbols.ChevronBack,
                        contentDescription = if (s.isEn) "Back" else "返回",
                        tint = primaryText,
                        modifier = Modifier.size(27.dp)
                    )
                }

                AppleText(
                    text = if (s.isEn) "Settings" else "设置",
                    color = primaryText,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    )
}

private enum class ThemeCardMode { LIGHT, DARK, AUTO }

@Composable
private fun MacTahoeAppearanceCard(
    label: String,
    mode: ThemeCardMode,
    selected: Boolean,
    darkTheme: Boolean,
    secondaryText: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val outerShape = RoundedCornerShape(14.dp)
    val innerShape = RoundedCornerShape(10.dp)
    val idleBorder = if (darkTheme) Color(0x28FFFFFF) else Color(0x1C000000)

    Column(
        modifier = modifier
            .clip(outerShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(outerShape)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) PreviewColors.AppleBlue else idleBorder,
                    shape = outerShape
                )
                .padding(3.5.dp)
                .clip(innerShape)
        ) {
            when (mode) {
                ThemeCardMode.LIGHT -> MiniMacDesktopPreview(isDark = false, modifier = Modifier.fillMaxSize())
                ThemeCardMode.DARK -> MiniMacDesktopPreview(isDark = true, modifier = Modifier.fillMaxSize())
                ThemeCardMode.AUTO -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            MiniMacDesktopPreview(isDark = false, splitRight = false, modifier = Modifier.fillMaxSize())
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            MiniMacDesktopPreview(isDark = true, splitRight = true, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        AppleText(
            text = label,
            color = if (selected) PreviewColors.AppleBlue else secondaryText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun MiniMacDesktopPreview(
    isDark: Boolean,
    splitRight: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val wallpaper = if (isDark) {
        Brush.linearGradient(
            listOf(Color(0xFF1A1E3A), Color(0xFF33214A), Color(0xFF182A3E))
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFF9AC9FF), Color(0xFFC5B4F8), Color(0xFFFAD3B8))
        )
    }
    val winBg = if (isDark) Color(0xEB222226) else Color(0xF5FFFFFF)
    val sideBg = if (isDark) Color(0xEB2C2C32) else Color(0xF0F1F1F6)
    val lineCol = if (isDark) Color(0x40FFFFFF) else Color(0x1E000000)
    val winBorder = if (isDark) Color(0x28FFFFFF) else Color(0x18000000)

    Box(
        modifier = modifier
            .background(wallpaper)
            .padding(
                start = if (splitRight == true) 0.dp else 10.dp,
                end = if (splitRight == false) 0.dp else 10.dp,
                top = 12.dp,
                bottom = 0.dp
            )
    ) {
        val winShape = when (splitRight) {
            false -> RoundedCornerShape(topStart = 7.dp)
            true -> RoundedCornerShape(topEnd = 7.dp)
            null -> RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .shadow(6.dp, winShape, ambientColor = Color(0x28000000), spotColor = Color(0x36000000))
                .clip(winShape)
                .background(winBg)
                .border(0.5.dp, winBorder, winShape)
        ) {
            if (splitRight != true) {
                Column(
                    modifier = Modifier
                        .width(if (splitRight == false) 36.dp else 44.dp)
                        .fillMaxHeight()
                        .background(sideBg)
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFFFF5F57)))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFFFEBC2E)))
                        Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF28C840)))
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height(5.5.dp).clip(RoundedCornerShape(2.5.dp)).background(PreviewColors.AppleBlue))
                    Box(Modifier.fillMaxWidth(0.76f).height(4.5.dp).clip(RoundedCornerShape(2.dp)).background(lineCol))
                    Box(Modifier.fillMaxWidth(0.62f).height(4.5.dp).clip(RoundedCornerShape(2.dp)).background(lineCol))
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 9.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.5.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.58f).height(5.5.dp).clip(RoundedCornerShape(2.5.dp)).background(lineCol))
                Box(Modifier.fillMaxWidth(0.92f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(lineCol.copy(alpha = lineCol.alpha * 0.65f)))
                Box(Modifier.fillMaxWidth(0.80f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(lineCol.copy(alpha = lineCol.alpha * 0.65f)))
                Box(Modifier.fillMaxWidth(0.46f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(lineCol.copy(alpha = lineCol.alpha * 0.65f)))
            }
        }
    }
}

@Composable
private fun SettingsSectionBlock(
    header: String,
    cardBg: Color,
    cardBorder: Color,
    cardShape: RoundedCornerShape,
    secondaryText: Color,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        AppleText(
            text = header,
            color = secondaryText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cardBg)
                .then(if (cardBorder != Color.Transparent) Modifier.border(0.75.dp, cardBorder, cardShape) else Modifier),
            content = content
        )
    }
}

@Composable
private fun SettingsInsetDivider(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp)
            .height(0.5.dp)
            .background(color)
    )
}

@Composable
private fun SettingsPreferenceRow(
    title: String,
    subtitle: String?,
    isWide: Boolean,
    primaryText: Color,
    secondaryText: Color,
    control: @Composable () -> Unit
) {
    if (isWide) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.5.dp)
            ) {
                AppleText(
                    text = title,
                    color = primaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                if (!subtitle.isNullOrBlank()) {
                    AppleText(
                        text = subtitle,
                        color = secondaryText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
            control()
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppleText(text = title, color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    AppleText(text = subtitle, color = secondaryText, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            control()
        }
    }
}

@Composable
private fun <T> CompactSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (darkTheme) Color(0x26FFFFFF) else Color(0x10000000))
            .padding(2.5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (value, label) ->
            val isSel = selected == value
            Box(
                modifier = Modifier
                    .then(
                        if (isSel) {
                            Modifier
                                .shadow(1.5.dp, RoundedCornerShape(7.dp), ambientColor = Color(0x18000000), spotColor = Color(0x22000000))
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (darkTheme) Color(0x42FFFFFF) else Color.White)
                        } else {
                            Modifier.clip(RoundedCornerShape(7.dp))
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                AppleText(
                    text = label,
                    color = if (isSel) primaryText else secondaryText,
                    fontSize = 12.5.sp,
                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun UiFontSizeSlider(
    selected: UiFontSize,
    darkTheme: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onSelect: (UiFontSize) -> Unit,
    modifier: Modifier = Modifier
) {
    val steps = UiFontSize.entries
    val maxIdx = (steps.size - 1).coerceAtLeast(1)
    val selectedIndex = steps.indexOf(selected).coerceIn(0, maxIdx)
    val defaultIndex = steps.indexOf(UiFontSize.DEFAULT).coerceIn(0, maxIdx)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat() / maxIdx) }

    val targetFraction = if (isDragging) dragFraction else selectedIndex.toFloat() / maxIdx
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (isDragging) androidx.compose.animation.core.snap() else PreviewMotion.appleSpring(),
        label = "uiFontSizeThumb"
    )

    val smallASp = with(density) { 12.dp.toSp() }
    val largeASp = with(density) { 18.dp.toSp() }
    val trackInactive = if (darkTheme) Color(0x38FFFFFF) else Color(0x22000000)
    val tickInactive = if (darkTheme) Color(0x52FFFFFF) else Color(0x36000000)
    val thumbBorder = if (darkTheme) Color(0x36FFFFFF) else Color(0x1C000000)

    fun selectIndex(index: Int) {
        val clamped = index.coerceIn(0, maxIdx)
        if (clamped != latestSelectedIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestOnSelect(steps[clamped])
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = selectedIndex > 0
                ) { selectIndex(selectedIndex - 1) },
            contentAlignment = Alignment.Center
        ) {
            AppleText(
                text = "A",
                color = if (selectedIndex > 0) primaryText else secondaryText.copy(alpha = 0.45f),
                fontSize = smallASp,
                fontWeight = FontWeight.Medium
            )
        }

        val thumbSize = 22.dp
        val thumbRadius = thumbSize / 2
        val padPx = with(density) { thumbRadius.toPx() }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .pointerInput(steps.size, padPx) {
                    detectTapGestures { pos ->
                        val trackW = (size.width - padPx * 2f).coerceAtLeast(1f)
                        val frac = ((pos.x - padPx) / trackW).coerceIn(0f, 1f)
                        selectIndex((frac * maxIdx).roundToInt())
                    }
                }
                .pointerInput(steps.size, padPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos ->
                            isDragging = true
                            val trackW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val frac = ((pos.x - padPx) / trackW).coerceIn(0f, 1f)
                            dragFraction = frac
                            selectIndex((frac * maxIdx).roundToInt())
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val trackW = (size.width - padPx * 2f).coerceAtLeast(1f)
                            val frac = ((change.position.x - padPx) / trackW).coerceIn(0f, 1f)
                            dragFraction = frac
                            selectIndex((frac * maxIdx).roundToInt())
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val travelWidth = (maxWidth - thumbSize).coerceAtLeast(1.dp)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = thumbRadius.toPx()
                val trackW = (size.width - padX * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val trackH = 3.5.dp.toPx()
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                drawRoundRect(
                    color = trackInactive,
                    topLeft = Offset(padX, centerY - trackH / 2f),
                    size = Size(trackW, trackH),
                    cornerRadius = corner
                )
                val activeW = (trackW * animatedFraction).coerceIn(0f, trackW)
                if (activeW > 0f) {
                    drawRoundRect(
                        color = PreviewColors.AppleBlue,
                        topLeft = Offset(padX, centerY - trackH / 2f),
                        size = Size(activeW, trackH),
                        cornerRadius = corner
                    )
                }

                for (i in 0..maxIdx) {
                    val x = padX + trackW * (i.toFloat() / maxIdx)
                    val tickH = if (i == defaultIndex) 11.dp.toPx() else 7.dp.toPx()
                    val isActiveTick = i.toFloat() / maxIdx <= animatedFraction + 0.001f
                    drawLine(
                        color = if (isActiveTick) PreviewColors.AppleBlue else tickInactive,
                        start = Offset(x, centerY - tickH / 2f),
                        end = Offset(x, centerY + tickH / 2f),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = travelWidth * animatedFraction)
                    .size(thumbSize)
                    .shadow(
                        elevation = 3.dp,
                        shape = CircleShape,
                        ambientColor = Color(0x2A000000),
                        spotColor = Color(0x36000000)
                    )
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.75.dp, thumbBorder, CircleShape)
            )
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = selectedIndex < maxIdx
                ) { selectIndex(selectedIndex + 1) },
            contentAlignment = Alignment.Center
        ) {
            AppleText(
                text = "A",
                color = if (selectedIndex < maxIdx) primaryText else secondaryText.copy(alpha = 0.45f),
                fontSize = largeASp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
