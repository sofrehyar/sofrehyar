package ir.sofrehyar.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.sofrehyar.app.R

/** Tokens from the phase 2 design system board. Every text/background pair is ≥ 4.5:1. */
object Palette {
    val Green = Color(0xFF1F4D3A)
    val GreenPressed = Color(0xFF163A2B)
    val GreenSoft = Color(0xFFDCEBDF)
    val GreenChip = Color(0xFFBFE0C6)
    val Background = Color(0xFFFAF8F4)
    val Card = Color(0xFFFFFFFF)
    val Text = Color(0xFF2B2B28)
    val TextSecondary = Color(0xFF5F5E57)
    val Hint = Color(0xFF7A7568)
    val Border = Color(0xFFE6E2D9)
    /** Borders of inputs and unselected chips: ≥ 3:1 against white (WCAG 1.4.11). */
    val InputBorder = Color(0xFF8A857A)
    val Divider = Color(0xFFF1EFEA)
    val AmberBg = Color(0xFFFBEFD9)
    val AmberText = Color(0xFF5C3D00)
    val RedBg = Color(0xFFFCE8E6)
    val RedBorder = Color(0xFFF0C9C6)
    val RedText = Color(0xFF9B1C17)
    val BlueBg = Color(0xFFE8EEF7)
    val BlueText = Color(0xFF24477A)
}

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_extrabold, FontWeight.ExtraBold),
)

private fun style(size: Int, weight: FontWeight, line: Int) =
    TextStyle(fontFamily = Vazirmatn, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp)

/** Scale from the design board: page title 22, section 16, dish name 15, body 14, caption 12. */
private val AppTypography = Typography(
    headlineSmall = style(22, FontWeight.ExtraBold, 32),
    titleMedium = style(16, FontWeight.Bold, 24),
    titleSmall = style(15, FontWeight.Bold, 22),
    bodyLarge = style(14, FontWeight.Normal, 22),
    bodyMedium = style(14, FontWeight.Normal, 22),
    bodySmall = style(12, FontWeight.Normal, 18),
    labelLarge = style(14, FontWeight.Medium, 20),
    labelMedium = style(12, FontWeight.Medium, 16),
    labelSmall = style(12, FontWeight.Normal, 16),
)

private val AppColors = lightColorScheme(
    primary = Palette.Green,
    onPrimary = Color.White,
    primaryContainer = Palette.GreenSoft,
    onPrimaryContainer = Palette.Green,
    secondaryContainer = Palette.GreenSoft,
    onSecondaryContainer = Palette.Green,
    background = Palette.Background,
    onBackground = Palette.Text,
    surface = Palette.Background,
    onSurface = Palette.Text,
    surfaceVariant = Palette.Card,
    onSurfaceVariant = Palette.TextSecondary,
    surfaceContainer = Palette.Card,
    surfaceContainerHigh = Palette.Card,
    surfaceContainerLow = Palette.Card,
    outline = Palette.Border,
    outlineVariant = Palette.Divider,
    error = Palette.RedText,
    errorContainer = Palette.RedBg,
    onErrorContainer = Palette.RedText,
)

private val AppShapes = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
)

/** The app is Persian only, so layout is always right-to-left whatever the device language. */
@Composable
fun SofrehyarTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = AppColors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
