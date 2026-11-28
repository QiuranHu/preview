package com.apple.preview.liquidglass

import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@Stable
class LiquidGlassBackdropState(
    val backdropLayer: GraphicsLayer
) {
    var rootOffset by mutableStateOf(Offset.Zero)
        internal set
    var hasCaptured by mutableStateOf(false)
        internal set
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Marks the underlying content (e.g., full-bleed PDF viewport or Library grid)
 * as the live GPU backdrop texture sampled by all floating Liquid Glass surfaces.
 */
@Composable
fun LiquidGlassHost(
    modifier: Modifier = Modifier,
    backdrop: @Composable BoxScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit
) {
    val state = rememberLiquidGlassBackdropState()
    Box(modifier = modifier) {
        // Backdrop MUST NOT read its own GraphicsLayer (prevents HWUI RenderNode cycle!)
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .onGloballyPositioned { coords ->
                        state.rootOffset = coords.positionInRoot()
                    }
                    .drawWithContent {
                        state.backdropLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        state.hasCaptured = true
                        drawLayer(state.backdropLayer)
                    },
                content = backdrop
            )
        }
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides state) {
            overlay()
        }
    }
}

data class LiquidGlassStyle(
    val cornerRadius: Dp = 20.dp,
    val blurRadius: Dp = 14.dp,
    val bezelWidth: Dp = 9.dp,
    val refractionStrength: Float = 14f,
    val chromaticAberration: Float = 1.6f,
    val tintColor: Color = Color(0x42FFFFFF),
    val rimLightColor: Color = Color(0xF5FFFFFF),
    val rimBorderColor: Color = Color(0x28000000),
    val specularIntensity: Float = 0.78f,
    val vibrancyBoost: Float = 0.18f,
    val shadowElevation: Dp = 3.5.dp,
    val isDark: Boolean = false
) {
    companion object {
        fun previewLightPill(cornerRadius: Dp = 20.dp) = LiquidGlassStyle(
            cornerRadius = cornerRadius,
            blurRadius = 10.dp,
            bezelWidth = 9.dp,
            refractionStrength = 18f,
            chromaticAberration = 1.6f,
            // Weightless crystal glass calibrated directly to macOS 27 Preview (#EAEAEA rim + ethereal halo)
            tintColor = Color(0x52FFFFFF),
            rimLightColor = Color(0xFCFFFFFF),
            rimBorderColor = Color(0x16000000),
            specularIntensity = 0.90f,
            vibrancyBoost = 0.20f,
            shadowElevation = 4.dp,
            isDark = false
        )

        fun previewDarkPill(cornerRadius: Dp = 20.dp) = LiquidGlassStyle(
            cornerRadius = cornerRadius,
            blurRadius = 18.dp,
            bezelWidth = 10.dp,
            refractionStrength = 20f,
            chromaticAberration = 2.0f,
            tintColor = Color(0x8E242428),
            rimLightColor = Color(0x36FFFFFF),
            rimBorderColor = Color(0x18FFFFFF),
            specularIntensity = 0.56f,
            vibrancyBoost = 0.20f,
            shadowElevation = 6.dp,
            isDark = true
        )

        fun previewLightPanel(cornerRadius: Dp = 18.dp) = LiquidGlassStyle(
            cornerRadius = cornerRadius,
            blurRadius = 24.dp,
            bezelWidth = 11.dp,
            refractionStrength = 16f,
            chromaticAberration = 1.4f,
            tintColor = Color(0xBAFAFAFC),
            rimLightColor = Color(0xFFFFFFFF),
            rimBorderColor = Color(0x24000000),
            specularIntensity = 0.80f,
            vibrancyBoost = 0.16f,
            shadowElevation = 14.dp,
            isDark = false
        )

        fun previewDarkPanel(cornerRadius: Dp = 18.dp) = LiquidGlassStyle(
            cornerRadius = cornerRadius,
            blurRadius = 26.dp,
            bezelWidth = 11.dp,
            refractionStrength = 16f,
            chromaticAberration = 1.5f,
            tintColor = Color(0xC2222226),
            rimLightColor = Color(0x52FFFFFF),
            rimBorderColor = Color(0x32FFFFFF),
            specularIntensity = 0.62f,
            vibrancyBoost = 0.18f,
            shadowElevation = 18.dp,
            isDark = true
        )
    }
}

