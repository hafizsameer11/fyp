package com.fyp.teacher.util

/** Client-side caps before base64 (align with server LIVE_ESCALATE_MAX_MB). */
object PayloadLimits {
    const val MAX_CROP_JPEG_BYTES = 400_000
    const val MAX_ESCALATE_JPEG_BYTES = 2_800_000
    const val MIN_FACE_DIM_PX = 40
}
