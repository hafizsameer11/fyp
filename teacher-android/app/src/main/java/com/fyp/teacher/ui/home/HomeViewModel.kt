package com.fyp.teacher.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.CreateSessionBody
import com.fyp.teacher.data.remote.SessionRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    private val _sessions = MutableStateFlow<List<SessionRow>>(emptyList())
    val sessions = _sessions.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()

    private val _creating = MutableStateFlow(false)
    val creating = _creating.asStateFlow()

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
                val r = container.api.listSessions("Bearer $token")
                if (r.isSuccessful) {
                    _sessions.value = r.body()?.items ?: emptyList()
                    _message.value = null
                } else {
                    _message.value = "List failed: ${r.code()}"
                }
            } catch (e: Exception) {
                _message.value = e.message ?: "Network error"
            } finally {
                _loading.value = false
            }
        }
    }

    fun createSession(onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val token = container.tokenStore.token.first() ?: return@launch
            _creating.value = true
            try {
                val r = container.api.createSession("Bearer $token", CreateSessionBody())
                if (r.isSuccessful && r.body()?.id != null) {
                    refresh()
                    onCreated(r.body()!!.id)
                } else {
                    _message.value = "Create failed: ${r.code()}"
                }
            } catch (e: Exception) {
                _message.value = e.message
            } finally {
                _creating.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.tokenStore.clear()
            _sessions.update { emptyList() }
        }
    }
}
