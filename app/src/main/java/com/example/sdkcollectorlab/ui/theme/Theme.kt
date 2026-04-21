package com.example.sdkcollectorlab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CollectorLabColors = lightColorScheme(
    primary = LabBlue,
    secondary = LabBlueDark,
    tertiary = CatOrange,
    background = LabCream,
    surface = LabPanel,
    surfaceVariant = LabPanelAlt,
    onPrimary = LabPanel,
    onSecondary = LabPanel,
    onBackground = LabText,
    onSurface = LabText,
    onSurfaceVariant = LabTextMuted,
    error = LabDanger,
)

private val CollectorShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

@Composable
fun SDKCollectorLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CollectorLabColors,
        typography = Typography(),
        shapes = CollectorShapes,
        content = content,
    )
}
