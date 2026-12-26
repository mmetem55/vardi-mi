package com.mmetem55.vardimi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials

/** Shared HazeState provided by App.kt so floating bars/overlays can blur scrolling content behind them. */
val LocalHazeState = compositionLocalOf<HazeState?> { null }

/** Height reserved by the floating/bottom navigation bar so scrollable content & map overlays never get trapped behind it. */
val LocalNavBarHeight = compositionLocalOf { 0.dp }

/**
 * Applies a crisp M3-tinted frosted glass surface using Haze 2.2.0 when [LocalHazeState] is active,
 * falling back to a clean opaque surface with a subtle hairline border when glass is disabled.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    blurDp: Dp = 24.dp,
    borderWidth: Dp = 1.dp,
): Modifier {
    val cs = MaterialTheme.colorScheme
    val hazeState = LocalHazeState.current
    val base = if (hazeState != null) {
        val thin = HazeMaterials.thin()
        val style = remember(thin, blurDp) {
            thin.then {
                blurRadius(blurDp)
                noiseFactor(0.02f)
            }
        }
        this
            .clip(shape)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = style,
            )
            .background(containerColor.copy(alpha = 0.62f))
    } else {
        this
            .clip(shape)
            .background(containerColor)
    }
    val rim = if (hazeState != null) {
        Brush.verticalGradient(
            listOf(
                cs.primary.copy(alpha = 0.24f),
                cs.onSurface.copy(alpha = 0.10f),
            )
        )
    } else {
        androidx.compose.ui.graphics.SolidColor(cs.outlineVariant.copy(alpha = 0.35f))
    }
    return base.border(borderWidth, rim, shape)
}
