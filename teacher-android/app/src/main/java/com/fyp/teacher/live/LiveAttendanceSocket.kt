package com.fyp.teacher.live

import com.fyp.teacher.data.remote.NetworkModule
import com.fyp.teacher.util.AppLog
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class LiveServerEvent {
    data class LiveResult(val json: JSONObject) : LiveServerEvent()
    data class RawJson(val json: JSONObject) : LiveServerEvent()
    data class Error(val message: String) : LiveServerEvent()
    object Connected : LiveServerEvent()
    object Closed : LiveServerEvent()
}

class LiveAttendanceSocket(
    private val token: String,
    private val sessionId: Long,
    private val client: OkHttpClient = NetworkModule.okHttp().newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build(),
) {
    private val events = MutableSharedFlow<LiveServerEvent>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val serverEvents = events.asSharedFlow()

    private var ws: WebSocket? = null

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            sendAuth()
            events.tryEmit(LiveServerEvent.Connected)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            try {
                val j = JSONObject(text)
                when (j.optString("type")) {
                    "live_result" -> events.tryEmit(LiveServerEvent.LiveResult(j))
                    else -> events.tryEmit(LiveServerEvent.RawJson(j))
                }
            } catch (e: Exception) {
                events.tryEmit(LiveServerEvent.Error(e.message ?: "parse"))
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            AppLog.e("ws_fail", t)
            events.tryEmit(LiveServerEvent.Error(t.message ?: "ws_fail"))
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            events.tryEmit(LiveServerEvent.Closed)
        }
    }

    fun connect() {
        val url = "${NetworkModule.wsBase()}/ws/live-attendance"
        val req = Request.Builder().url(url).build()
        ws = client.newWebSocket(req, listener)
    }

    fun close() {
        ws?.close(1000, "done")
        ws = null
    }

    private fun sendAuth() {
        val o = JSONObject()
        o.put("type", "auth")
        o.put("token", token)
        ws?.send(o.toString())
    }

    /** Call after [auth_ok] so the server has set teacherId before join (required for live_result broadcast). */
    fun sendJoinSession() {
        val o = JSONObject()
        o.put("type", "join_session")
        o.put("session_id", sessionId)
        ws?.send(o.toString())
    }

    fun sendCropEmbed(
        trackId: Int,
        imageBase64: String,
        cropW: Int,
        cropH: Int,
        fullW: Int,
        fullH: Int,
        box: RectJson,
    ) {
        val o = JSONObject()
        o.put("type", "crop_embed")
        o.put("session_id", sessionId)
        o.put("track_id", trackId)
        o.put("image_base64", imageBase64)
        o.put("image_width", cropW)
        o.put("image_height", cropH)
        o.put("full_image_width", fullW)
        o.put("full_image_height", fullH)
        o.put("ts", System.currentTimeMillis())
        val b = JSONObject()
        b.put("x", box.x)
        b.put("y", box.y)
        b.put("w", box.w)
        b.put("h", box.h)
        o.put("box_in_full", b)
        ws?.send(o.toString())
    }

    fun sendEscalateFull(imageBase64: String, imageW: Int, imageH: Int, reason: String, relatedTrackIds: List<Int>) {
        val o = JSONObject()
        o.put("type", "escalate_full")
        o.put("session_id", sessionId)
        o.put("image_base64", imageBase64)
        o.put("image_width", imageW)
        o.put("image_height", imageH)
        o.put("reason", reason)
        o.put("ts", System.currentTimeMillis())
        val arr = org.json.JSONArray()
        relatedTrackIds.forEach { arr.put(it) }
        o.put("related_track_ids", arr)
        ws?.send(o.toString())
    }

    fun sendStopLive() {
        val o = JSONObject()
        o.put("type", "stop_live")
        o.put("session_id", sessionId)
        ws?.send(o.toString())
    }
}

data class RectJson(val x: Int, val y: Int, val w: Int, val h: Int)
