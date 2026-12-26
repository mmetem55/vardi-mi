package com.mmetem55.vardimi.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.rememberDynamicColorScheme
import com.mmetem55.vardimi.data.UiPrefs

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

/** Apply Vardi mi?'s crisp AMOLED tonal surface ladder on dark themes. */
private fun ColorScheme.withAmoledSurfaces(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0F1013),
    surfaceContainer = Color(0xFF15171B),
    surfaceContainerHigh = Color(0xFF1D1F24),
    surfaceContainerHighest = Color(0xFF26282E),
    outlineVariant = Color(0xFF2B2E35),
)

/** Light / dark / system, wallpaper colours (Android 12+) or MaterialKolor 6 HCT Expressive palettes, AMOLED black or dark grey. Set in Settings > Appearance. */
@Composable
fun VardiTheme(content: @Composable () -> Unit) {
    val mode by UiPrefs.themeMode.collectAsState(); val amoled by UiPrefs.amoled.collectAsState(); val pal by UiPrefs.palette.collectAsState()
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val (h, k) = UiPrefs.PALETTES[(if (pal == 0) 1 else pal).coerceIn(1, UiPrefs.PALETTES.size) - 1]
    val seedColor = remember(h, k) { hsl(h, (0.72f * k).coerceIn(0f, 1f), 0.50f) }
    val kolorScheme = rememberDynamicColorScheme(
        seedColor = seedColor,
        isDark = dark,
        isAmoled = dark && amoled,
        style = PaletteStyle.Expressive,
    )
    val scheme = if (pal == 0 && Build.VERSION.SDK_INT >= 31) {
        val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        if (dark && amoled) d.withAmoledSurfaces() else if (!dark) d.copy(background = Color.White, surface = Color.White) else d
    } else {
        if (dark && amoled) kolorScheme.withAmoledSurfaces() else if (!dark) kolorScheme.copy(background = Color.White, surface = Color.White) else kolorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val w = (view.context as Activity).window
        WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
    CompositionLocalProvider(LocalDark provides dark) { MaterialTheme(colorScheme = scheme, typography = Typo, shapes = ExpressiveShapes, content = content) }
}
