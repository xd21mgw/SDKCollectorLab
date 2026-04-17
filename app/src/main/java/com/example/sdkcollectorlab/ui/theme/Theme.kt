package com.example.sdkcollectorlab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CollectorLabColors = darkColorScheme(
    primary = LabAccent,
    secondary = LabAccentMuted,
    background = LabBackground,
    surface = LabPanel,
    surfaceVariant = LabPanelAlt,
    onPrimary = LabBackground,
    onSecondary = LabText,
    onBackground = LabText,
    onSurface = LabText,
    error = LabDanger,
)

@Composable
fun SDKCollectorLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CollectorLabColors,
        content = content,
    )
}
