package com.fyp.teacher.ui.students

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.components.TeacherSecondaryButton
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun StudentEnrollScreen(
    viewModel: StudentEnrollViewModel,
    onBack: () -> Unit,
) {
    val name = remember { mutableStateOf("") }
    val rollNo = remember { mutableStateOf("") }
    val uris = remember { mutableStateListOf<Uri>() }
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()

    val pick = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { picked ->
        uris.clear()
        uris.addAll(picked.take(5))
    }

    TeacherScaffold(title = "Enroll student", showBack = true, onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Student details", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = name.value,
                        onValueChange = { name.value = it },
                        label = { Text("Full name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        colors = enrollFieldColors(),
                    )
                    OutlinedTextField(
                        value = rollNo.value,
                        onValueChange = { rollNo.value = it },
                        label = { Text("Roll number") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        colors = enrollFieldColors(),
                    )
                    TeacherSecondaryButton(text = "Choose photos (max 5)", onClick = { pick.launch("image/*") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(uris.size.coerceAtMost(5)) { i ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TeacherColors.SuccessBg,
                            ) {
                                Text(
                                    "Photo ${i + 1}",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TeacherColors.Success,
                                )
                            }
                        }
                    }
                    Text(
                        "${uris.size} selected — front + slight angles work best",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    message?.let {
                        Text(
                            it,
                            color = if (it.startsWith("Enrolled")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    TeacherPrimaryButton(
                        text = if (busy) "Saving…" else "Save student",
                        onClick = { viewModel.submit(name.value, rollNo.value, uris.toList()) },
                        loading = busy,
                        enabled = !busy && name.value.isNotBlank() && rollNo.value.isNotBlank() && uris.isNotEmpty(),
                    )
                }
            }
        }
    }
}

@Composable
private fun enrollFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)
