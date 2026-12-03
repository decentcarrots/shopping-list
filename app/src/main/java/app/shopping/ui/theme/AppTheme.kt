package app.shopping.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class AppColors(
    val background: Color,
    val text: Color,
) {
    /** Secondary text: the text colour at ~60% alpha. */
    val secondary: Color get() = text.copy(alpha = 0.6f)
    val divider: Color get() = text.copy(alpha = 0.16f)
    val isDark: Boolean get() = Contrast.isDark(background.toArgbLong())
}

fun Color.toArgbLong(): Long {
    val a = (alpha * 255 + 0.5f).toInt().toLong()
    val r = (red * 255 + 0.5f).toInt().toLong()
    val g = (green * 255 + 0.5f).toInt().toLong()
    val b = (blue * 255 + 0.5f).toInt().toLong()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

val LocalAppColors = staticCompositionLocalOf { AppColors(Color.Black, Color.White) }

/** System animator duration scale (0 when animations are turned off). */
val LocalMotionScale = staticCompositionLocalOf { 1f }

/** Scales a duration by the system setting; 0 when animations are off. */
fun Float.ms(base: Int): Int = (base * this).toInt()

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Normal, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 21.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
)

@Composable
fun AppTheme(background: Long, text: Long, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scale = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    val bg by animateColorAsState(Color(background), tween(scale.ms(300)), label = "bg")
    val fg by animateColorAsState(Color(text), tween(scale.ms(300)), label = "fg")
    val colors = AppColors(bg, fg)
    val base = if (colors.isDark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = fg, onPrimary = bg, secondary = fg, onSecondary = bg, tertiary = fg,
        background = bg, onBackground = fg, surface = bg, onSurface = fg,
        surfaceVariant = bg, onSurfaceVariant = colors.secondary, surfaceTint = Color.Transparent,
        surfaceContainer = bg, surfaceContainerHigh = bg, surfaceContainerHighest = bg,
        surfaceContainerLow = bg, surfaceContainerLowest = bg, surfaceBright = bg, surfaceDim = bg,
        outline = colors.secondary, outlineVariant = colors.divider, error = fg, onError = bg,
        inverseSurface = fg, inverseOnSurface = bg, scrim = bg.copy(alpha = 0.6f),
    )
    CompositionLocalProvider(LocalAppColors provides colors, LocalMotionScale provides scale) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
