package com.fyp.teacher.camera

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RotationInstrumentedTest {
    @Test
    fun dimensionsAfterRotation_matchesUnitExpectations() {
        assertEquals(480 to 640, dimensionsAfterRotation(640, 480, 90))
        assertEquals(640 to 480, dimensionsAfterRotation(640, 480, 0))
    }
}
