package com.apple.preview.liquidglass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.annotation.DrawableRes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AppleText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PreviewColors.TextPrimaryLight,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    fontFeatureSettings: String? = null,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val isDisplay = fontSize.value >= 20f
    val appleFamily = rememberAppleFontFamily(fontWeight, isDisplay = isDisplay)
    val hasCjk = remember(text) { text.any { it.code > 0x2E80 } }
    val effectiveLetterSpacing = when {
        hasCjk -> 0.sp
        letterSpacing != TextUnit.Unspecified -> letterSpacing
        else -> 0.sp
    }
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
        style = TextStyle(
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontFamily = appleFamily,
            // Exact native weight is already baked into appleFamily (SF Pro variable wght + PingFang SC);
            // passing Normal here prevents Android Skia synthetic fake-bolding & preserves PingFang SC CJK fallback!
            fontWeight = FontWeight.Normal,
            letterSpacing = effectiveLetterSpacing,
            fontFeatureSettings = fontFeatureSettings,
            textAlign = textAlign
        )
    )
}

@Composable
fun AppleIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = PreviewColors.TextPrimaryLight
) {
    Image(
        painter = rememberVectorPainter(imageVector),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier
    )
}

@Composable
fun AppleIcon(
    @DrawableRes drawableRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = PreviewColors.TextPrimaryLight
) {
    Image(
        painter = painterResource(id = drawableRes),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier
    )
}

@Composable
fun AppleHairlineDivider(
    darkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(if (darkTheme) PreviewColors.DividerDark else PreviewColors.DividerLight)
    )
}

/**
 * Authentic iOS / iPadOS / macOS Cupertino Switch (48×28dp green toggle with spring-animated white thumb).
 */
@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    darkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> Color(0xFF34C759) // Apple System Green
            darkTheme -> Color(0x3DFFFFFF)
            else -> Color(0x22000000)
        },
        animationSpec = PreviewMotion.appleSpring(),
        label = "appleSwitchTrack"
    )
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = PreviewMotion.appleSpring(),
        label = "appleSwitchThumb"
    )

    Box(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 0.5.dp,
                color = if (checked) Color.Transparent else if (darkTheme) Color(0x22FFFFFF) else Color(0x14000000),
                shape = CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset((20.dp.toPx() * thumbProgress).roundToInt(), 0) }
                .size(24.dp)
                .shadow(3.dp, CircleShape, ambientColor = Color(0x28000000), spotColor = Color(0x38000000))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * Authentic macOS / iOS 12-petal radial Activity Indicator (zero Material CircularProgressIndicator).
 */
@Composable
fun AppleSpinner(
    modifier: Modifier = Modifier.size(24.dp),
    color: Color = PreviewColors.TextSecondaryLight
) {
    val transition = rememberInfiniteTransition(label = "appleSpinner")
    val step by transition.animateFloat(
        initialValue = 0f,
        targetValue = 12f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "spinnerStep"
    )
    Canvas(modifier = modifier) {
        val count = 12
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = minOf(cx, cy) * 0.92f
        val innerR = outerR * 0.50f
        val strokeW = (size.minDimension * 0.105f).coerceAtLeast(1.8f)
        val activeIdx = step.toInt() % count

        for (i in 0 until count) {
            val angle = (i * (360f / count) - 90f) * (PI / 180.0)
            val distBehind = (activeIdx - i + count) % count
            val alpha = (1f - distBehind / count.toFloat()).coerceIn(0.18f, 1f)
            val x1 = cx + innerR * cos(angle).toFloat()
            val y1 = cy + innerR * sin(angle).toFloat()
            val x2 = cx + outerR * cos(angle).toFloat()
            val y2 = cy + outerR * sin(angle).toFloat()
            drawLine(
                color = color.copy(alpha = alpha),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun AppleProgressBar(
    progress: Float,
    darkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .clip(CircleShape)
            .background(if (darkTheme) Color(0x28FFFFFF) else Color(0x18000000))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(2.5.dp)
                .clip(CircleShape)
                .background(PreviewColors.AppleBlue)
        )
    }
}

/**
 * Pure Foundation Popup Menu styled 1:1 like macOS 27 / iPadOS 26 Liquid Glass popover
 * with density-aware anchor offset, screen-edge breathing margin, and Apple spring entrance.
 */
@Composable
fun PreviewDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    darkTheme: Boolean = false,
    alignment: Alignment = Alignment.TopStart,
    yOffsetDp: Dp = 44.dp,
    minWidth: Dp = 180.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!expanded) return
    val density = LocalDensity.current
    val yOffsetPx = with(density) { yOffsetDp.roundToPx() }
    val shape = RoundedCornerShape(15.dp)

    var visible by remember { mutableStateOf(false) }
    val openedAtMs = remember { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(Unit) { visible = true }
    val anim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = PreviewMotion.appleSpring(),
        label = "popoverEntrance"
    )

    Popup(
        alignment = alignment,
        offset = IntOffset(0, yOffsetPx),
        onDismissRequest = {
            // Guard against the long-press finger UP event dismissing the popup right as it opens
            if (android.os.SystemClock.uptimeMillis() - openedAtMs >= 260L) {
                onDismissRequest()
            }
        },
        properties = PopupProperties(focusable = true)
    ) {
        val rimBrush = Brush.verticalGradient(
            colors = if (darkTheme) listOf(Color(0x42FFFFFF), Color(0x1AFFFFFF))
            else listOf(Color(0xFFFFFFFF), Color(0x1E000000))
        )
        val glassBrush = Brush.verticalGradient(
            colors = if (darkTheme) listOf(Color(0xF52C2C31), Color(0xF01E1E22))
            else listOf(Color(0xFCFFFFFF), Color(0xF7F5F5FA))
        )
        Box(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .graphicsLayer {
                    val s = 0.94f + 0.06f * anim
                    scaleX = s
                    scaleY = s
                    alpha = anim.coerceIn(0f, 1f)
                }
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = minWidth, max = 252.dp)
                    .shadow(18.dp, shape, ambientColor = Color(0x28000000), spotColor = Color(0x38000000))
                    .clip(shape)
                    .background(glassBrush)
                    .border(width = 0.85.dp, brush = rimBrush, shape = shape)
                    .padding(vertical = 6.dp),
                content = content
            )
        }
    }
}

