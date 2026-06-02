package com.fyp.teacher.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fyp.teacher.ui.components.AuthBrandHeader
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold

@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    onRegister: () -> Unit,
    viewModel: LoginViewModel,
) {
    val email = remember { mutableStateOf("") }
    val password = remember { mutableStateOf("") }
    val err = remember { mutableStateOf<String?>(null) }
    val busy = remember { mutableStateOf(false) }

    TeacherScaffold(title = "Sign in") { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            AuthBrandHeader()
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Welcome back", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = email.value,
                        onValueChange = { email.value = it },
                        label = { Text("Email") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = MaterialTheme.shapes.small,
                        colors = fieldColors(),
                    )
                    OutlinedTextField(
                        value = password.value,
                        onValueChange = { password.value = it },
                        label = { Text("Password") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = MaterialTheme.shapes.small,
                        colors = fieldColors(),
                    )
                    err.value?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    TeacherPrimaryButton(
                        text = if (busy.value) "Signing in…" else "Sign in",
                        onClick = {
                            busy.value = true
                            err.value = null
                            viewModel.login(email.value, password.value) { ok, msg ->
                                busy.value = false
                                if (ok) onLoggedIn() else err.value = msg ?: "Login failed"
                            }
                        },
                        loading = busy.value,
                        enabled = !busy.value,
                    )
                    TextButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
                        Text("Create new teacher account")
                    }
                }
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)
