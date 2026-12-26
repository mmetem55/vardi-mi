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
import androidx.compose.ui.graphics.SolidColor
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
 * Full live frosted glass surface powered by Haze 2.2.0 (HazeInput.Sources + HazeMaterials.thin()).
 * Falls back to a clean opaque Material 3 surface with a hairline border when glass is disabled.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    blurDp: Dp = 28.dp,
    tintAlpha: Float = 0.50f,
    borderWidth: Dp = 1.dp,
): Modifier {
    val cs = MaterialTheme.colorScheme
    val hazeState = LocalHazeState.current
    val base = if (hazeState != null) {
        val thin = HazeMaterials.thin()
        val style = remember(thin, blurDp, containerColor) {
            thin.then {
                blurRadius(blurDp)
                noiseFactor(0.03f)
                backgroundColor(containerColor)
            }
        }
        this
            .clip(shape)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = style,
            )
            .background(
                Brush.verticalGradient(
                    listOf(
                        containerColor.copy(alpha = (tintAlpha + 0.08f).coerceAtMost(0.95f)),
                        containerColor.copy(alpha = tintAlpha),
                    )
                )
            )
    } else {
        this
            .clip(shape)
            .background(containerColor)
    }
    val rim = if (hazeState != null) {
        Brush.verticalGradient(
            listOf(
                cs.primary.copy(alpha = 0.34f),
                cs.onSurface.copy(alpha = 0.14f),
                cs.onSurface.copy(alpha = 0.06f),
            )
        )
    } else {
        SolidColor(cs.outlineVariant.copy(alpha = 0.35f))
    }
    return base.border(borderWidth, rim, shape)
}

/**
 * Lightweight translucent glass styling for list cards and menu rows.
 * Avoids recursive blur inside hazeSource while keeping a cohesive frosted look when glass is ON
 * and a stark flat opaque look when glass is OFF.
 */
@Composable
fun Modifier.glassCard(
    shape: Shape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    borderWidth: Dp = 1.dp,
): Modifier {
    val cs = MaterialTheme.colorScheme
    val glassOn = LocalHazeState.current != null
    val fill = if (glassOn) {
        Brush.verticalGradient(
            listOf(
                cs.surfaceContainerHigh.copy(alpha = 0.78f),
                containerColor.copy(alpha = 0.68f),
            )
        )
    } else {
        SolidColor(containerColor)
    }
    val rim = if (glassOn) {
        Brush.verticalGradient(
            listOf(
                cs.primary.copy(alpha = 0.22f),
                cs.onSurface.copy(alpha = 0.08f),
            )
        )
    } else {
        SolidColor(cs.outlineVariant.copy(alpha = 0.22f))
    }
    return this
        .clip(shape)
        .background(fill)
        .border(borderWidth, rim, shape)
}

/**
 * Crisp translucent glass pill for floating map controls, badges, and callouts.
 * High-contrast 60 FPS over MapLibre GL tiles without recursive blur cost.
 */
@Composable
fun Modifier.glassPill(
    shape: Shape,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    borderWidth: Dp = 1.dp,
): Modifier {
    val cs = MaterialTheme.colorScheme
    val glassOn = LocalHazeState.current != null
    val fill = if (glassOn) {
        Brush.verticalGradient(
            listOf(
                containerColor.copy(alpha = 0.84f),
                containerColor.copy(alpha = 0.70f),
            )
        )
    } else {
        SolidColor(containerColor)
    }
    val rim = if (glassOn) {
        Brush.verticalGradient(
            listOf(
                cs.primary.copy(alpha = 0.30f),
                cs.onSurface.copy(alpha = 0.14f),
            )
        )
    } else {
        SolidColor(cs.outlineVariant.copy(alpha = 0.30f))
    }
    return this
        .clip(shape)
        .background(fill)
        .border(borderWidth, rim, shape)
}
