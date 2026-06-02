package com.fyp.teacher.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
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
import com.fyp.teacher.ui.components.BadgeTone
import com.fyp.teacher.ui.components.EmptyStateCard
import com.fyp.teacher.ui.components.HeroGradientBanner
import com.fyp.teacher.ui.components.SectionHeader
import com.fyp.teacher.ui.components.StatusBadge
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSession: (Long) -> Unit,
    onOpenLive: (Long) -> Unit,
    onOpenClassPhoto: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sessions by viewModel.sessions.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val creating by viewModel.creating.collectAsState()
    val message by viewModel.message.collectAsState()

    TeacherScaffold(
        title = "Sessions",
        modifier = modifier,
        actions = {
            TextButton(onClick = { viewModel.refresh() }) {
                Text("Refresh", color = Color.White)
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HeroGradientBanner(
                    title = "Attendance hub",
                    subtitle = "Create a session, run live AI matching, or capture a class photo.",
                )
                message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                SectionHeader("Your sessions")
                if (loading && sessions.isEmpty()) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (sessions.isEmpty()) {
                    EmptyStateCard(
                        title = "No sessions yet",
                        body = "Enroll students first, then tap New session to start live or class-photo attendance.",
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(sessions, key = { it.id }) { s ->
                            SessionCard(
                                id = s.id,
                                status = s.status,
                                date = s.sessionDate,
                                detected = s.detectedCount ?: 0,
                                onOpen = { onOpenSession(s.id) },
                                onLive = { onOpenLive(s.id) },
                                onPhoto = { onOpenClassPhoto(s.id) },
                            )
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
            ExtendedFloatingActionButton(
                onClick = { viewModel.createSession { onOpenSession(it) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(if (creating) "Creating…" else "New session") },
            )
        }
    }
}

@Composable
private fun SessionCard(
    id: Long,
    status: String,
    date: String?,
    detected: Int,
    onOpen: () -> Unit,
    onLive: () -> Unit,
    onPhoto: () -> Unit,
) {
    val tone = when (status.lowercase()) {
        "live" -> BadgeTone.Live
        "completed" -> BadgeTone.Done
        "draft" -> BadgeTone.Draft
        else -> BadgeTone.Default
    }
    TeacherElevatedCard(
        modifier = Modifier.clickable(onClick = onOpen),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Session #$id", style = MaterialTheme.typography.titleMedium)
            StatusBadge(status, tone)
        }
        Text(
            "Date ${date ?: "—"} · $detected present",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionChip("Live", Icons.Default.CameraAlt, onLive, TeacherColors.Blue)
            ActionChip("Photo", Icons.Default.PhotoCamera, onPhoto, TeacherColors.Teal)
            ActionChip("Details", null, onOpen, TeacherColors.NavyLight)
        }
    }
}

@Composable
private fun ActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    onClick: () -> Unit,
    tint: Color,
) {
    TextButton(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint)
            }
            Text(
                label,
                color = tint,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = if (icon != null) 4.dp else 0.dp),
            )
        }
    }
}
