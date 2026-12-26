package com.mmetem55.vardimi.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.mmetem55.vardimi.data.UiPrefs

// Prytinq tonal palette (seed #0073E6) for devices without dynamic colour.
private val LightColors = lightColorScheme(
    primary = Color(0xFF0061A4), onPrimary = Color.White, primaryContainer = Color(0xFFD1E4FF), onPrimaryContainer = Color(0xFF001D36),
    secondary = Color(0xFF4F6354), onSecondary = Color.White, secondaryContainer = Color(0xFFD1E8D4), onSecondaryContainer = Color(0xFF384B3D),
    tertiary = Color(0xFF6D5E0F), onTertiary = Color.White, tertiaryContainer = Color(0xFFF8E287), onTertiaryContainer = Color(0xFF544600),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF690005),
    background = Color.White, onBackground = Color(0xFF1A1C1E), surface = Color.White, onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFDFE2EB), onSurfaceVariant = Color(0xFF43474E), outline = Color(0xFF73777F),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FCAFF), onPrimary = Color(0xFF00497A), primaryContainer = Color(0xFF00497A), onPrimaryContainer = Color(0xFFD1E4FF),
    secondary = Color(0xFFB5CCB9), onSecondary = Color(0xFF384B3D), secondaryContainer = Color(0xFF384B3D), onSecondaryContainer = Color(0xFFD1E8D4),
    tertiary = Color(0xFFDBC66C), onTertiary = Color(0xFF544600), tertiaryContainer = Color(0xFF544600), onTertiaryContainer = Color(0xFFF8E287),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF690005), onErrorContainer = Color(0xFFFFDAD6),
    background = Color.Black, onBackground = Color(0xFFE2E2E6), surface = Color.Black, onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF43474E), onSurfaceVariant = Color(0xFFC3C7CF), outline = Color(0xFF8D9199),
)

private val Typo = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = (-0.15).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalDark = staticCompositionLocalOf { false }

private fun hsl(h: Float, s: Float, l: Float) = Color.hsl(((h % 360f) + 360f) % 360f, s, l)

/** A full Material 3 scheme from one hue (hand-tuned tones, same recipe for every palette). */
private fun schemeFrom(h: Float, k: Float, dark: Boolean, amoled: Boolean): ColorScheme {
    fun hsl(h: Float, s: Float, l: Float) = Color.hsl(((h % 360f) + 360f) % 360f, (s * k).coerceIn(0f, 1f), l)
    return if (!dark) lightColorScheme(
    primary = hsl(h, .62f, .40f), onPrimary = Color.White, primaryContainer = hsl(h, .85f, .90f), onPrimaryContainer = hsl(h, .80f, .14f),
    secondary = hsl(h, .22f, .38f), onSecondary = Color.White, secondaryContainer = hsl(h, .35f, .90f), onSecondaryContainer = hsl(h, .30f, .14f),
    tertiary = hsl(h + 55, .45f, .36f), onTertiary = Color.White, tertiaryContainer = hsl(h + 55, .65f, .88f), onTertiaryContainer = hsl(h + 55, .60f, .14f),
    background = Color.White, onBackground = hsl(h, .10f, .10f), surface = Color.White, onSurface = hsl(h, .10f, .10f),
    surfaceVariant = hsl(h, .15f, .90f), onSurfaceVariant = hsl(h, .10f, .30f), outline = hsl(h, .08f, .46f), outlineVariant = hsl(h, .12f, .80f),
    surfaceContainerLowest = Color.White, surfaceContainerLow = hsl(h, .18f, .96f), surfaceContainer = hsl(h, .18f, .94f), surfaceContainerHigh = hsl(h, .18f, .92f), surfaceContainerHighest = hsl(h, .18f, .90f),
) else darkColorScheme(
    primary = hsl(h, .80f, .80f), onPrimary = hsl(h, .80f, .18f), primaryContainer = hsl(h, .55f, .28f), onPrimaryContainer = hsl(h, .85f, .90f),
    secondary = hsl(h, .30f, .78f), onSecondary = hsl(h, .30f, .18f), secondaryContainer = hsl(h, .22f, .26f), onSecondaryContainer = hsl(h, .35f, .90f),
    tertiary = hsl(h + 55, .55f, .78f), onTertiary = hsl(h + 55, .55f, .16f), tertiaryContainer = hsl(h + 55, .45f, .26f), onTertiaryContainer = hsl(h + 55, .65f, .90f),
    background = if (amoled) Color.Black else hsl(h, .10f, .08f), onBackground = hsl(h, .08f, .90f),
    surface = if (amoled) Color.Black else hsl(h, .10f, .08f), onSurface = hsl(h, .08f, .90f),
    surfaceVariant = hsl(h, .10f, .22f), onSurfaceVariant = hsl(h, .12f, .78f), outline = hsl(h, .08f, .58f), outlineVariant = hsl(h, .10f, .28f),
    surfaceContainerLowest = if (amoled) Color.Black else hsl(h, .10f, .06f),
    surfaceContainerLow = if (amoled) Color(0xFF0F1013) else hsl(h, .10f, .11f), surfaceContainer = if (amoled) Color(0xFF15171B) else hsl(h, .10f, .13f),
    surfaceContainerHigh = if (amoled) Color(0xFF1D1F24) else hsl(h, .10f, .17f), surfaceContainerHighest = if (amoled) Color(0xFF26282E) else hsl(h, .10f, .21f),
)
}

/** Light / dark / system, wallpaper colours (Android 12+) or one of the palettes, AMOLED black or dark grey. Set in Settings > Appearance. */
@Composable
fun VardiTheme(content: @Composable () -> Unit) {
    val mode by UiPrefs.themeMode.collectAsState(); val amoled by UiPrefs.amoled.collectAsState(); val pal by UiPrefs.palette.collectAsState()
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val scheme = if (pal == 0 && Build.VERSION.SDK_INT >= 31) {
        val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        if (dark && amoled) d.copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color(0xFF0F1013), surfaceContainer = Color(0xFF15171B), surfaceContainerHigh = Color(0xFF1D1F24), surfaceContainerHighest = Color(0xFF26282E), outlineVariant = Color(0xFF2B2E35)) else if (!dark) d.copy(background = Color.White, surface = Color.White) else d
    } else UiPrefs.PALETTES[(if (pal == 0) 1 else pal).coerceIn(1, UiPrefs.PALETTES.size) - 1].let { (h, k) -> schemeFrom(h, k, dark, amoled) }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val w = (view.context as Activity).window
        WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
    CompositionLocalProvider(LocalDark provides dark) { MaterialTheme(colorScheme = scheme, typography = Typo, shapes = ExpressiveShapes, content = content) }
}