@Composable
fun AppleMenuItem(
    text: String,
    onClick: () -> Unit,
    darkTheme: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    checked: Boolean = false,
    reserveCheckSlot: Boolean = false,
    textColor: Color? = null,
    fontWeight: FontWeight = FontWeight.Normal
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val defaultText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val bg = if (pressed) PreviewColors.AppleBlue.copy(alpha = 0.14f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                leadingIcon()
            }
            Spacer(Modifier.width(9.dp))
        } else if (reserveCheckSlot || checked) {
            Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                if (checked) {
                    Canvas(modifier = Modifier.size(13.dp)) {
                        val p = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.15f, size.height * 0.54f)
                            lineTo(size.width * 0.40f, size.height * 0.78f)
                            lineTo(size.width * 0.86f, size.height * 0.24f)
                        }
                        drawPath(
                            path = p,
                            color = PreviewColors.AppleBlue,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
        }
        AppleText(
            text = text,
            color = textColor ?: defaultText,
            fontSize = 13.5.sp,
            fontWeight = if (checked) FontWeight.SemiBold else fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Pure Foundation macOS / iPadOS Liquid Glass Input Field (replaces Material OutlinedTextField).
 */
@Composable
fun AppleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    darkTheme: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    autoFocus: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(11.dp)
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val secondaryText = if (darkTheme) PreviewColors.TextSecondaryDark else PreviewColors.TextSecondaryLight
    val focusRequester = remember { FocusRequester() }
    if (autoFocus) {
        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (darkTheme) Color(0x55121214) else Color(0x88E9E9EF))
            .border(0.75.dp, if (darkTheme) Color(0x33FFFFFF) else Color(0x1C000000), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        if (value.isEmpty()) {
            AppleText(placeholder, color = secondaryText, fontSize = 14.sp)
        }
        val appleFamily = rememberAppleFontFamily(FontWeight.Normal)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            textStyle = TextStyle(color = primaryText, fontSize = 14.sp, fontFamily = appleFamily),
            cursorBrush = SolidColor(PreviewColors.AppleBlue),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (autoFocus) Modifier.focusRequester(focusRequester) else Modifier)
        )
    }
}

/**
 * Authentic macOS 27 / iPadOS 26 Liquid Glass Capsule Action Button with tactile press spring.
 */
