package com.dremarc.grokbot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Zafiro's palette: deep navy night with sapphire blue, violet and cyan accents. */
object ZafiroColors {
    val Sapphire = Color(0xFF3D7BFF)
    val Violet = Color(0xFF8A5CFF)
    val Cyan = Color(0xFF33D1FF)
    val Night = Color(0xFF080B12)

    /** Signature gradient, used for the orb, the send button and the logo text. */
    val brand: Brush get() = Brush.linearGradient(listOf(Sapphire, Violet, Cyan))
    val brandColors = listOf(Sapphire, Violet, Cyan)
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FB0FF),
    onPrimary = Color(0xFF00285E),
    primaryContainer = Color(0xFF1B3A73),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFF8FD8FF),
    onSecondary = Color(0xFF00344A),
    secondaryContainer = Color(0xFF1A2B45),
    onSecondaryContainer = Color(0xFFD3E6FF),
    tertiary = Color(0xFFC3A8FF),
    onTertiary = Color(0xFF2E1065),
    background = ZafiroColors.Night,
    onBackground = Color(0xFFE6E9F2),
    surface = ZafiroColors.Night,
    onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF161C2B),
    onSurfaceVariant = Color(0xFFAAB3C8),
    surfaceContainerLowest = Color(0xFF05070C),
    surfaceContainerLow = Color(0xFF0D121D),
    surfaceContainer = Color(0xFF111827),
    surfaceContainerHigh = Color(0xFF172032),
    surfaceContainerHighest = Color(0xFF1E283D),
    outline = Color(0xFF4A5570),
    outlineVariant = Color(0xFF283147),
    error = Color(0xFFFFB4AB),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2457D6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0D2A66),
    secondary = Color(0xFF006A8E),
    secondaryContainer = Color(0xFFD5EEFF),
    tertiary = Color(0xFF6B4CD6),
    background = Color(0xFFF6F8FC),
    surface = Color(0xFFF6F8FC),
    surfaceVariant = Color(0xFFE6EBF5),
    onSurfaceVariant = Color(0xFF46506A),
    surfaceContainerLow = Color(0xFFF0F3FA),
    surfaceContainer = Color(0xFFEAEFF8),
    surfaceContainerHigh = Color(0xFFE3E9F5),
    surfaceContainerHighest = Color(0xFFDDE4F2),
    outlineVariant = Color(0xFFCAD2E3),
)

private val base = Typography()

private val ZafiroTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 24.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
)

/** Text style helper for the gradient wordmark. */
fun gradientTitle(style: TextStyle): TextStyle = style.copy(brush = ZafiroColors.brand)

@Composable
fun GrokBotTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ZafiroTypography,
        content = content,
    )
}
