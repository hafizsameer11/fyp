package com.fyp.teacher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ColorScheme = lightColorScheme(
    primary = TeacherColors.Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = TeacherColors.Navy,
    secondary = TeacherColors.Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = TeacherColors.Navy,
    tertiary = TeacherColors.Live,
    background = TeacherColors.SlateBg,
    onBackground = TeacherColors.Navy,
    surface = TeacherColors.CardWhite,
    onSurface = TeacherColors.Navy,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = TeacherColors.TextSecondary,
    error = TeacherColors.Error,
    onError = Color.White,
    outline = Color(0xFFCBD5E1),
)

@Composable
fun TeacherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = TeacherTypography,
        shapes = TeacherShapes,
        content = content,
    )
}
