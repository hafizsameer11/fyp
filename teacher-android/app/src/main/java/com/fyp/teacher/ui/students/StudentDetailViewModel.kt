package com.fyp.teacher.ui.students

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.StudentDetailDto
import com.fyp.teacher.data.remote.UpdateStudentBody
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StudentDetailViewModel(
    application: Application,
    private val studentId: Long,
) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    private val _student = MutableStateFlow<StudentDetailDto?>(null)
    val student = _student.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading = _loading.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving = _saving.asStateFlow()

    private val _editing = MutableStateFlow(false)
    val editing = _editing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val token = container.tokenStore.token.first()
            if (token.isNullOrBlank()) {
                _message.value = "Not logged in"
                _loading.value = false
                return@launch
            }
            _loading.value = true
            _message.value = null
            try {
                val r = container.api.getStudent("Bearer $token", studentId)
                if (r.isSuccessful && r.body() != null) {
                    _student.value = r.body()
                } else {
                    _message.value = "Load failed: ${r.code()}"
                }
            } catch (e: Exception) {
                _message.value = e.message ?: "Network error"
            } finally {
                _loading.value = false
            }
        }
    }

    fun startEditing() {
        _editing.value = true
        _message.value = null
    }

    fun cancelEditing() {
        _editing.value = false
        _message.value = null
    }

    fun save(name: String, rollNo: String) {
        viewModelScope.launch {
            val token = container.tokenStore.token.first() ?: return@launch
            if (name.isBlank() || rollNo.isBlank()) {
                _message.value = "Name and roll number are required"
                return@launch
            }
            _saving.value = true
            _message.value = null
            try {
                val r = container.api.updateStudent(
                    "Bearer $token",
                    studentId,
                    UpdateStudentBody(name.trim(), rollNo.trim()),
                )
                if (r.isSuccessful && r.body() != null) {
                    _editing.value = false
                    _message.value = "Saved"
                    refresh()
                } else {
                    val err = r.errorBody()?.string()?.take(200)
                    _message.value = err ?: "Save failed (${r.code()})"
                }
            } catch (e: Exception) {
                _message.value = e.message ?: "Save error"
            } finally {
                _saving.value = false
            }
        }
    }

    companion object {
        fun factory(app: Application, studentId: Long) =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(StudentDetailViewModel::class.java)) {
                        return StudentDetailViewModel(app, studentId) as T
                    }
                    throw IllegalArgumentException()
                }
            }
    }
}
