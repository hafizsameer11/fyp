package com.fyp.teacher.live

import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

data class CropSample(
    val quality: Float,
    val jpeg: ByteArray,
    val boxInFull: RectJson,
    val ts: Long,
)

/**
 * Per tracking id: ring buffer of recent crop candidates; pick best quality for upload.
 */
class PerTrackRingBuffer(private val maxPerTrack: Int = 6) {
    private val buffers = ConcurrentHashMap<Int, ArrayDeque<CropSample>>()

    fun offer(trackId: Int, sample: CropSample) {
        val q = buffers.getOrPut(trackId) { ArrayDeque(maxPerTrack + 1) }
        synchronized(q) {
            while (q.size >= maxPerTrack) q.removeFirst()
            q.addLast(sample)
        }
    }

    fun drainBest(trackId: Int): CropSample? {
        val q = buffers[trackId] ?: return null
        synchronized(q) {
            if (q.isEmpty()) return null
            var best = q.first()
            for (s in q) {
                if (s.quality > best.quality) best = s
            }
            q.clear()
            return best
        }
    }

    fun peekBestQuality(trackId: Int): Float? {
        val q = buffers[trackId] ?: return null
        synchronized(q) {
            if (q.isEmpty()) return null
            return q.maxOf { it.quality }
        }
    }

    fun clearTrack(trackId: Int) {
        buffers.remove(trackId)
    }

    fun clearAll() {
        buffers.clear()
    }
}
