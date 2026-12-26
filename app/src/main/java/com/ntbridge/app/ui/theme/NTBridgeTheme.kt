package com.ntbridge.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object NTColors {
    val DeepVoid = Color(0xFF070B13)
    val GlassDarkSurface = Color(0xFF101828)
    val GlassDarkBorder = Color(0x3360A5FA)
    val CyanAccent = Color(0xFF38BDF8)
    val IndigoAccent = Color(0xFF818CF8)
    val EmeraldOk = Color(0xFF34D399)
    val AmberWarn = Color(0xFFFBBF24)
    val RoseError = Color(0xFFFB7185)
    val MutedSlate = Color(0xFF94A3B8)

    val LightBg = Color(0xFFF3F6FC)
    val GlassLightSurface = Color(0xFFFFFFFF)
    val GlassLightBorder = Color(0x220F172A)
}

private val DarkColors = darkColorScheme(
    primary = NTColors.CyanAccent,
    onPrimary = Color(0xFF031525),
    secondary = NTColors.IndigoAccent,
    background = NTColors.DeepVoid,
    surface = NTColors.GlassDarkSurface,
    surfaceVariant = Color(0xFF162135),
    onBackground = Color(0xFFE2E8F0),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = NTColors.MutedSlate,
    error = NTColors.RoseError,
    outline = NTColors.GlassDarkBorder,
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    secondary = Color(0xFF4F46E5),
    background = NTColors.LightBg,
    surface = NTColors.GlassLightSurface,
    surfaceVariant = Color(0xFFE6EDF8),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    error = Color(0xFFE11D48),
    outline = NTColors.GlassLightBorder,
)

private val NTTypography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace),
)

@Composable
fun NTBridgeTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = NTTypography,
        content = content
    )
}
