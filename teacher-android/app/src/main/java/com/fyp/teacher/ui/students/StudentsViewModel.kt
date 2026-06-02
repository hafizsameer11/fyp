package com.fyp.teacher.ui.students

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.StudentRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StudentsViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    private val _students = MutableStateFlow<List<StudentRow>>(emptyList())
    val students = _students.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val token = container.tokenStore.token.first()
            if (token.isNullOrBlank()) {
                _message.value = "Not logged in"
                return@launch
            }
            _loading.value = true
            try {
                val r = container.api.listStudents("Bearer $token")
                if (r.isSuccessful) {
                    _students.value = r.body()?.items ?: emptyList()
                    _message.value = null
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
}
