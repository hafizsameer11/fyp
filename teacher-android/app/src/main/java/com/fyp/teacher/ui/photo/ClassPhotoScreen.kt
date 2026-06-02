package com.fyp.teacher.ui.photo

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fyp.teacher.ui.components.HeroGradientBanner
import com.fyp.teacher.ui.components.TeacherElevatedCard
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.components.TeacherScaffold
import com.fyp.teacher.ui.components.TeacherSecondaryButton
import com.fyp.teacher.ui.theme.TeacherColors

@Composable
fun ClassPhotoScreen(
    sessionId: Long,
    viewModel: ClassPhotoViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit = onBack,
) {
    val ctx = LocalContext.current
    val message by viewModel.message.collectAsState()
    val busy by viewModel.busy.collectAsState()

    val pick = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            viewModel.uploadCapture(bytes)
        } catch (e: Exception) {
            viewModel.reportError(e.message ?: "Could not read image")
        }
    }

    val takePhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        try {
            val stream = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, stream)
            viewModel.uploadCapture(stream.toByteArray())
        } catch (e: Exception) {
            viewModel.reportError(e.message ?: "Could not process photo")
        }
    }

    TeacherScaffold(title = "Class photo", showBack = true, onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeroGradientBanner(
                title = "Session #$sessionId",
                subtitle = "One wide classroom photo — AI detects every face and marks attendance.",
            )
            TeacherElevatedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeacherPrimaryButton(
                        text = if (busy) "Uploading…" else "Take photo",
                        onClick = { takePhoto.launch(null) },
                        loading = busy,
                        enabled = !busy,
                    )
                    TeacherSecondaryButton(
                        text = "Choose from gallery",
                        onClick = { pick.launch("image/*") },
                        enabled = !busy,
                    )
                    message?.let {
                        androidx.compose.material3.Text(
                            it,
                            color = if (it.startsWith("Done")) TeacherColors.Success else TeacherColors.Error,
                        )
                        if (it.startsWith("Done")) {
                            TeacherPrimaryButton(text = "View session results", onClick = onDone)
                        }
                    }
                }
            }
        }
    }
}
