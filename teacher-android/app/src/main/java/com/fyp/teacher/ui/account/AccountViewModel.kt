package com.fyp.teacher.ui.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.BuildConfig
import com.fyp.teacher.TeacherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AccountViewModel(application: Application) : AndroidViewModel(application) {
    private val api = (application as TeacherApp).container.api

    private val _healthOk = MutableStateFlow<Boolean?>(null)
    val healthOk = _healthOk.asStateFlow()

    private val _healthDetail = MutableStateFlow("Tap Test connection")
    val healthDetail = _healthDetail.asStateFlow()

    val apiBase: String = BuildConfig.API_BASE

    fun pingHealth() {
        viewModelScope.launch {
            _healthOk.value = null
            _healthDetail.value = "Checking…"
            try {
                val result = withContext(Dispatchers.IO) {
                    api.health()
                }
                val body = result.body()
                if (result.isSuccessful && body?.ok == true) {
                    _healthOk.value = true
                    val db = body.db?.let { " · DB $it" }.orEmpty()
                    _healthDetail.value = "Server reachable$db"
                } else if (result.isSuccessful) {
                    _healthOk.value = false
                    _healthDetail.value = "Server up but DB down"
                } else {
                    _healthOk.value = false
                    _healthDetail.value = "HTTP ${result.code()}"
                }
            } catch (e: Exception) {
                _healthOk.value = false
                _healthDetail.value = e.message ?: "Unreachable"
            }
        }
    }
}
