package app.tempotimer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.tempotimer.R
import app.tempotimer.model.Phase
import app.tempotimer.model.ThemeMode

/*
 * "Dojo" look: charcoal ground, white text, one red accent (a belt / seal-stamp red),
 * Barlow for text and Barlow Condensed for numbers and headings. Light mode is the same
 * idea on paper white. Fonts: SIL Open Font License, see docs/licenses/Barlow-OFL.txt.
 */

/** Body text. */
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_semibold, FontWeight.Bold),
)

/** Numbers, titles and the run screen. */
val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.Normal),
    Font(R.font.barlow_condensed_semibold, FontWeight.Medium),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

/** Text style for digits that change every second: tabular figures so they don't jiggle. */
val Digits = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")

private val Red = Color(0xFFE53935)
private val RedLight = Color(0xFFD32F2F)
private val Gold = Color(0xFFFFC145)

private val DarkScheme = darkColorScheme(
    primary = Red, onPrimary = Color.White,
    primaryContainer = Color(0xFF4A1715), onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFBDBDBD), onSecondary = Color(0xFF121212),
    secondaryContainer = Color(0xFF3A1C1B), onSecondaryContainer = Color.White,
    tertiary = Gold, onTertiary = Color(0xFF241A00),
    background = Color(0xFF121212), onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF121212), onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF242424), onSurfaceVariant = Color(0xFFA9A9A9),
    surfaceContainerLowest = Color(0xFF0C0C0C), surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1D1D1D), surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF303030),
    outline = Color(0xFF5C5C5C), outlineVariant = Color(0xFF2E2E2E),
    error = Color(0xFFFF6B66), onError = Color(0xFF2B0000),
    inverseSurface = Color(0xFFF2F2F2), inverseOnSurface = Color(0xFF121212),
)

private val LightScheme = lightColorScheme(
    primary = RedLight, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6), onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF555555), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3E0), onSecondaryContainer = Color(0xFF141414),
    tertiary = Color(0xFF8A6100), onTertiary = Color.White,
    background = Color(0xFFF7F6F3), onBackground = Color(0xFF141414),
    surface = Color(0xFFF7F6F3), onSurface = Color(0xFF141414),
    surfaceVariant = Color(0xFFEDEBE7), onSurfaceVariant = Color(0xFF5E5E5E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFCFBF9),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFF0EEEA),
    surfaceContainerHighest = Color(0xFFE8E6E1),
    outline = Color(0xFFB5B2AC), outlineVariant = Color(0xFFE3E0DA),
    error = Color(0xFFC62828), onError = Color.White,
)

/** Colours Material has no slot for. */
@Immutable
data class ExtraColors(val done: Color, val onDone: Color, val doneRow: Color, val warmup: Color, val drop: Color)

private val DarkExtra = ExtraColors(
    done = Color(0xFF43A047), onDone = Color.White, doneRow = Color(0xFF1B2A1C),
    warmup = Color(0xFFFFA726), drop = Color(0xFF64B5F6),
)
private val LightExtra = ExtraColors(
    done = Color(0xFF2E7D32), onDone = Color.White, doneRow = Color(0xFFE6F2E6),
    warmup = Color(0xFFE65100), drop = Color(0xFF1565C0),
)
private val LocalExtra = staticCompositionLocalOf { DarkExtra }

/**
 * Short names for the theme colours used across screens, so screens never hard-code a colour.
 * Everything follows dark/light automatically.
 */
object Dojo {
    private val c: ColorScheme @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme
    /** Screen background. */
    val bg: Color @Composable @ReadOnlyComposable get() = c.background
    /** Cards and rows sitting on the background. */
    val card: Color @Composable @ReadOnlyComposable get() = c.surfaceContainer
    /** Raised elements inside cards (inputs, chips). */
    val raised: Color @Composable @ReadOnlyComposable get() = c.surfaceContainerHigh
    val ink: Color @Composable @ReadOnlyComposable get() = c.onBackground
    val muted: Color @Composable @ReadOnlyComposable get() = c.onSurfaceVariant
    val line: Color @Composable @ReadOnlyComposable get() = c.outlineVariant
    val accent: Color @Composable @ReadOnlyComposable get() = c.primary
    val onAccent: Color @Composable @ReadOnlyComposable get() = c.onPrimary
    /** Gold: attention without alarm (unsaved changes, the Finish button). */
    val highlight: Color @Composable @ReadOnlyComposable get() = c.tertiary
    val onHighlight: Color @Composable @ReadOnlyComposable get() = c.onTertiary
    val danger: Color @Composable @ReadOnlyComposable get() = c.error
    val done: Color @Composable @ReadOnlyComposable get() = LocalExtra.current.done
    val onDone: Color @Composable @ReadOnlyComposable get() = LocalExtra.current.onDone
    val doneRow: Color @Composable @ReadOnlyComposable get() = LocalExtra.current.doneRow
    val warmup: Color @Composable @ReadOnlyComposable get() = LocalExtra.current.warmup
    val drop: Color @Composable @ReadOnlyComposable get() = LocalExtra.current.drop
}

/** Colours for superset groups (A, B, C...), readable on both grounds. */
val GroupColors = listOf(
    Color(0xFFFFA726), Color(0xFF26A69A), Color(0xFFAB47BC), Color(0xFF42A5F5), Color(0xFFEC407A), Color(0xFF9CCC65),
)

/** Background colour for each phase on the run screen: deep, saturated, white text on all. */
fun Phase.color(): Color = when (this) {
    Phase.PREPARE -> Color(0xFF2E7D32)
    Phase.WORK -> Color(0xFFC62828)
    Phase.REST -> Color(0xFF1565C0)
    Phase.REST_BETWEEN_SETS -> Color(0xFF00695C)
    Phase.COOL_DOWN -> Color(0xFF5E35B1)
    Phase.PAUSE -> Color(0xFF37474F)
    Phase.FINISH -> Color(0xFF1E1E1E)
}

fun Color.darker(amount: Float = 0.25f): Color = lerp(this, Color.Black, amount)

private fun typography(): Typography {
    val base = Typography()
    // Barlow is already open; Material's default extra letter-spacing makes it look loose.
    fun TextStyle.body() = copy(fontFamily = Barlow, letterSpacing = 0.sp)
    fun TextStyle.display() = copy(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    return Typography(
        displayLarge = base.displayLarge.display(), displayMedium = base.displayMedium.display(),
        displaySmall = base.displaySmall.display(), headlineLarge = base.headlineLarge.display(),
        headlineMedium = base.headlineMedium.display(), headlineSmall = base.headlineSmall.display(),
        titleLarge = base.titleLarge.display().copy(fontSize = 26.sp),
        titleMedium = base.titleMedium.body().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.body().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.body(), bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.body().copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        labelMedium = base.labelMedium.body().copy(fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.body().copy(fontWeight = FontWeight.Medium),
    )
}

private val AppTypography = typography()

@Composable
fun TempoTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = AppTypography, content = content)
    }
}
