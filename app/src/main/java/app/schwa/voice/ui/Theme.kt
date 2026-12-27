@file:OptIn(ExperimentalTextApi::class)

package app.schwa.voice.ui

import android.graphics.Color.TRANSPARENT
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.schwa.voice.R
import app.schwa.voice.data.ThemeChoice

// The accent is kept for the microphone and for progress.
private val Light = lightColorScheme(
    primary = Color(0xFFB4523F),
    onPrimary = Color(0xFFFFFBF4),
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF26221C),
    surface = Color(0xFFF7F3EA),
    onSurface = Color(0xFF26221C),
    onSurfaceVariant = Color(0xFF6B6357),
    surfaceContainer = Color(0xFFEFE9DC),
    surfaceContainerHigh = Color(0xFFFFFCF6),
    outline = Color(0xFFB9AF9E),
    outlineVariant = Color(0xFFE0D8C8),
    error = Color(0xFF9C2F2F),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFD9745D),
    onPrimary = Color(0xFF1F120E),
    background = Color(0xFF1A1815),
    onBackground = Color(0xFFEFE9DD),
    surface = Color(0xFF1A1815),
    onSurface = Color(0xFFEFE9DD),
    onSurfaceVariant = Color(0xFFA89F90),
    surfaceContainer = Color(0xFF24211C),
    surfaceContainerHigh = Color(0xFF2A2721),
    outline = Color(0xFF5F584C),
    outlineVariant = Color(0xFF37322A),
    error = Color(0xFFE58A80),
)

private fun variable(font: Int, vararg weights: Int) = FontFamily(
    weights.map {
        Font(font, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

val Serif = variable(R.font.literata, 400, 500)
val Sans = variable(R.font.hanken_grotesk, 400, 500, 600)

private fun serif(size: Int, line: Int) =
    TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.3).sp)

private fun sans(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displaySmall = serif(38, 44),
    headlineMedium = serif(29, 36),
    titleLarge = serif(21, 28),
    titleMedium = sans(17, 24, FontWeight.Medium),
    bodyLarge = sans(17, 26),
    bodyMedium = sans(15, 22),
    bodySmall = sans(13, 18),
    labelLarge = sans(16, 22, FontWeight.Medium),
    labelMedium = sans(14, 20, FontWeight.Medium),
)

@Composable
fun AppTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val dark = when (choice) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, dark) {
        // Clear bars, so the app's own background shows behind Android's buttons.
        val bars = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
        activity?.enableEdgeToEdge(bars, bars)
    }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = Type,
        content = content,
    )
}
