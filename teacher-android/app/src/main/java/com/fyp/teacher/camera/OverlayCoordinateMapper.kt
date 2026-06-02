package com.fyp.teacher.camera

import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/**
 * Maps ML Kit face bounds (bitmap / analysis buffer space) onto [PreviewView] with FILL_CENTER.
 * Without rotation + letterbox math, boxes appear shifted (often downward) in portrait.
 */
object OverlayCoordinateMapper {

    fun mapBoundingBoxToView(
        box: Rect,
        imageWidth: Int,
        imageHeight: Int,
        rotationDegrees: Int,
        viewWidth: Float,
        viewHeight: Float,
    ): RectF {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0f || viewHeight <= 0f) {
            return RectF()
        }
        val corners = floatArrayOf(
            box.left.toFloat(), box.top.toFloat(),
            box.right.toFloat(), box.top.toFloat(),
            box.right.toFloat(), box.bottom.toFloat(),
            box.left.toFloat(), box.bottom.toFloat(),
        )
        // Inverse of sensor rotation: buffer coords → upright preview coords.
        val rotate = Matrix()
        rotate.postRotate(
            -rotationDegrees.toFloat(),
            imageWidth / 2f,
            imageHeight / 2f,
        )
        rotate.mapPoints(corners)

        var minX = corners[0]
        var maxX = corners[0]
        var minY = corners[1]
        var maxY = corners[1]
        for (i in 2 until corners.size step 2) {
            minX = min(minX, corners[i])
            maxX = max(maxX, corners[i])
            minY = min(minY, corners[i + 1])
            maxY = max(maxY, corners[i + 1])
        }

        val (uprightW, uprightH) = dimensionsAfterRotation(imageWidth, imageHeight, rotationDegrees)
        val scale = max(viewWidth / uprightW, viewHeight / uprightH)
        val dx = (viewWidth - uprightW * scale) / 2f
        val dy = (viewHeight - uprightH * scale) / 2f

        return RectF(
            minX * scale + dx,
            minY * scale + dy,
            maxX * scale + dx,
            maxY * scale + dy,
        )
    }
}
