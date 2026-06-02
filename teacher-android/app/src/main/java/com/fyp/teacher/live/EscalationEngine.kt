package com.fyp.teacher.live

/**
 * Token-bucket style escalation: consecutive weak frames trigger a capped number of full-frame uploads.
 */
class EscalationEngine(
    private val maxEscalationsPerSession: Int = 8,
    private val consecutiveSmallThreshold: Int = 5,
    private val smallFaceAreaRatio: Float = 0.006f,
) {
    private var consecutiveSmall = 0
    private var escalationsUsed = 0

    fun observeFrame(largestFaceAreaRatio: Float) {
        if (largestFaceAreaRatio < smallFaceAreaRatio) {
            consecutiveSmall++
        } else {
            consecutiveSmall = 0
        }
    }

    fun shouldEscalate(): Boolean {
        if (escalationsUsed >= maxEscalationsPerSession) return false
        return consecutiveSmall >= consecutiveSmallThreshold
    }

    fun consumeEscalation() {
        if (escalationsUsed < maxEscalationsPerSession) escalationsUsed++
        consecutiveSmall = 0
    }

    fun onUnknownBurst(count: Int) {
        if (count >= 8) consecutiveSmall = consecutiveSmallThreshold
    }
}
