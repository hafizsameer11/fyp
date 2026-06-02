package com.fyp.teacher.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class RotationMathTest {
    @Test
    fun dimensionsAfterRotation_0_and_180() {
        assertEquals(640 to 480, dimensionsAfterRotation(640, 480, 0))
        assertEquals(640 to 480, dimensionsAfterRotation(640, 480, 180))
        assertEquals(640 to 480, dimensionsAfterRotation(640, 480, -180))
    }

    @Test
    fun dimensionsAfterRotation_90_and_270() {
        assertEquals(480 to 640, dimensionsAfterRotation(640, 480, 90))
        assertEquals(480 to 640, dimensionsAfterRotation(640, 480, 270))
        assertEquals(480 to 640, dimensionsAfterRotation(640, 480, -90))
    }
}
