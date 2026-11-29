package com.apple.preview.liquidglass

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reads the device's physical bottom display rounded-corner radius on Android 12+ (API 31+)
 * and returns a comfortable safe inset so corner-anchored controls (sidebar '+' button,
 * bottom Settings anchor, bottom cards) never get clipped by large hardware screen radii.
 */
@Composable
fun rememberBottomCornerSafeInset(minFallback: Dp = 8.dp): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val insets = view.rootWindowInsets
        val bl = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
        val br = insets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
        val maxPx = maxOf(bl, br)
        if (maxPx > 0) {
            // ~0.62 * R clears the diagonal arc cleanly without excessive wasted whitespace
            val safeDp = with(density) { (maxPx * 0.62f).toDp() }
            return maxOf(safeDp, minFallback)
        }
    }
    return minFallback
}
