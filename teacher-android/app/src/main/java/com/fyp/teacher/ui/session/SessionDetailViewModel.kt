package com.fyp.teacher.ui.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.SessionFullDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SessionDetailViewModel(
    application: Application,
    private val sessionId: Long,
) : AndroidViewModel(application) {

    private val container = (application as TeacherApp).container

    private val _session = MutableStateFlow<SessionFullDto?>(null)
    val session = _session.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val token = container.tokenStore.token.first()
            if (token.isNullOrBlank()) {
                _error.value = "Not logged in"
                _loading.value = false
                return@launch
            }
            _loading.value = true
            try {
                val r = container.api.getSession("Bearer $token", sessionId)
                if (r.isSuccessful) {
                    _session.value = r.body()
                    _error.value = null
                } else {
                    _error.value = "Failed: ${r.code()}"
                }
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _loading.value = false
            }
        }
    }

    companion object {
        fun factory(app: Application, sessionId: Long) =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(SessionDetailViewModel::class.java)) {
                        return SessionDetailViewModel(app, sessionId) as T
                    }
                    throw IllegalArgumentException()
                }
            }
    }
}
