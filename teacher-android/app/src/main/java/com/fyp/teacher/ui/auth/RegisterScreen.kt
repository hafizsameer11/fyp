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
fun RegisterScreen(
    onRegistered: () -> Unit,
    onGoLogin: () -> Unit,
    viewModel: RegisterViewModel,
) {
    val name = remember { mutableStateOf("") }
    val email = remember { mutableStateOf("") }
    val password = remember { mutableStateOf("") }
    val err = remember { mutableStateOf<String?>(null) }
    val busy = remember { mutableStateOf(false) }

    TeacherScaffold(title = "Create account", showBack = true, onBack = onGoLogin) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AuthBrandHeader()
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Teacher registration", style = MaterialTheme.typography.titleLarge)
                    field("Name", name.value, { name.value = it })
                    field("Email", email.value, { email.value = it }, KeyboardType.Email)
                    field("Password", password.value, { password.value = it }, KeyboardType.Password, true)
                    err.value?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    TeacherPrimaryButton(
                        text = if (busy.value) "Creating…" else "Register",
                        onClick = {
                            busy.value = true
                            err.value = null
                            viewModel.register(name.value, email.value, password.value) { ok, msg ->
                                busy.value = false
                                if (ok) onRegistered() else err.value = msg ?: "Registration failed"
                            }
                        },
                        loading = busy.value,
                    )
                    TextButton(onClick = onGoLogin, modifier = Modifier.fillMaxWidth()) {
                        Text("Already have an account? Sign in")
                    }
                }
            }
        }
    }
}

@Composable
private fun field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        ),
    )
}
