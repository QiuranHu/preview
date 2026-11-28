package com.apple.preview.liquidglass

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.util.concurrent.ConcurrentHashMap

/**
 * Authentic macOS 27 typography engine:
 * Primary Latin/Digits: Apple San Francisco Pro (SFNS.ttf variable font with exact wght variation).
 * CJK Fallback: Apple PingFang SC (Regular & Semibold extracted cleanly from macOS PingFang.ttc).
 */
object AppleTypography {
    private val cache = ConcurrentHashMap<Int, FontFamily>()

    fun fontFamilyFor(context: Context, weight: FontWeight): FontFamily {
        val bucket = when {
            weight >= FontWeight.Bold -> 700
            weight >= FontWeight.SemiBold -> 600
            weight >= FontWeight.Medium -> 500
            else -> 400
        }
        return cache.getOrPut(bucket) {
            buildAppleFontFamily(context.applicationContext, bucket)
        }
    }

    private fun buildAppleFontFamily(context: Context, weightBucket: Int): FontFamily {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val res = context.resources
                val sfFont = PlatformFont.Builder(res, R.font.sf_pro)
                    .setWeight(weightBucket)
                    .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                    .setFontVariationSettings("'wght' $weightBucket")
                    .build()
                val sfFamily = PlatformFontFamily.Builder(sfFont).build()

                val cjkRes = if (weightBucket >= 600) {
                    R.font.pingfang_sc_semibold
                } else {
                    R.font.pingfang_sc_regular
                }
                val pfFont = PlatformFont.Builder(res, cjkRes)
                    .setWeight(if (weightBucket >= 600) 600 else 400)
                    .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                    .build()
                val pfFamily = PlatformFontFamily.Builder(pfFont).build()

                val compositeTypeface = Typeface.CustomFallbackBuilder(sfFamily)
                    .addCustomFallback(pfFamily)
                    .setSystemFallback("sans-serif")
                    .build()
                FontFamily(compositeTypeface)
            }.getOrElse {
                FontFamily(Font(R.font.sf_pro, FontWeight(weightBucket)))
            }
        }
        return FontFamily(Font(R.font.sf_pro, FontWeight(weightBucket)))
    }
}

@Composable
fun rememberAppleFontFamily(weight: FontWeight = FontWeight.Normal): FontFamily {
    val ctx = LocalContext.current
    return remember(weight) { AppleTypography.fontFamilyFor(ctx, weight) }
}
