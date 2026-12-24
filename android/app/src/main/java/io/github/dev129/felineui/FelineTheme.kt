package io.github.dev129.felineui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** Warm cream by day, cosy plum at night, with the Studio colour as the main colour. */
fun felineColors(dark: Boolean, accent: Int): ColorScheme {
    val a = Color(accent)
    return if (dark) darkColorScheme(
        primary = lerp(a, Color.White, 0.18f), onPrimary = Color(0xFF2A1408),
        primaryContainer = lerp(a, Color(0xFF2A2338), 0.55f), onPrimaryContainer = Color(0xFFFFE3CC),
        secondaryContainer = Color(0xFF3B3150), onSecondaryContainer = Color(0xFFFFE3CC),
        tertiary = Color(0xFFFF9FBF), tertiaryContainer = Color(0xFF5A2E45), onTertiaryContainer = Color(0xFFFFD9E6),
        background = Color(0xFF1B1726), onBackground = Color(0xFFFFF1E4),
        surface = Color(0xFF1B1726), onSurface = Color(0xFFFFF1E4), onSurfaceVariant = Color(0xFFCDBFD6),
        surfaceContainerLowest = Color(0xFF15121E), surfaceContainerLow = Color(0xFF221C30),
        surfaceContainer = Color(0xFF2A2338), surfaceContainerHigh = Color(0xFF332A44), surfaceContainerHighest = Color(0xFF3B3150),
        outline = Color(0xFF8E7FA0), outlineVariant = Color(0xFF4A3D63),
    ) else lightColorScheme(
        primary = a, onPrimary = Color.White,
        primaryContainer = lerp(a, Color.White, 0.72f), onPrimaryContainer = Color(0xFF4A2410),
        secondaryContainer = Color(0xFFFFE3CC), onSecondaryContainer = Color(0xFF6B3E1E),
        tertiary = Color(0xFFD45A86), tertiaryContainer = Color(0xFFFFD9E6), onTertiaryContainer = Color(0xFF5A1630),
        background = Color(0xFFFFF4E6), onBackground = Color(0xFF2A1F26),
        surface = Color(0xFFFFF4E6), onSurface = Color(0xFF2A1F26), onSurfaceVariant = Color(0xFF7A6470),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFFBF6),
        surfaceContainer = Color(0xFFFFF8F0), surfaceContainerHigh = Color(0xFFFFEFE0), surfaceContainerHighest = Color(0xFFFFE6D2),
        outline = Color(0xFFBFA9B5), outlineVariant = Color(0xFFF0DCCD),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FelineTheme(dark: Boolean, accent: Int, content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = felineColors(dark, accent),
        motionScheme = MotionScheme.expressive(),
        shapes = Shapes(
            small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(30.dp), extraLarge = RoundedCornerShape(36.dp),
        ),
        content = content,
    )
}