/**
 * Core Liquid Glass surface: renders refracted + blurred live GPU backdrop behind children
 * on Android 13+ (AGSL RuntimeShader), hardware blur on Android 12, and frosted glass fallback on <=11.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    style: LiquidGlassStyle = LiquidGlassStyle.previewLightPill(),
    pressLens: Float = 0f,
    content: @Composable BoxScope.() -> Unit
) {
    val backdropState = LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current
    val shape = RoundedCornerShape(style.cornerRadius)

    var positionInRoot by remember { mutableStateOf(Offset.Zero) }
    var componentSize by remember { mutableStateOf(IntSize.Zero) }

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassShaders.createShader()
        } else null
    }

    val blurPx = with(density) { style.blurRadius.toPx() }
    val cornerPx = with(density) { style.cornerRadius.toPx() }
    val bezelPx = with(density) { style.bezelWidth.toPx() }

    val shadowRadiusPx = with(density) { (style.shadowElevation * 1.15f).toPx() }
    val shadowDyPx = with(density) { (style.shadowElevation * 0.35f).coerceAtMost(3.dp).toPx() }
    val shadowPaint = remember(style.isDark, shadowRadiusPx, shadowDyPx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = if (style.isDark) Color(0x28000000).toArgb() else Color(0x01FFFFFF).toArgb()
            setShadowLayer(
                shadowRadiusPx,
                0f,
                shadowDyPx,
                if (style.isDark) 0x52000000.toInt() else 0x0A000000
            )
        }
    }

    Box(
        modifier = modifier
            .drawBehind {
                // Silky CoreGraphics-grade hovering glass shadow (exact macOS 27 floating pill halo!)
                drawIntoCanvas { canvas ->
                    val r = cornerPx.coerceAtMost(minOf(size.width, size.height) / 2f)
                    canvas.nativeCanvas.drawRoundRect(
                        0f, 0f, size.width, size.height, r, r, shadowPaint
                    )
                }
            }
            .clip(shape)
            .onGloballyPositioned { coords ->
                positionInRoot = coords.positionInRoot()
                componentSize = coords.size
            }
    ) {
        // Live refracted backdrop layer (API 33+ AGSL, API 31-32 RenderEffect Blur, API <31 frosted)
        if (backdropState != null && backdropState.hasCaptured && componentSize.width > 0 && componentSize.height > 0) {
            val renderEffect = remember(
                componentSize, style, pressLens, blurPx, cornerPx, bezelPx
            ) {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null -> {
                        agslShader.setFloatUniform("size", componentSize.width.toFloat(), componentSize.height.toFloat())
                        agslShader.setFloatUniform("cornerRadius", cornerPx)
                        agslShader.setFloatUniform("bezelWidth", bezelPx)
                        agslShader.setFloatUniform("refractionStrength", style.refractionStrength)
                        agslShader.setFloatUniform("chromaticAberration", style.chromaticAberration)
                        agslShader.setFloatUniform(
                            "tintColor",
                            style.tintColor.red,
                            style.tintColor.green,
                            style.tintColor.blue,
                            style.tintColor.alpha
                        )
                        agslShader.setFloatUniform("specularIntensity", style.specularIntensity)
                        agslShader.setFloatUniform("vibrancyBoost", style.vibrancyBoost)
                        agslShader.setFloatUniform("pressLens", pressLens)
                        agslShader.setFloatUniform("isDark", if (style.isDark) 1f else 0f)

                        val blurEffect = AndroidRenderEffect.createBlurEffect(
                            blurPx, blurPx, Shader.TileMode.CLAMP
                        )
                        val glassEffect = AndroidRenderEffect.createRuntimeShaderEffect(
                            agslShader, "content"
                        )
                        AndroidRenderEffect.createChainEffect(glassEffect, blurEffect).asComposeRenderEffect()
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                        AndroidRenderEffect.createBlurEffect(
                            blurPx, blurPx, Shader.TileMode.CLAMP
                        ).asComposeRenderEffect()
                    }
                    else -> null
                }
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        this.renderEffect = renderEffect
                        this.clip = false
                    }
                    .drawBehind {
                        val dx = backdropState.rootOffset.x - positionInRoot.x
                        val dy = backdropState.rootOffset.y - positionInRoot.y
                        withTransform({ translate(left = dx, top = dy) }) {
                            drawLayer(backdropState.backdropLayer)
                        }
                        // On API < 33 apply tint directly on top of blur/backdrop
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            drawRect(style.tintColor)
                        }
                    }
            )
        } else {
            val fallbackTint = if (style.isDark) Color(0xE6242428) else Color(0xF2FFFFFF)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(fallbackTint)
            )
        }

        // Two-layer optical glass rim: whisper-fine macOS 27 #EAEAEA outer hairline + bright inner specular lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = 0.7.dp,
                    brush = Brush.verticalGradient(
                        colors = if (style.isDark) {
                            listOf(style.rimLightColor, Color(0x16FFFFFF), style.rimBorderColor)
                        } else {
                            listOf(Color(0x12000000), Color(0x0F000000), style.rimBorderColor)
                        }
                    ),
                    shape = shape
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.verticalGradient(
                        colors = if (style.isDark) {
                            listOf(Color(0x1CFFFFFF), Color.Transparent, Color(0x0EFFFFFF))
                        } else {
                            listOf(Color(0xF5FFFFFF), Color(0x1CFFFFFF), Color(0x64FFFFFF))
                        }
                    ),
                    shape = shape
                )
        )

        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
            content()
        }
    }
}
