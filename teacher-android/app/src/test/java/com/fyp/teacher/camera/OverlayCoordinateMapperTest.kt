package com.fyp.teacher.camera

import android.graphics.Rect
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayCoordinateMapperTest {
    @Test
    fun portraitRotation_mapsBoxIntoView() {
        // Landscape buffer 640x480, portrait display 90° → upright 480x640
        val box = Rect(200, 100, 300, 220)
        val mapped = OverlayCoordinateMapper.mapBoundingBoxToView(
            box = box,
            imageWidth = 640,
            imageHeight = 480,
            rotationDegrees = 90,
            viewWidth = 360f,
            viewHeight = 640f,
        )
        assertTrue(mapped.top >= 0f)
        assertTrue(mapped.left >= 0f)
        assertTrue(mapped.bottom <= 640f)
        assertTrue(mapped.right <= 360f)
        assertTrue(mapped.height() > 10f)
    }
}
