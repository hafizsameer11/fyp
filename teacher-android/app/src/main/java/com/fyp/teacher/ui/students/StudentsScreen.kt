package com.fyp.teacher.ui.students

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fyp.teacher.ui.components.EmptyStateCard
import com.fyp.teacher.ui.components.HeroGradientBanner
import com.fyp.teacher.ui.components.SectionHeader
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold

@Composable
fun StudentsScreen(
    viewModel: StudentsViewModel,
    onEnroll: () -> Unit,
    onOpenStudent: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val students by viewModel.students.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val message by viewModel.message.collectAsState()

    TeacherScaffold(
        title = "Students",
        modifier = modifier,
        actions = {
            TextButton(onClick = { viewModel.refresh() }) {
                Text("Refresh", color = Color.White)
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeroGradientBanner(
                title = "Student roster",
                subtitle = "Enroll 3–5 face photos per student for accurate ArcFace matching.",
            )
            TeacherPrimaryButton(
                text = "+ Enroll new student",
                onClick = onEnroll,
                containerColor = MaterialTheme.colorScheme.secondary,
            )
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            SectionHeader("Enrolled (${students.size})")
            if (loading && students.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (students.isEmpty()) {
                EmptyStateCard(
                    title = "No students yet",
                    body = "Add students before running live or class-photo attendance.",
                    actionLabel = "Enroll now",
                    onAction = onEnroll,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(students, key = { it.id }) { s ->
                        TeacherElevatedCard(
                            modifier = Modifier.clickable { onOpenStudent(s.id) },
                        ) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Roll ${s.rollNo}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "${s.embeddingCount ?: 0} face embeddings · Tap to view",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
