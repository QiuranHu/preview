package com.apple.preview.android.viewer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight verification helper for SketchShapeRecognizer geometry.
 */
object SketchShapeVerifier {
    fun verifyAll(): Boolean {
        // 1. Straight line
        val linePts = (0..12).map { i -> (0.1f + i * 0.05f) to (0.2f + i * 0.02f) }
        val lineOk = SketchShapeRecognizer.recognize(linePts) is SketchShapeRecognizer.Recognized.Line

        // 2. Circle
        val circlePts = (0..24).map { i ->
            val a = (2.0 * PI * i / 24.0)
            (0.5f + 0.15f * cos(a).toFloat()) to (0.5f + 0.15f * sin(a).toFloat())
        }
        val circleOk = SketchShapeRecognizer.recognize(circlePts) is SketchShapeRecognizer.Recognized.Oval

        // 3. Rectangle
        val rectPts = buildList {
            for (i in 0..5) add((0.2f + i * 0.08f) to 0.2f)
            for (i in 1..5) add(0.6f to (0.2f + i * 0.08f))
            for (i in 1..5) add((0.6f - i * 0.08f) to 0.6f)
            for (i in 1..5) add(0.2f to (0.6f - i * 0.08f))
        }
        val rectOk = SketchShapeRecognizer.recognize(rectPts) is SketchShapeRecognizer.Recognized.Rect

        return lineOk && circleOk && rectOk
    }
}
