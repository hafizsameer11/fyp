package com.fyp.teacher.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.camera.core.ImageProxy

/** RGBA_8888 ImageAnalysis plane → ARGB Bitmap (handles row padding). */
fun rgbaImageProxyToBitmap(image: ImageProxy): Bitmap {
    val plane = image.planes[0]
    val buffer = plane.buffer
    buffer.rewind()
    val pixelStride = plane.pixelStride
    val rowStride = plane.rowStride
    val width = image.width
    val height = image.height
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(width)
    val rowBytes = ByteArray(rowStride.coerceAtLeast(pixelStride * width))
    for (row in 0 until height) {
        val rowStart = row * rowStride
        val rowLen = pixelStride * width
        buffer.position(rowStart)
        buffer.get(rowBytes, 0, rowLen)
        var out = 0
        var pos = 0
        while (pos < rowLen) {
            val r = rowBytes[pos].toInt() and 0xFF
            val g = rowBytes[pos + 1].toInt() and 0xFF
            val b = rowBytes[pos + 2].toInt() and 0xFF
            val a = rowBytes[pos + 3].toInt() and 0xFF
            pixels[out++] = (a shl 24) or (r shl 16) or (g shl 8) or b
            pos += pixelStride
        }
        bmp.setPixels(pixels, 0, width, 0, row, 1)
    }
    return bmp
}

fun cropBitmap(src: Bitmap, rect: Rect): Bitmap {
    val r = Rect(
        rect.left.coerceIn(0, src.width - 1),
        rect.top.coerceIn(0, src.height - 1),
        rect.right.coerceIn(1, src.width),
        rect.bottom.coerceIn(1, src.height),
    )
    if (r.width() <= 0 || r.height() <= 0) return src
    return Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())
}

fun bitmapToJpegBytes(bmp: Bitmap, quality: Int, maxBytes: Int): ByteArray {
    var q = quality
    var bytes: ByteArray
    do {
        val baos = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, q, baos)
        bytes = baos.toByteArray()
        q -= 7
    } while (bytes.size > maxBytes && q > 35)
    return bytes
}

/**
 * Map a face box from analysis bitmap coordinates into the view used for overlay.
 */
fun mapAnalysisBoxToView(
    boxLeft: Float,
    boxTop: Float,
    boxRight: Float,
    boxBottom: Float,
    imageW: Int,
    imageH: Int,
    viewW: Int,
    viewH: Int,
    rotationDegrees: Int,
    mirror: Boolean,
): Rect {
    val w = imageW.toFloat()
    val h = imageH.toFloat()
    val l = boxLeft.coerceIn(0f, w)
    val t = boxTop.coerceIn(0f, h)
    val r = boxRight.coerceIn(0f, w)
    val b = boxBottom.coerceIn(0f, h)
    val matrix = Matrix()
    matrix.postTranslate(-w / 2f, -h / 2f)
    matrix.postRotate(-rotationDegrees.toFloat())
    if (mirror) matrix.postScale(-1f, 1f)
    matrix.postTranslate(viewW / 2f, viewH / 2f)
    val pts = floatArrayOf(l, t, r, b)
    matrix.mapPoints(pts)
    val x1 = pts[0].coerceAtMost(pts[2])
    val x2 = pts[0].coerceAtLeast(pts[2])
    val y1 = pts[1].coerceAtMost(pts[3])
    val y2 = pts[1].coerceAtLeast(pts[3])
    return Rect(
        x1.toInt().coerceIn(0, viewW),
        y1.toInt().coerceIn(0, viewH),
        x2.toInt().coerceIn(0, viewW),
        y2.toInt().coerceIn(0, viewH),
    )
}
