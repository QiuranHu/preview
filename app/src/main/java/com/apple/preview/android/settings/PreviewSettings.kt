package com.apple.preview.android.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apple.preview.liquidglass.AppleActionButton
import com.apple.preview.liquidglass.AppleGlassPopoverPanel
import com.apple.preview.liquidglass.AppleHairlineDivider
import com.apple.preview.liquidglass.AppleText
import com.apple.preview.liquidglass.PreviewColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SidebarHighlightMode(val label: String, val desc: String) {
    FOCUS_AWARE("随焦点切换", "点击侧边栏为高亮色，点击正文自动切换为柔和灰蓝"),
    ALWAYS_ACCENT("始终高亮", "点击正文时侧边栏也保持高亮色")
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
    val sidebarHighlightMode: SidebarHighlightMode = SidebarHighlightMode.FOCUS_AWARE,
    val sidebarHighlightColor: SidebarHighlightColor = SidebarHighlightColor.BLUE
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
        val mode = runCatching {
            SidebarHighlightMode.valueOf(prefs.getString("sidebar_hl_mode", SidebarHighlightMode.FOCUS_AWARE.name)!!)
        }.getOrDefault(SidebarHighlightMode.FOCUS_AWARE)
        val color = runCatching {
            SidebarHighlightColor.valueOf(prefs.getString("sidebar_hl_color", SidebarHighlightColor.BLUE.name)!!)
        }.getOrDefault(SidebarHighlightColor.BLUE)
        return PreviewSettings(sidebarHighlightMode = mode, sidebarHighlightColor = color)
    }

    fun setHighlightMode(mode: SidebarHighlightMode) {
        prefs.edit().putString("sidebar_hl_mode", mode.name).apply()
        _settings.update { it.copy(sidebarHighlightMode = mode) }
    }

    fun setHighlightColor(color: SidebarHighlightColor) {
        prefs.edit().putString("sidebar_hl_color", color.name).apply()
        _settings.update { it.copy(sidebarHighlightColor = color) }
    }
}

@Composable
fun SidebarHighlightSettingsSection(
    settings: PreviewSettings,
    darkTheme: Boolean,
    onSelectMode: (SidebarHighlightMode) -> Unit,
    onSelectColor: (SidebarHighlightColor) -> Unit
) {
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight

    AppleText(
        text = "侧边栏选中高亮方式",
        color = primaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium
    )
    Spacer(Modifier.height(7.dp))
    // Native macOS capsule segmented control to switch between the 2 behaviors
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
                    text = mode.label,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    Spacer(Modifier.height(5.dp))
    AppleText(
        text = settings.sidebarHighlightMode.desc,
        color = secondaryText,
        fontSize = 11.sp,
        lineHeight = 14.5.sp
    )

    Spacer(Modifier.height(12.dp))
    AppleText(
        text = "侧边栏高亮颜色",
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectColor(option) }
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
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
                    text = option.label,
                    color = if (selected) primaryText else secondaryText,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun PreviewSettingsPopover(
    settings: PreviewSettings,
    darkTheme: Boolean,
    onSelectMode: (SidebarHighlightMode) -> Unit,
    onSelectColor: (SidebarHighlightColor) -> Unit,
    onDismiss: () -> Unit
) {
    AppleGlassPopoverPanel(
        title = "预览设置",
        darkTheme = darkTheme,
        alignment = Alignment.TopEnd,
        topMargin = 56.dp,
        horizontalMargin = 16.dp,
        minWidth = 308.dp,
        maxWidth = 356.dp,
        onDismiss = onDismiss,
        actions = {
            AppleActionButton("完成", onClick = onDismiss, primary = true, darkTheme = darkTheme)
        }
    ) {
        SidebarHighlightSettingsSection(
            settings = settings,
            darkTheme = darkTheme,
            onSelectMode = onSelectMode,
            onSelectColor = onSelectColor
        )
        Spacer(Modifier.height(6.dp))
        AppleHairlineDivider(darkTheme)
    }
}
