package ing.paperclip.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ing.paperclip.mobile.core.model.ThemeMode

/**
 * Paperclip v0.4 · Paperclip Blue semantic palette grounded in upstream DESIGN.md.
 */
object PaperclipColors {
    val LivenessBlue = Color(0xFF2563EB)
    val Success = Color(0xFF10B981)
    val Warning = Color(0xFFF59E0B)
    val HighOrange = Color(0xFFF97316)
    val ReviewViolet = Color(0xFF8B5CF6)
    val Destructive = Color(0xFFEF4444)

    // Dark surfaces
    val DarkRail = Color(0xFF18181B)
    val DarkBg = Color(0xFF212220)
    val DarkCard = Color(0xFF272826)
    val DarkElevated = Color(0xFF30322E)
    val DarkBorder = Color(0xFF3A3C38)
    val DarkFg = Color(0xFFF4F4F2)
    val DarkMuted = Color(0xFFA1A1AA)

    // Light surfaces
    val LightRail = Color(0xFFF5F5F3)
    val LightBg = Color(0xFFFFFFFF)
    val LightCard = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFF3F4F2)
    val LightBorder = Color(0xFFE4E4E0)
    val LightFg = Color(0xFF21221F)
    val LightMuted = Color(0xFF6B7280)
}

data class PaperclipExtraColors(
    val rail: Color,
    val border: Color,
    val muted: Color,
    val elevated: Color,
    val liveBlue: Color = PaperclipColors.LivenessBlue,
    val success: Color = PaperclipColors.Success,
    val warning: Color = PaperclipColors.Warning,
    val highOrange: Color = PaperclipColors.HighOrange,
    val review: Color = PaperclipColors.ReviewViolet,
    val destructive: Color = PaperclipColors.Destructive,
    val isDark: Boolean = true,
)

val LocalPaperclipColors = staticCompositionLocalOf {
    PaperclipExtraColors(
        rail = PaperclipColors.DarkRail,
        border = PaperclipColors.DarkBorder,
        muted = PaperclipColors.DarkMuted,
        elevated = PaperclipColors.DarkElevated,
        isDark = true,
    )
}

private val DarkScheme = darkColorScheme(
    primary = PaperclipColors.DarkFg,
    onPrimary = PaperclipColors.DarkRail,
    primaryContainer = PaperclipColors.LivenessBlue,
    onPrimaryContainer = Color.White,
    secondary = PaperclipColors.LivenessBlue,
    onSecondary = Color.White,
    background = PaperclipColors.DarkBg,
    onBackground = PaperclipColors.DarkFg,
    surface = PaperclipColors.DarkCard,
    onSurface = PaperclipColors.DarkFg,
    surfaceVariant = PaperclipColors.DarkElevated,
    onSurfaceVariant = PaperclipColors.DarkMuted,
    outline = PaperclipColors.DarkBorder,
    error = PaperclipColors.Destructive,
    onError = Color.White,
)

private val LightScheme = lightColorScheme(
    primary = PaperclipColors.LightFg,
    onPrimary = Color.White,
    primaryContainer = PaperclipColors.LivenessBlue,
    onPrimaryContainer = Color.White,
    secondary = PaperclipColors.LivenessBlue,
    onSecondary = Color.White,
    background = PaperclipColors.LightBg,
    onBackground = PaperclipColors.LightFg,
    surface = PaperclipColors.LightCard,
    onSurface = PaperclipColors.LightFg,
    surfaceVariant = PaperclipColors.LightElevated,
    onSurfaceVariant = PaperclipColors.LightMuted,
    outline = PaperclipColors.LightBorder,
    error = PaperclipColors.Destructive,
    onError = Color.White,
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif, letterSpacing = 0.2.sp),
)

@Composable
fun PaperclipTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val extra = if (useDark) {
        PaperclipExtraColors(
            rail = PaperclipColors.DarkRail,
            border = PaperclipColors.DarkBorder,
            muted = PaperclipColors.DarkMuted,
            elevated = PaperclipColors.DarkElevated,
            isDark = true,
        )
    } else {
        PaperclipExtraColors(
            rail = PaperclipColors.LightRail,
            border = PaperclipColors.LightBorder,
            muted = PaperclipColors.LightMuted,
            elevated = PaperclipColors.LightElevated,
            isDark = false,
        )
    }
    CompositionLocalProvider(LocalPaperclipColors provides extra) {
        MaterialTheme(
            colorScheme = if (useDark) DarkScheme else LightScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
