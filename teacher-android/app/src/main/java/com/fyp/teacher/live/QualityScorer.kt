package com.fyp.teacher.live

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

object QualityScorer {
    /**
     * Higher is better: area proxy + Laplacian variance on a tiny grayscale copy.
     */
    fun scoreCrop(crop: Bitmap): Float {
        val area = (crop.width * crop.height).toFloat().coerceAtLeast(1f)
        val side = max(1, min(64, min(crop.width, crop.height)))
        val scaled = Bitmap.createScaledBitmap(crop, side, side, true)
        val gray = IntArray(side * side)
        for (y in 0 until side) {
            for (x in 0 until side) {
                val c = scaled.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                gray[y * side + x] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            }
        }
        if (scaled != crop && !scaled.isRecycled) scaled.recycle()
        val lapVar = laplacianVariance(gray, side, side).toFloat()
        return lapVar * 0.01f + area * 0.0001f
    }

    private fun laplacianVariance(gray: IntArray, width: Int, height: Int): Double {
        if (width < 3 || height < 3) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val idx = y * width + x
                val c = gray[idx]
                val l = (-4 * c +
                    gray[idx - 1] + gray[idx + 1] +
                    gray[idx - width] + gray[idx + width]).toDouble()
                sum += l
                sumSq += l * l
                n++
            }
        }
        if (n == 0) return 0.0
        val mean = sum / n
        return (sumSq / n) - mean * mean
    }
}
