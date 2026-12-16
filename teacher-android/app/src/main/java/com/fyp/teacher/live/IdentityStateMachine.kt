package com.fyp.teacher.live

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

private data class MutableTrackState(
    var lastSeenMs: Long = 0L,
    var lockedRoll: String? = null,
    val presentHits: MutableMap<String, Int> = mutableMapOf(),
    var unknownStreak: Int = 0,
)

/**
 * Per ML Kit tracking id: lock identity after repeated confident [present] updates for one roll.
 */
class IdentityStateMachine(
    /** Align with server multi-hit confirm (2 good-quality, up to 5 low-quality). */
    private val hitsToLock: Int = 5,
) {
    private val tracks = ConcurrentHashMap<Int, MutableTrackState>()

    fun onLiveResult(json: JSONObject, nowMs: Long = System.currentTimeMillis()) {
        val updates = json.optJSONArray("track_updates") ?: return
        applyTrackUpdates(updates, nowMs)
    }

    fun applyTrackUpdates(updates: JSONArray, nowMs: Long) {
        for (i in 0 until updates.length()) {
            val u = updates.optJSONObject(i) ?: continue
            val tid = u.optInt("track_id", -1)
            if (tid < 0) continue
            val st = tracks.getOrPut(tid) { MutableTrackState() }
            st.lastSeenMs = nowMs
            when (u.optString("status")) {
                "present" -> {
                    st.unknownStreak = 0
                    val roll = u.optString("roll_no", "")
                    if (roll.isNotEmpty()) {
                        val c = (st.presentHits[roll] ?: 0) + 1
                        st.presentHits[roll] = c
                        val conf = u.optDouble("confidence", 0.0)
                        if (st.lockedRoll == null && c >= hitsToLock && conf >= 0.55) {
                            st.lockedRoll = roll
                        }
                    }
                }
                "unknown" -> {
                    st.unknownStreak++
                    if (st.unknownStreak >= 6) {
                        st.lockedRoll = null
                        st.presentHits.clear()
                    }
                }
            }
        }
    }

    fun isLocked(trackId: Int): Boolean = tracks[trackId]?.lockedRoll != null

    fun markSeen(trackId: Int, nowMs: Long = System.currentTimeMillis()) {
        tracks.getOrPut(trackId) { MutableTrackState() }.lastSeenMs = nowMs
    }

    /** Remove tracks not seen recently (face left frame). */
    fun sweepStale(currentTrackIds: Set<Int>, nowMs: Long, ttlMs: Long = 2500L) {
        val iter = tracks.entries.iterator()
        while (iter.hasNext()) {
            val (id, st) = iter.next()
            if (id in currentTrackIds) continue
            if (nowMs - st.lastSeenMs > ttlMs) {
                iter.remove()
            }
        }
    }

    fun clearRescan() {
        tracks.clear()
    }
}
