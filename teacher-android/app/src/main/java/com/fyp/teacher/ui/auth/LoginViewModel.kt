package com.fyp.teacher.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.LoginBody
import kotlinx.coroutines.launch

class LoginViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    fun login(email: String, password: String, onResult: (ok: Boolean, message: String?) -> Unit) {
        viewModelScope.launch {
            try {
                val res = container.api.login(LoginBody(email.trim(), password))
                val body = res.body()
                if (res.isSuccessful && body?.token != null) {
                    container.tokenStore.saveToken(body.token)
                    onResult(true, null)
                } else {
                    onResult(false, body?.toString() ?: "HTTP ${res.code()}")
                }
            } catch (e: Exception) {
                onResult(false, e.message)
            }
        }
    }
}