@Composable
fun AppleActionButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    destructive: Boolean = false,
    darkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = PreviewMotion.tactileSpring(),
        label = "actionBtnScale"
    )
    val bgBrush = when {
        primary -> Brush.verticalGradient(listOf(Color(0xFF1A8CFF), PreviewColors.AppleBlue))
        destructive -> Brush.verticalGradient(listOf(Color(0x2AE53935), Color(0x1CE53935)))
        darkTheme -> Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x1CFFFFFF)))
        else -> Brush.verticalGradient(listOf(Color(0xCCFFFFFF), Color(0xA6ECECF0)))
    }
    val borderBrush = when {
        primary -> Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x00FFFFFF)))
        darkTheme -> Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x16FFFFFF)))
        else -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x20000000)))
    }
    val fg = when {
        primary -> Color.White
        destructive -> Color(0xFFE53935)
        darkTheme -> PreviewColors.TextPrimaryDark
        else -> PreviewColors.TextPrimaryLight
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (primary) Modifier.shadow(6.dp, CircleShape, ambientColor = Color(0x40007AFF), spotColor = Color(0x55007AFF))
                else Modifier.shadow(2.dp, CircleShape, ambientColor = Color(0x16000000), spotColor = Color(0x20000000))
            )
            .clip(CircleShape)
            .background(bgBrush)
            .border(0.75.dp, borderBrush, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 8.5.dp),
        contentAlignment = Alignment.Center
    ) {
        AppleText(text = text, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Native Liquid Glass Modal Dialog:
 * - When composed inside a [LiquidGlassHost] overlay, renders with REAL live AGSL RuntimeShader
 *   refraction + GPU backdrop blur over the underlying PDF/Library content!
 * - When composed standalone outside a host, falls back to a crisp high-opacity frosted Apple Dialog.
 */
@Composable
fun AppleModalDialog(
    title: String,
    darkTheme: Boolean = false,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    val hasLiveBackdrop = LocalLiquidGlassBackdrop.current != null

    val cardBody: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(22.dp)) {
            AppleText(title, color = primaryText, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            content()
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions()
            }
        }
    }

    if (hasLiveBackdrop) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }
        val anim by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = PreviewMotion.appleSpring(),
            label = "modalInHost"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f * anim))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassPanel(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .widthIn(min = 310.dp, max = 400.dp)
                        .graphicsLayer {
                            val s = 0.94f + 0.06f * anim
                            scaleX = s
                            scaleY = s
                            alpha = anim.coerceIn(0f, 1f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    darkTheme = darkTheme,
                    cornerRadius = 22.dp
                ) {
                    cardBody()
                }
            }
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            val shape = RoundedCornerShape(22.dp)
            val bg = if (darkTheme) Brush.verticalGradient(listOf(Color(0xF52A2A2E), Color(0xF01E1E22)))
            else Brush.verticalGradient(listOf(Color(0xFAFFFFFF), Color(0xF5F4F4F8)))
            val rim = if (darkTheme) Brush.verticalGradient(listOf(Color(0x55FFFFFF), Color(0x20FFFFFF)))
            else Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x22000000)))
            Box(
                modifier = Modifier
                    .widthIn(min = 310.dp, max = 400.dp)
                    .shadow(20.dp, shape, ambientColor = Color(0x2E000000), spotColor = Color(0x3D000000))
                    .clip(shape)
                    .background(bg)
                    .border(0.85.dp, rim, shape)
            ) {
                cardBody()
            }
        }
    }
}

/**
 * Authentic macOS 27 / iPadOS 26 Floating Liquid Glass Popover Panel anchored cleanly near the toolbar:
 * - Zero heavy dark modal scrim (pure translucent outside-tap dismiss like macOS NSPopover / Inspector)
 * - Real live AGSL LiquidGlassPanel refraction + crisp directional spring scale from the anchor edge
 */
@Composable
fun AppleGlassPopoverPanel(
    title: String,
    darkTheme: Boolean = false,
    alignment: Alignment = Alignment.TopEnd,
    topMargin: Dp = 58.dp,
    horizontalMargin: Dp = 14.dp,
    minWidth: Dp = 292.dp,
    maxWidth: Dp = 348.dp,
    onDismiss: () -> Unit,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val primaryText = if (darkTheme) PreviewColors.TextPrimaryDark else PreviewColors.TextPrimaryLight
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val anim by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = PreviewMotion.appleSpring(),
        label = "glassPopoverAnim"
    )
    val pivotX = when (alignment) {
        Alignment.TopEnd, Alignment.CenterEnd, Alignment.BottomEnd -> 0.92f
        Alignment.TopStart, Alignment.CenterStart, Alignment.BottomStart -> 0.08f
        else -> 0.5f
    }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val effectiveTopMargin by animateDpAsState(
        targetValue = if (isImeVisible) topMargin.coerceAtMost(12.dp) else topMargin,
        animationSpec = PreviewMotion.appleSpring(),
        label = "glassPopoverImeTopMargin"
    )
    val effectiveBottomMargin by animateDpAsState(
        targetValue = if (isImeVisible) 10.dp else 16.dp,
        animationSpec = PreviewMotion.appleSpring(),
        label = "glassPopoverImeBottomMargin"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            contentAlignment = alignment
        ) {
            LiquidGlassPanel(
                modifier = Modifier
                    .padding(
                        top = effectiveTopMargin,
                        start = horizontalMargin,
                        end = horizontalMargin,
                        bottom = effectiveBottomMargin
                    )
                    .widthIn(min = minWidth, max = maxWidth)
                    .graphicsLayer {
                        val s = 0.92f + 0.08f * anim
                        scaleX = s
                        scaleY = s
                        alpha = anim.coerceIn(0f, 1f)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(pivotX, 0.05f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                darkTheme = darkTheme,
                cornerRadius = 20.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    AppleText(
                        text = title,
                        color = primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                    Spacer(Modifier.height(11.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        content = content
                    )
                    if (actions != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            actions()
                        }
                    }
                }
            }
        }
    }
}
