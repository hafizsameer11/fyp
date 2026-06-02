package com.fyp.teacher.camera

/** Bitmap / analysis dimensions after sensor rotation (90/270 swap axes). */
fun dimensionsAfterRotation(width: Int, height: Int, rotationDegrees: Int): Pair<Int, Int> {
    val r = ((rotationDegrees % 360) + 360) % 360
    return if (r == 90 || r == 270) height to width else width to height
}
