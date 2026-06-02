package com.fyp.teacher.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fyp.teacher.ui.components.ConnectionStatusRow
import com.fyp.teacher.ui.components.HeroGradientBanner
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.components.TeacherSecondaryButton

@Composable
fun AccountScreen(
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountViewModel = viewModel(),
) {
    val healthOk by viewModel.healthOk.collectAsState()
    val healthDetail by viewModel.healthDetail.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.pingHealth()
    }

    TeacherScaffold(title = "Account", modifier = modifier) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeroGradientBanner(
                title = "Environment",
                subtitle = "Single Android app — register, enroll, live AI, and class photo.",
            )
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("API server", style = MaterialTheme.typography.titleMedium)
                    Text(
                        viewModel.apiBase,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ConnectionStatusRow(
                        label = "Backend health",
                        ok = healthOk,
                        detail = healthDetail,
                    )
                    TeacherSecondaryButton(text = "Test connection", onClick = { viewModel.pingHealth() })
                }
            }
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AI pipeline", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Live: CameraX + ML Kit → crop_embed → Node → Python ArcFace → pgvector.\n" +
                            "Class photo: multi-face detect on one image.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TeacherPrimaryButton(
                text = "Log out",
                onClick = onLogout,
                containerColor = MaterialTheme.colorScheme.error,
            )
        }
    }
}
