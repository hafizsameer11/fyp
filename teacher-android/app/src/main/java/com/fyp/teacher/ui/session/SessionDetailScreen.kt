package com.fyp.teacher.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fyp.teacher.ui.components.BadgeTone
import com.fyp.teacher.ui.components.SectionHeader
import com.fyp.teacher.ui.components.StatPill
import com.fyp.teacher.ui.components.StatusBadge
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.components.TeacherSecondaryButton
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun SessionDetailScreen(
    sessionId: Long,
    viewModel: SessionDetailViewModel,
    onBack: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenClassPhoto: () -> Unit,
) {
    val session by viewModel.session.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val error by viewModel.error.collectAsState()
    val scroll = rememberScrollState()

    TeacherScaffold(
        title = "Session #$sessionId",
        showBack = true,
        onBack = onBack,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) {
                CircularProgressIndicator()
                return@Column
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                TeacherSecondaryButton(text = "Retry", onClick = { viewModel.refresh() })
                return@Column
            }
            val s = session ?: return@Column
            val present = s.detectedStudents.orEmpty()
            val absent = s.absentStudents.orEmpty()
            val tone = when (s.status.lowercase()) {
                "live" -> BadgeTone.Live
                "completed" -> BadgeTone.Done
                else -> BadgeTone.Default
            }
            TeacherElevatedCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Overview", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(s.status, tone)
                }
                Text(
                    "Date ${s.sessionDate ?: "—"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    StatPill("Present", present.size.toString())
                    StatPill("Absent", absent.size.toString())
                }
            }
            TeacherPrimaryButton(text = "Live camera", onClick = onOpenLive)
            TeacherPrimaryButton(
                text = "Class photo",
                onClick = onOpenClassPhoto,
                containerColor = TeacherColors.Teal,
            )
            SectionHeader("Present (${present.size})")
            present.forEach { row ->
                TeacherElevatedCard {
                    Text(row.name ?: "—", style = MaterialTheme.typography.titleSmall)
                    Text("Roll ${row.rollNo}", style = MaterialTheme.typography.bodySmall)
                    row.confidence?.let {
                        Text(
                            "${"%.0f".format(it * 100)}% match",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (absent.isNotEmpty()) {
                SectionHeader("Absent (${absent.size})")
                TeacherElevatedCard {
                    absent.forEach { row ->
                        Text(
                            "${row.rollNo} — ${row.name ?: "—"}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
            TeacherSecondaryButton(text = "Refresh results", onClick = { viewModel.refresh() })
        }
    }
}
