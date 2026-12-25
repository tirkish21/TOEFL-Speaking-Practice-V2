package com.speakflow.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF0B0F19)
val SurfaceCard = Color(0xFF161E2E)
val BlueAccent = Color(0xFF3B82F6)
val VioletAccent = Color(0xFF8B5CF6)
val RecordingRed = Color(0xFFEF4444)
val SuccessGreen = Color(0xFF10B981)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val BorderColor = Color(0xFF263449)

private val SpeakFlowColors = darkColorScheme(
    primary = BlueAccent,
    secondary = VioletAccent,
    background = Background,
    surface = SurfaceCard,
    error = RecordingRed,
    onPrimary = TextPrimary,
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onError = TextPrimary,
)

@Composable
fun SpeakFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SpeakFlowColors,
        typography = MaterialTheme.typography,
        content = content,
    )
}
