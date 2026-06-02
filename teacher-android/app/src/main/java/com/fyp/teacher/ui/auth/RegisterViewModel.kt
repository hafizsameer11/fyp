package com.fyp.teacher.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fyp.teacher.TeacherApp
import com.fyp.teacher.data.remote.RegisterBody
import kotlinx.coroutines.launch

class RegisterViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as TeacherApp).container

    fun register(
        name: String,
        email: String,
        password: String,
        onResult: (ok: Boolean, message: String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val res = container.api.register(
                    RegisterBody(email.trim(), password, name.trim()),
                )
                val body = res.body()
                if (res.isSuccessful && body?.token != null) {
                    container.tokenStore.saveToken(body.token)
                    onResult(true, null)
                } else {
                    val err = res.errorBody()?.string()?.take(200)
                    onResult(false, err ?: "Registration failed (${res.code()})")
                }
            } catch (e: Exception) {
                onResult(false, e.message)
            }
        }
    }
}
