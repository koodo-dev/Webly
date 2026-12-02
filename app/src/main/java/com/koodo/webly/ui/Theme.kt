package com.koodo.webly.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.koodo.webly.R
import com.koodo.webly.data.AppTheme

/** Cairo: a modern typeface with Arabic and Latin, bundled with the app. */
val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold),
)

object WeblyDesign {
    val navy = Color(0xFF041D52)
    val paper = Color(0xFFFBFCFE)
    val splashCaption = Color(0xFF61718C)
    val white = Color.White
    val page = 20.dp
    val small = 8.dp
    val chip = 4.dp
    val gap = 12.dp
    val section = 24.dp
    val tile = 16.dp
    val compactIcon = 18.dp
    val touch = 48.dp
    val action = 56.dp
    val shadow = 2.dp
    val hairline = 1.dp
    val gridMinimum = 148.dp
    val wordmarkWidth = 100.dp
    val splashMaxWidth = 360.dp
    val wordmarkBackground = Color(0xFFE2EEFF)
    val pill = CircleShape
    val sitePalette = listOf(
        0xFF041D52, 0xFF143875, 0xFF2054A3, 0xFF2675BE, 0xFF007F95, 0xFF087752,
        0xFF527359, 0xFF8E522E, 0xFFAA4141, 0xFF9F3B66, 0xFF546785, 0xFF182437,
    ).map(Long::toInt)
}

private val Light = lightColorScheme(
    primary = WeblyDesign.navy, onPrimary = WeblyDesign.white,
    primaryContainer = WeblyDesign.wordmarkBackground, onPrimaryContainer = WeblyDesign.navy,
    secondary = Color(0xFF285291), onSecondary = WeblyDesign.white,
    secondaryContainer = Color(0xFFE9F2FF), onSecondaryContainer = Color(0xFF102E60),
    tertiary = Color(0xFF00664F), onTertiary = WeblyDesign.white,
    tertiaryContainer = Color(0xFFD6F3EB), onTertiaryContainer = Color(0xFF064236),
    background = Color(0xFFF1F5FB), onBackground = Color(0xFF0E2240),
    surface = Color(0xFFF1F5FB), onSurface = Color(0xFF0E2240),
    surfaceVariant = Color(0xFFE6EEF9), onSurfaceVariant = Color(0xFF495D78),
    surfaceContainerLowest = WeblyDesign.white, surfaceContainerLow = Color(0xFFF8FBFF),
    surfaceContainer = Color(0xFFF0F5FD), surfaceContainerHigh = Color(0xFFEAF1FC),
    surfaceContainerHighest = Color(0xFFE0EAF8),
    outline = Color(0xFF7B8CAA), outlineVariant = Color(0xFFD9E4F3),
    error = Color(0xFFA82936),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB9D4FF), onPrimary = Color(0xFF09214A),
    primaryContainer = Color(0xFF203D70), onPrimaryContainer = Color(0xFFDFECFF),
    secondary = Color(0xFFC0D6F8), onSecondary = Color(0xFF142D54),
    secondaryContainer = Color(0xFF203555), onSecondaryContainer = Color(0xFFDDEAFF),
    tertiary = Color(0xFF89DCC7), onTertiary = Color(0xFF00382C),
    tertiaryContainer = Color(0xFF164B40), onTertiaryContainer = Color(0xFFD6F3EB),
    background = Color(0xFF0B1424), onBackground = Color(0xFFE5EEFC),
    surface = Color(0xFF0B1424), onSurface = Color(0xFFE5EEFC),
    surfaceVariant = Color(0xFF243754), onSurfaceVariant = Color(0xFFACBFD9),
    surfaceContainerLowest = Color(0xFF141F33), surfaceContainerLow = Color(0xFF18273D),
    surfaceContainer = Color(0xFF1B2A42), surfaceContainerHigh = Color(0xFF23354F),
    surfaceContainerHighest = Color(0xFF2B405D),
    outline = Color(0xFF8399B8), outlineVariant = Color(0xFF304562),
    error = Color(0xFFFFB3BB),
)

private fun style(size: Int, weight: FontWeight, line: Int) =
    TextStyle(fontFamily = Cairo, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val WeblyType = Typography(
    displaySmall = style(34, FontWeight.ExtraBold, 44),
    headlineLarge = style(30, FontWeight.ExtraBold, 40),
    headlineMedium = style(26, FontWeight.Bold, 36),
    headlineSmall = style(22, FontWeight.Bold, 32),
    titleLarge = style(21, FontWeight.Bold, 30),
    titleMedium = style(17, FontWeight.SemiBold, 26),
    titleSmall = style(15, FontWeight.Bold, 22),
    bodyLarge = style(16, FontWeight.Normal, 25),
    bodyMedium = style(14, FontWeight.Normal, 22),
    bodySmall = style(12, FontWeight.Normal, 19),
    labelLarge = style(15, FontWeight.SemiBold, 22),
    labelMedium = style(13, FontWeight.SemiBold, 19),
    labelSmall = style(12, FontWeight.SemiBold, 17),
)

private val WeblyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun weblyActionColors() = androidx.compose.material3.ButtonDefaults.buttonColors(
    containerColor = WeblyDesign.navy,
    contentColor = WeblyDesign.white,
)

@Composable
fun WeblyTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val dark = when (theme) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = WeblyType, shapes = WeblyShapes, content = content)
}
