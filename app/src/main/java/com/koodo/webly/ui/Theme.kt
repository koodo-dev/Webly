package com.koodo.webly.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.koodo.webly.R
import com.koodo.webly.data.AppTheme

private val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_medium, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold),
)

private val Tajawal = FontFamily(Font(R.font.tajawal_bold, FontWeight.Bold))

object WeblyDesign {
    val navy = Color(0xFF041D52)
    val paper = Color(0xFFFBFCFE)
    val splashCaption = Color(0xFF61718C)
    val white = Color.White
    val page = 20.dp
    val small = 8.dp
    val chip = 4.dp
    val gap = 12.dp
    val textGap = 6.dp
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
    val splashCreditBottom = 34.dp
    val blueTint = Color(0xFFE2EEFF)
    val splashSignature = TextStyle(
        fontFamily = Cairo, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 30.sp,
    )
    val pill = CircleShape
    val sitePalette = listOf(
        0xFF041D52, 0xFF143875, 0xFF2054A3, 0xFF2675BE, 0xFF007F95, 0xFF087752,
        0xFF527359, 0xFF8E522E, 0xFFAA4141, 0xFF9F3B66, 0xFF546785, 0xFF182437,
    ).map(Long::toInt)
}

private val Light = lightColorScheme(
    primary = WeblyDesign.navy, onPrimary = WeblyDesign.white,
    primaryContainer = WeblyDesign.blueTint, onPrimaryContainer = WeblyDesign.navy,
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
    inverseSurface = Color(0xFF292E39), inverseOnSurface = Color(0xFFEDF2F8),
    inversePrimary = Color(0xFFBED5F7), error = Color(0xFFA82936),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB7CCEE), onPrimary = Color(0xFF182331),
    primaryContainer = Color(0xFF303C4C), onPrimaryContainer = Color(0xFFDEE9F8),
    secondary = Color(0xFFC3CDD9), onSecondary = Color(0xFF272F39),
    secondaryContainer = Color(0xFF323943), onSecondaryContainer = Color(0xFFE1E7EF),
    tertiary = Color(0xFFA1D7C2), onTertiary = Color(0xFF16352A),
    tertiaryContainer = Color(0xFF2B443C), onTertiaryContainer = Color(0xFFCDECDD),
    background = Color(0xFF181A1E), onBackground = Color(0xFFF1F2F4),
    surface = Color(0xFF181A1E), onSurface = Color(0xFFF1F2F4),
    surfaceVariant = Color(0xFF30343B), onSurfaceVariant = Color(0xFFBDC2CA),
    surfaceContainerLowest = Color(0xFF202226), surfaceContainerLow = Color(0xFF24272B),
    surfaceContainer = Color(0xFF292C31), surfaceContainerHigh = Color(0xFF30343A),
    surfaceContainerHighest = Color(0xFF373B42),
    outline = Color(0xFF81858E), outlineVariant = Color(0xFF40444B),
    inverseSurface = Color(0xFFE9EBEF), inverseOnSurface = Color(0xFF24272D),
    inversePrimary = Color(0xFF385479),
    error = Color(0xFFFFB3BB), onError = Color(0xFF520F1C),
    errorContainer = Color(0xFF51282E), onErrorContainer = Color(0xFFFFDBDE),
)

private fun style(size: Int, weight: FontWeight, line: Int) =
    TextStyle(fontFamily = Cairo, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun weblyType(arabic: Boolean): Typography {
    fun text(size: Int, weight: FontWeight, line: Int): TextStyle {
        val base = style(size, weight, line)
        return if (arabic) {
            // Tajawal's marks can extend beyond its nominal ascent and descent.
            base.copy(
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            )
        } else base
    }
    return Typography(
        displaySmall = text(34, FontWeight.ExtraBold, 44),
        headlineLarge = text(30, FontWeight.ExtraBold, 40),
        headlineMedium = text(26, FontWeight.Bold, 36),
        headlineSmall = text(22, FontWeight.Bold, 32),
        titleLarge = text(21, FontWeight.Bold, 30),
        titleMedium = text(17, FontWeight.SemiBold, 26),
        titleSmall = text(15, FontWeight.Bold, 22),
        bodyLarge = text(16, FontWeight.Normal, 25),
        bodyMedium = text(14, FontWeight.Normal, 22),
        bodySmall = text(12, FontWeight.Normal, 19),
        labelLarge = text(15, FontWeight.SemiBold, 22),
        labelMedium = text(13, FontWeight.SemiBold, 19),
        labelSmall = text(12, FontWeight.SemiBold, 17),
    )
}

private val WeblyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun weblyActionColors() = androidx.compose.material3.ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
)

@Composable
fun WeblyTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val dark = when (theme) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val typography = remember(arabic) { weblyType(arabic) }
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = typography,
        shapes = WeblyShapes,
        content = content,
    )
}
