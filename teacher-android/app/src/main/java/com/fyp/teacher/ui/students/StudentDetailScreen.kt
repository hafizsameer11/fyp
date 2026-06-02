package com.fyp.teacher.ui.students

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.fyp.teacher.data.remote.fileUrl
import com.fyp.teacher.ui.components.SectionHeader
import com.fyp.teacher.ui.components.StatPill
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.components.TeacherSecondaryButton
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun StudentDetailScreen(
    studentId: Long,
    viewModel: StudentDetailViewModel,
    onBack: () -> Unit,
) {
    val student by viewModel.student.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val saving by viewModel.saving.collectAsState()
    val editing by viewModel.editing.collectAsState()
    val message by viewModel.message.collectAsState()

    var editName by remember { mutableStateOf("") }
    var editRoll by remember { mutableStateOf("") }

    LaunchedEffect(student?.id, student?.name, student?.rollNo, editing) {
        student?.let {
            editName = it.name
            editRoll = it.rollNo
        }
    }

    TeacherScaffold(
        title = if (editing) "Edit student" else "Student profile",
        showBack = true,
        onBack = onBack,
        actions = {
            if (!loading && student != null && !editing) {
                TextButton(onClick = { viewModel.startEditing() }) {
                    Text("Edit", color = Color.White)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                loading -> CircularProgressIndicator()
                student == null -> {
                    Text(message ?: "Student not found", color = MaterialTheme.colorScheme.error)
                    TeacherSecondaryButton(text = "Retry", onClick = { viewModel.refresh() })
                }
                else -> {
                    val s = student!!
                    val imageKeys = s.images.orEmpty().mapNotNull { it.storageKey }
                    val embCount = s.embeddings?.size ?: 0

                    if (editing) {
                        TeacherElevatedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Update details", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = editName,
                                    onValueChange = { editName = it },
                                    label = { Text("Name") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    colors = fieldColors(),
                                )
                                OutlinedTextField(
                                    value = editRoll,
                                    onValueChange = { editRoll = it },
                                    label = { Text("Roll number") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    colors = fieldColors(),
                                )
                                message?.let {
                                    Text(
                                        it,
                                        color = if (it == "Saved") TeacherColors.Success else MaterialTheme.colorScheme.error,
                                    )
                                }
                                TeacherPrimaryButton(
                                    text = if (saving) "Saving…" else "Save changes",
                                    onClick = { viewModel.save(editName, editRoll) },
                                    loading = saving,
                                )
                                TeacherSecondaryButton(
                                    text = "Cancel",
                                    onClick = { viewModel.cancelEditing() },
                                    enabled = !saving,
                                )
                            }
                        }
                    } else {
                        TeacherElevatedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(s.name, style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "Roll ${s.rollNo}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                RowStats(embCount, imageKeys.size)
                            }
                        }
                        message?.let {
                            if (it == "Saved") {
                                Text(it, color = TeacherColors.Success, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (imageKeys.isNotEmpty()) {
                        SectionHeader("Enrollment photos (${imageKeys.size})")
                        imageKeys.chunked(3).forEach { rowKeys ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rowKeys.forEach { key ->
                                    AsyncImage(
                                        model = fileUrl(key),
                                        contentDescription = "Student photo",
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(100.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                        }
                    }

                    if (!editing) {
                        TeacherSecondaryButton(text = "Refresh", onClick = { viewModel.refresh() })
                    }
                }
            }
        }
    }
}

@Composable
private fun RowStats(embeddings: Int, photos: Int) {
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        StatPill("Embeddings", embeddings.toString())
        StatPill("Photos", photos.toString())
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)
