package com.apple.preview.liquidglass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

object PreviewMotion {
    fun <T> appleSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 420f
    )
    fun appleOffsetSpring() = spring<IntOffset>(
        dampingRatio = 0.88f,
        stiffness = 400f
    )
    fun tactileSpring() = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = 520f
    )
}

object PreviewColors {
    val AppleBlue = Color(0xFF007AFF)
    val ThumbnailSelectedBlue = Color(0xFF0070F5) // Exact macOS 27 Preview sampled blue
    val SidebarLightBg = Color(0xFFEFEFEE)        // Exact Preview warm sidebar gray
    val SidebarDarkBg = Color(0xFF1E1E21)
    val CanvasLightBg = Color(0xFFF2F2F4)         // Exact Preview soft canvas gray so white PDF pages stand out crisply
    val CanvasDarkBg = Color(0xFF141416)
    val TopBarLightBg = Color(0xCCFDFDFE)
    val TopBarDarkBg = Color(0xCC1C1C1E)
    val DividerLight = Color(0xFFDFDFDE)
    val DividerDark = Color(0x24FFFFFF)
    val TextPrimaryLight = Color(0xFF1D1D1F)
    val TextSecondaryLight = Color(0xFF6E6E73)
    val TextPrimaryDark = Color(0xFFF5F5F7)
    val TextSecondaryDark = Color(0xFF98989D)

    // macOS Preview 5 classic highlight colors
    val HighlightYellow = Color(0x88FFE140)
    val HighlightGreen = Color(0x8864D86B)
    val HighlightBlue = Color(0x8860B8FF)
    val HighlightPink = Color(0x88FF7AA2)
    val HighlightPurple = Color(0x88C185FF)
}

@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    darkTheme: Boolean = false,
    height: Dp = 36.dp,
    horizontalPadding: Dp = 4.dp,
    content: @Composable RowScope.() -> Unit
) {
    val style = remember(darkTheme, height) {
        if (darkTheme) LiquidGlassStyle.previewDarkPill(height / 2)
        else LiquidGlassStyle.previewLightPill(height / 2)
    }
    LiquidGlassSurface(
        modifier = modifier.height(height),
        style = style
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

@Composable
fun LiquidGlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = false,
    size: Dp = 36.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lens by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "glassLens"
    )
    val scale = 1f - lens * 0.06f
    val baseStyle = remember(darkTheme, size, active) {
        val base = if (darkTheme) LiquidGlassStyle.previewDarkPill(size / 2)
        else LiquidGlassStyle.previewLightPill(size / 2)
        if (active) base.copy(tintColor = PreviewColors.AppleBlue.copy(alpha = 0.90f)) else base
    }

    LiquidGlassSurface(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            },
        style = baseStyle,
        pressLens = lens
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
fun LiquidGlassSegmentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    darkTheme: Boolean = false,
    horizontalPadding: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "segScale"
    )
    val bg = when {
        selected -> if (darkTheme) Color(0x26FFFFFF) else Color(0x11000000)
        pressed -> if (darkTheme) Color(0x1EFFFFFF) else Color(0x0C000000)
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .height(30.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.36f }) {
            content()
        }
    }
}

@Composable
fun LiquidGlassPillDivider(darkTheme: Boolean = false) {
    Box(
        modifier = Modifier
            .width(0.75.dp)
            .height(20.dp)
            .background(if (darkTheme) PreviewColors.DividerDark else Color(0x30000000))
    )
}

@Composable
fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    darkTheme: Boolean = false,
    cornerRadius: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val style = remember(darkTheme, cornerRadius) {
        if (darkTheme) LiquidGlassStyle.previewDarkPanel(cornerRadius)
        else LiquidGlassStyle.previewLightPanel(cornerRadius)
    }
    LiquidGlassSurface(
        modifier = modifier,
        style = style,
        content = content
    )
}
