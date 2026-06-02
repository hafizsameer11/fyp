package com.fyp.teacher.ui.students

import android.app.Application
import android.net.Uri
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

class StudentEnrollViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container
    private val app = application.applicationContext

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun submit(name: String, rollNo: String, uris: List<Uri>) {
        viewModelScope.launch {
            val token = container.tokenStore.token.first()
            if (token.isNullOrBlank()) {
                _message.value = "Not logged in"
                return@launch
            }
            if (uris.isEmpty() || uris.size > 5) {
                _message.value = "Select 1–5 images"
                return@launch
            }
            _busy.value = true
            _message.value = null
            try {
                val parts = withContext(Dispatchers.IO) {
                    uris.mapIndexed { idx, uri ->
                        val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                        val body = bytes.toRequestBody("image/jpeg".toMediaType())
                        MultipartBody.Part.createFormData("images", "student_${idx + 1}.jpg", body)
                    }
                }
                val namePart = name.trim().toRequestBody("text/plain".toMediaType())
                val rollPart = rollNo.trim().toRequestBody("text/plain".toMediaType())
                val r = withContext(Dispatchers.IO) {
                    container.api.createStudent("Bearer $token", namePart, rollPart, parts)
                }
                if (r.isSuccessful && r.body() != null) {
                    val b = r.body()!!
                    _message.value = "Enrolled ${b.rollNo} with ${b.acceptedImages} face image(s)"
                } else {
                    val err = r.errorBody()?.string()?.take(300)
                    _message.value = err ?: "Enroll failed (${r.code()})"
                }
            } catch (e: Exception) {
                _message.value = e.message ?: "Enroll error"
            } finally {
                _busy.value = false
            }
        }
    }
}
