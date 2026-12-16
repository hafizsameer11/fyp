package com.fyp.teacher.ui.live

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import android.util.Size
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.concurrent.futures.await
import com.fyp.teacher.camera.FaceAnalyzer
import com.fyp.teacher.camera.OverlayCoordinateMapper
import com.fyp.teacher.camera.PreviewOutputTransformHolder
import com.fyp.teacher.ui.components.BadgeTone
import com.fyp.teacher.ui.components.StatusBadge
import com.fyp.teacher.ui.components.TeacherPrimaryButton
import com.fyp.teacher.ui.theme.TeacherColors
import kotlinx.coroutines.awaitCancellation

@Composable
fun LiveCameraScreen(
    sessionId: Long,
    viewModel: LiveSessionViewModel,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ui by viewModel.ui.collectAsState()

    var showOverlay by remember { mutableStateOf(true) }
    var camGranted by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { ok -> camGranted = ok }

    LaunchedEffect(Unit) {
        permission.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(Unit) {
        viewModel.start()
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stop() }
    }

    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val previewTransformHolder = remember { PreviewOutputTransformHolder() }

    DisposableEffect(previewView) {
        val listener = android.view.View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            previewView.outputTransform?.let { previewTransformHolder.set(it) }
        }
        previewView.addOnLayoutChangeListener(listener)
        onDispose { previewView.removeOnLayoutChangeListener(listener) }
    }

    LaunchedEffect(camGranted) {
        if (!camGranted) return@LaunchedEffect
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val analyzer = FaceAnalyzer(previewTransformHolder) { viewModel.onCameraFrame(it) }
        var cameraProvider: ProcessCameraProvider? = null
        try {
            cameraProvider = ProcessCameraProvider.getInstance(ctx).await()
            val targetRotation = previewView.display.rotation
            val preview = Preview.Builder()
                .setTargetRotation(targetRotation)
                .build()
                .also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
            val analysisSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                    ),
                )
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setTargetRotation(targetRotation)
                .setResolutionSelector(analysisSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { it.setAnalyzer(executor, analyzer) }
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
            )
            awaitCancellation()
        } finally {
            cameraProvider?.unbindAll()
            executor.shutdown()
            analyzer.close()
        }
    }

    Box(Modifier.fillMaxSize().background(TeacherColors.Navy)) {
        if (!camGranted) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "Camera access is required for live face matching.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                )
                TeacherPrimaryButton(
                    text = "Open settings",
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", ctx.packageName, null)
                        }
                        ctx.startActivity(intent)
                    },
                    modifier = Modifier.padding(top = 16.dp),
                )
                TeacherPrimaryButton(
                    text = "Try again",
                    onClick = { permission.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@Box
        }

        AndroidView(
            factory = { previewView },
            update = { pv ->
                pv.outputTransform?.let { previewTransformHolder.set(it) }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (showOverlay && ui.imageWidth > 0 && ui.imageHeight > 0) {
            Canvas(Modifier.fillMaxSize()) {
                for (f in ui.faces) {
                    val mapped = f.boxInView ?: OverlayCoordinateMapper.mapBoundingBoxToView(
                        box = f.box,
                        imageWidth = ui.imageWidth,
                        imageHeight = ui.imageHeight,
                        rotationDegrees = ui.rotationDegrees,
                        viewWidth = size.width,
                        viewHeight = size.height,
                    )
                    if (mapped.width() <= 1f || mapped.height() <= 1f) continue
                    val label = ui.trackLabels[f.trackId]
                    val isPresent = label?.status == "present"
                    val isUnknown = label?.status == "unknown"
                    val strokeColor = when {
                        isPresent -> TeacherColors.Success
                        isUnknown -> TeacherColors.Warn
                        else -> Color(0xFF94A3B8)
                    }
                    drawRect(
                        color = strokeColor.copy(alpha = 0.92f),
                        topLeft = Offset(mapped.left, mapped.top),
                        size = Size(mapped.width(), mapped.height()),
                        style = Stroke(width = 4f),
                    )
                    val line1 = when {
                        isPresent -> {
                            val who = label?.name ?: label?.rollNo ?: "Present"
                            val pct = ((label?.confidence ?: 0.0) * 100).toInt().coerceIn(0, 100)
                            "$who $pct%"
                        }
                        isUnknown -> {
                            val pct = ((label?.confidence ?: 0.0) * 100).toInt().coerceIn(0, 100)
                            when (label?.reason) {
                                "no_enrolled_students" -> "No enrolled students"
                                "no_face_in_crop" -> "Face unclear"
                                "below_threshold", "margin_too_low" ->
                                    if (pct > 0) "No match ($pct%)" else "Unknown face"
                                else -> if (pct > 0) "Unknown ($pct%)" else "Unknown"
                            }
                        }
                        else -> if (!ui.sessionJoined) "Connecting…" else "Recognizing…"
                    }
                    drawIntoCanvas { canvas ->
                        val paint = android.graphics.Paint().apply {
                            color = Color.Black.copy(alpha = 0.72f).toArgb()
                            isAntiAlias = true
                        }
                        val textPaint = android.graphics.Paint().apply {
                            color = Color.White.toArgb()
                            textSize = 28f
                            isAntiAlias = true
                        }
                        val pad = 6f
                        val textW = textPaint.measureText(line1)
                        val top = (mapped.top - 34f).coerceAtLeast(0f)
                        canvas.nativeCanvas.drawRect(
                            mapped.left,
                            top,
                            mapped.left + textW + pad * 2,
                            top + 32f,
                            paint,
                        )
                        canvas.nativeCanvas.drawText(line1, mapped.left + pad, top + 24f, textPaint)
                    }
                }
            }
        }

        // Top HUD
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(12.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.62f),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Live · Session #$sessionId",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = {
                        viewModel.stop()
                        onBack()
                    }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Close", tint = Color.White)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        ui.connectionStatus.take(12),
                        if (ui.connectionStatus.contains("ok", true)) BadgeTone.Success else BadgeTone.Warn,
                    )
                    Text(
                        "  ${ui.presentCount} present · ${ui.unknownCount} unknown · ${ui.cropsSent}↑ ${ui.resultsReceived}↓",
                        color = Color.White.copy(0.9f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (!ui.sessionJoined && ui.connectionStatus.contains("Authenticated", true)) {
                    Text(
                        "Joining session room…",
                        color = TeacherColors.Warn,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (ui.hint.isNotBlank()) {
                    Text(ui.hint, color = TeacherColors.Warn, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Face boxes", color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = showOverlay,
                        onCheckedChange = { showOverlay = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TeacherColors.Blue,
                            checkedTrackColor = TeacherColors.Blue.copy(0.5f),
                        ),
                    )
                }
            }
        }

        // Bottom present list
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(14.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.94f),
            shadowElevation = 8.dp,
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Recognized", style = MaterialTheme.typography.titleSmall, color = TeacherColors.Navy)
                if (ui.presentLines.isEmpty()) {
                    Text(
                        when {
                            !ui.sessionJoined -> "Waiting for live session…"
                            ui.cropsSent == 0 -> "Hold steady — sending face to server…"
                            else -> "Server replied — check face labels (green=present, amber=unknown)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    ui.presentLines.take(6).forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = TeacherColors.Navy)
                    }
                    if (ui.presentLines.size > 6) {
                        Text("+${ui.presentLines.size - 6} more", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
