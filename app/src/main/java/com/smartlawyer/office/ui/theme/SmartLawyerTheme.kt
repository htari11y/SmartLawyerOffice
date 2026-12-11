package com.smartlawyer.office.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LawyerColorScheme = lightColorScheme(
    primary = Color(0xFF102A43),
    secondary = Color(0xFFB4833E),
    error = Color(0xFFC53030),
    background = Color(0xFFF7F9FC),
    surface = Color.White
)

@Composable
fun SmartLawyerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LawyerColorScheme,
        content = content
    )
}
