package com.fyp.teacher.ui.photo

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

class ClassPhotoViewModel(
    application: Application,
    private val sessionId: Long,
) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    fun reportError(msg: String) {
        _message.value = msg
    }

    fun uploadCapture(jpegBytes: ByteArray) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = null
            try {
                val token = container.tokenStore.token.first()
                if (token.isNullOrBlank()) {
                    _message.value = "Not logged in"
                    return@launch
                }
                if (jpegBytes.size > 8_000_000) {
                    _message.value = "Image too large (max ~8 MB)"
                    return@launch
                }
                val part = withContext(Dispatchers.Default) {
                    val body = jpegBytes.toRequestBody("image/jpeg".toMediaType())
                    MultipartBody.Part.createFormData("image", "class.jpg", body)
                }
                val r = withContext(Dispatchers.IO) {
                    container.api.captureSession("Bearer $token", sessionId, part)
                }
                if (!r.isSuccessful) {
                    _message.value = "Upload failed: HTTP ${r.code()}"
                    return@launch
                }
                val body = r.body()
                val stats = body?.getAsJsonObject("capture_stats")
                val detected = stats?.get("faces_detected")?.asInt
                val matched = stats?.get("faces_matched")?.asInt
                    ?: body?.getAsJsonArray("detected_students")?.size()
                    ?: 0
                val unmatched = stats?.get("faces_unmatched")?.asInt ?: 0
                _message.value = when {
                    detected != null && detected > matched -> {
                        "Done — $matched present (${detected} faces found, ${unmatched} not matched). " +
                            "Move closer, re-enroll with clearer photos, or check lighting."
                    }
                    else -> "Done — $matched student(s) marked present"
                }
            } catch (e: Exception) {
                _message.value = e.message ?: "Upload error"
            } finally {
                _busy.value = false
            }
        }
    }

    companion object {
        fun factory(app: Application, sessionId: Long) =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(ClassPhotoViewModel::class.java)) {
                        return ClassPhotoViewModel(app, sessionId) as T
                    }
                    throw IllegalArgumentException()
                }
            }
    }
}
