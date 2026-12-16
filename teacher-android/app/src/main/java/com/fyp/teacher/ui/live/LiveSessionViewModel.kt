package com.fyp.teacher.ui.live

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.BuildConfig
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.camera.TrackedFaceFrame
import com.fyp.teacher.camera.cropBitmap
import com.fyp.teacher.camera.bitmapToJpegBytes
import com.fyp.teacher.live.CropSample
import com.fyp.teacher.live.EscalationEngine
import com.fyp.teacher.live.IdentityStateMachine
import com.fyp.teacher.live.LiveAttendanceSocket
import com.fyp.teacher.live.LiveServerEvent
import com.fyp.teacher.live.PerTrackRingBuffer
import com.fyp.teacher.live.QualityScorer
import com.fyp.teacher.live.RectJson
import com.fyp.teacher.util.AppLog
import com.fyp.teacher.util.PayloadLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

data class TrackLabel(
    val status: String,
    val name: String?,
    val rollNo: String?,
    val confidence: Double,
    val reason: String? = null,
)

data class OverlayFace(
    val trackId: Int,
    /** Bitmap-space box (for fallback mapping). */
    val box: Rect,
    /** Preview/view-space box from CameraX transform when available. */
    val boxInView: RectF? = null,
)

data class LiveUiState(
    val faces: List<OverlayFace> = emptyList(),
    val trackLabels: Map<Int, TrackLabel> = emptyMap(),
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val rotationDegrees: Int = 0,
    val hint: String = "",
    val presentLines: List<String> = emptyList(),
    val presentCount: Int = 0,
    val unknownCount: Int = 0,
    val cropsSent: Int = 0,
    val resultsReceived: Int = 0,
    val sessionJoined: Boolean = false,
    val connectionStatus: String = "Starting…",
)

class LiveSessionViewModel(
    application: Application,
    private val sessionId: Long,
) : AndroidViewModel(application) {

    companion object {
        fun factory(app: Application, sessionId: Long): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(LiveSessionViewModel::class.java)) {
                        return LiveSessionViewModel(app, sessionId) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class")
                }
            }
    }


    private val container = (application as TeacherApp).container
    private val buffer = PerTrackRingBuffer()
    private val identity = IdentityStateMachine()
    private val escalation = EscalationEngine()
    private var socket: LiveAttendanceSocket? = null
    private val lastClientCropMs = HashMap<Int, Long>()
    private val cropEmbedMinGapMs = BuildConfig.LIVE_CROP_EMBED_MIN_GAP_MS
    private var unknownBurstCount = 0
    private var started = false

    private val _ui = MutableStateFlow(LiveUiState())
    val ui = _ui.asStateFlow()

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            val token = container.tokenStore.token.first() ?: run {
                _ui.update { it.copy(hint = "Not logged in") }
                started = false
                return@launch
            }
            val auth = "Bearer $token"
            try {
                val st = container.api.startLive(auth, sessionId)
                if (!st.isSuccessful) {
                    _ui.update { it.copy(hint = "start live failed: ${st.code()}") }
                    started = false
                    return@launch
                }
            } catch (e: Exception) {
                AppLog.e("startLive", e)
                _ui.update { it.copy(hint = e.message ?: "start live error") }
                started = false
                return@launch
            }

            _ui.update {
                LiveUiState(connectionStatus = "Connecting…")
            }
            val s = LiveAttendanceSocket(token, sessionId)
            socket = s
            s.connect()
            launch {
                kotlinx.coroutines.delay(3500)
                if (started && !_ui.value.sessionJoined) {
                    AppLog.e("live: join_session retry")
                    socket?.sendJoinSession()
                    _ui.update { it.copy(hint = "Retrying session join…") }
                }
            }
            launch {
                s.serverEvents.collect { ev ->
                    when (ev) {
                        is LiveServerEvent.Connected -> {
                            _ui.update { it.copy(connectionStatus = "WebSocket open") }
                        }
                        is LiveServerEvent.LiveResult -> {
                            identity.onLiveResult(ev.json)
                            applyTrackUpdates(ev.json)
                            updatePresentLines(ev.json)
                            _ui.update {
                                it.copy(
                                    connectionStatus = "Live",
                                    hint = "",
                                    resultsReceived = it.resultsReceived + 1,
                                )
                            }
                        }
                        is LiveServerEvent.RawJson -> {
                            when (ev.json.optString("type")) {
                                "auth_ok" -> {
                                    _ui.update { it.copy(connectionStatus = "Authenticated") }
                                    socket?.sendJoinSession()
                                }
                                "joined_session" -> _ui.update {
                                    it.copy(connectionStatus = "Live", sessionJoined = true, hint = "")
                                }
                                "crop_embed_accepted" -> _ui.update {
                                    it.copy(
                                        cropsSent = it.cropsSent + 1,
                                        hint = "Matching on server (${it.cropsSent + 1} sent)…",
                                    )
                                }
                                "crop_embed_skipped" -> {
                                    val reason = ev.json.optString("reason", "")
                                    if (reason == "crop_embed_rate_limited") {
                                        _ui.update { it.copy(hint = "Waiting for next match (rate limit)…") }
                                    }
                                }
                                "error" -> {
                                    val err = ev.json.optString("error", "server error")
                                    _ui.update {
                                        it.copy(
                                            connectionStatus = "Error",
                                            hint = when (err) {
                                                "unauthorized" -> "Could not join session — reconnect live"
                                                else -> err
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        is LiveServerEvent.Error -> _ui.update {
                            it.copy(connectionStatus = "Error", hint = ev.message)
                        }
                        is LiveServerEvent.Closed -> {
                            _ui.update { it.copy(connectionStatus = "Disconnected") }
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        viewModelScope.launch {
            val token = container.tokenStore.token.first() ?: return@launch
            val auth = "Bearer $token"
            try {
                container.api.stopLive(auth, sessionId)
            } catch (e: Exception) {
                AppLog.e("stopLive", e)
            }
            try {
                socket?.sendStopLive()
            } catch (_: Exception) { }
            socket?.close()
            socket = null
            buffer.clearAll()
            identity.clearRescan()
            _ui.update { LiveUiState() }
        }
    }

    fun onCameraFrame(frame: TrackedFaceFrame) {
        if (!started) {
            frame.bitmap.recycle()
            return
        }
        val sock = socket
        if (sock == null || !_ui.value.sessionJoined) {
            frame.bitmap.recycle()
            return
        }
        val bmp = frame.bitmap
        val nowMono = android.os.SystemClock.elapsedRealtime()
        try {
            val faces = frame.faces
            val viewByTrack = frame.viewMappedFaces.associateBy { it.trackId }
            val overlays = faces.mapNotNull { f ->
                val tid = f.trackingId ?: return@mapNotNull null
                if (tid < 0) return@mapNotNull null
                OverlayFace(
                    trackId = tid,
                    box = Rect(f.boundingBox),
                    boxInView = viewByTrack[tid]?.boxInView,
                )
            }
            _ui.update { state ->
                state.copy(
                    faces = overlays,
                    imageWidth = frame.imageWidth,
                    imageHeight = frame.imageHeight,
                    rotationDegrees = frame.rotationDegrees,
                )
            }
            val activeIds = faces.mapNotNull { f -> f.trackingId?.takeIf { it >= 0 } }.toSet()

            identity.sweepStale(activeIds, System.currentTimeMillis())

            val fullArea = (bmp.width * bmp.height).toFloat().coerceAtLeast(1f)
            var largest = 0f
            for (f in faces) {
                val b = f.boundingBox
                largest = max(largest, (b.width() * b.height()) / fullArea)
            }
            escalation.observeFrame(largest)

            if (escalation.shouldEscalate()) {
                val related = faces.mapNotNull { it.trackingId }.filter { it >= 0 }
                sendEscalate(sock, bmp, related)
                escalation.consumeEscalation()
            }

            for (face in faces) {
                val tid = face.trackingId ?: continue
                if (tid < 0) continue
                identity.markSeen(tid)
                if (identity.isLocked(tid)) continue
                val box = face.boundingBox
                if (box.width() < PayloadLimits.MIN_FACE_DIM_PX || box.height() < PayloadLimits.MIN_FACE_DIM_PX) {
                    continue
                }
                val padded = padRect(box, 0.18f, bmp.width, bmp.height)
                val crop = cropBitmap(bmp, padded)
                val q = QualityScorer.scoreCrop(crop)
                val jpeg = bitmapToJpegBytes(crop, 88, PayloadLimits.MAX_CROP_JPEG_BYTES)
                crop.recycle()
                buffer.offer(
                    tid,
                    CropSample(
                        quality = q,
                        jpeg = jpeg,
                        boxInFull = RectJson(padded.left, padded.top, padded.width(), padded.height()),
                        ts = nowMono,
                    ),
                )
            }

            for (face in faces) {
                val tid = face.trackingId ?: continue
                if (tid < 0) continue
                if (identity.isLocked(tid)) continue
                if (nowMono - (lastClientCropMs[tid] ?: 0L) < cropEmbedMinGapMs) continue
                val best = buffer.drainBest(tid) ?: continue
                if (best.jpeg.size > PayloadLimits.MAX_CROP_JPEG_BYTES) continue
                val b64 = Base64.encodeToString(best.jpeg, Base64.NO_WRAP)
                lastClientCropMs[tid] = nowMono
                try {
                    sock.sendCropEmbed(
                        tid,
                        b64,
                        best.boxInFull.w,
                        best.boxInFull.h,
                        bmp.width,
                        bmp.height,
                        best.boxInFull,
                    )
                } catch (e: Exception) {
                    AppLog.e("crop_embed", e)
                }
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun sendEscalate(sock: LiveAttendanceSocket, fullBmp: Bitmap, related: List<Int>) {
        val maxEdge = 1280
        val scale = min(1f, maxEdge / max(fullBmp.width, fullBmp.height).toFloat())
        val w = (fullBmp.width * scale).toInt().coerceAtLeast(1)
        val h = (fullBmp.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(fullBmp, w, h, true)
        val jpeg = bitmapToJpegBytes(scaled, 82, PayloadLimits.MAX_ESCALATE_JPEG_BYTES)
        scaled.recycle()
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        try {
            sock.sendEscalateFull(b64, w, h, "client_weak_face", related)
        } catch (e: Exception) {
            AppLog.e("escalate", e)
        }
    }

    private fun applyTrackUpdates(json: org.json.JSONObject) {
        val updates = json.optJSONArray("track_updates") ?: return
        var unknownThisBatch = 0
        for (i in 0 until updates.length()) {
            val u = updates.optJSONObject(i) ?: continue
            if (u.optString("status") == "unknown") unknownThisBatch++
        }
        if (unknownThisBatch > 0) {
            unknownBurstCount += unknownThisBatch
            escalation.onUnknownBurst(unknownBurstCount)
            if (unknownBurstCount >= 16) unknownBurstCount = 0
        } else {
            unknownBurstCount = 0
        }
        _ui.update { state ->
            val next = state.trackLabels.toMutableMap()
            for (i in 0 until updates.length()) {
                val u = updates.optJSONObject(i) ?: continue
                val tid = u.optInt("track_id", -1)
                if (tid < 0) continue
                val status = u.optString("status", "")
                if (status != "present" && status != "unknown") continue
                next[tid] = TrackLabel(
                    status = status,
                    name = u.optString("name").takeIf { it.isNotEmpty() },
                    rollNo = u.optString("roll_no").takeIf { it.isNotEmpty() },
                    confidence = u.optDouble("confidence", 0.0),
                    reason = u.optString("reason").takeIf { it.isNotEmpty() },
                )
            }
            state.copy(trackLabels = next)
        }
    }

    private fun updatePresentLines(json: org.json.JSONObject) {
        val faces = json.optJSONArray("faces") ?: return
        val lines = mutableListOf<String>()
        var present = 0
        var unknown = 0
        for (i in 0 until min(faces.length(), 20)) {
            val f = faces.optJSONObject(i) ?: continue
            when (f.optString("status")) {
                "present" -> {
                    present++
                    val roll = f.optString("roll_no", "")
                    val name = f.optString("name", "")
                    lines.add("$roll ${name}".trim())
                }
                "unknown" -> unknown++
            }
        }
        _ui.update {
            it.copy(
                presentLines = lines.distinct().take(12),
                presentCount = present,
                unknownCount = unknown,
            )
        }
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}

private fun padRect(box: Rect, padFraction: Float, maxW: Int, maxH: Int): Rect {
    val pw = (box.width() * padFraction).toInt()
    val ph = (box.height() * padFraction).toInt()
    return Rect(
        (box.left - pw).coerceAtLeast(0),
        (box.top - ph).coerceAtLeast(0),
        (box.right + pw).coerceAtMost(maxW),
        (box.bottom + ph).coerceAtMost(maxH),
    )
}
