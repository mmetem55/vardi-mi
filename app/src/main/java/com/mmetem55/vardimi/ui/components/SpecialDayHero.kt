package com.mmetem55.vardimi.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.SpecialDays.Motif
import com.mmetem55.vardimi.data.SpecialDays.SpecialDay
import nl.dionsegijn.konfetti.compose.rememberReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@DrawableRes
fun specialDayIconRes(motif: Motif): Int = when (motif) {
    Motif.FIREWORKS -> R.drawable.ic_sd_yilbasi
    Motif.MONUMENT -> R.drawable.ic_sd_18_mart
    Motif.BALLOONS -> R.drawable.ic_sd_23_nisan
    Motif.SOLIDARITY -> R.drawable.ic_sd_1_mayis
    Motif.TORCH -> R.drawable.ic_sd_19_mayis
    Motif.BRIDGE -> R.drawable.ic_sd_15_temmuz
    Motif.VICTORY -> R.drawable.ic_sd_30_agustos
    Motif.REPUBLIC -> R.drawable.ic_sd_29_ekim
    Motif.INFINITY_0905 -> R.drawable.ic_sd_10_kasim
    Motif.LANTERNS -> R.drawable.ic_sd_ramazan
    Motif.CRESCENT_ARCH -> R.drawable.ic_sd_kurban
}

/**
 * Detailed vector backdrop drawn behind the Home hero on official Turkish special days.
 * Rule: whenever the Turkish crescent & star appears, it is drawn LAST (topmost Z-layer)
 * in a clean, unobstructed zone — no ray, leaf, balloon, tool, mast, or cable crosses it.
 */
@Composable
fun SpecialDayBackdrop(day: SpecialDay, modifier: Modifier = Modifier) {
    val reduceMotion = rememberReduceMotion()
    val pulse by if (!reduceMotion) {
        val inf = rememberInfiniteTransition(label = "sdPulse")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (day.isCommemoration) 5200 else 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sdFloat",
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val accent = Color(day.accentColor)
    val onBg = Color(day.onBgColor)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient glow behind right motif zone
        val glowCenter = Offset(w * 0.80f, h * 0.30f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = (if (day.isCommemoration) 0.14f else 0.24f) + pulse * 0.05f),
                    Color.Transparent,
                ),
                center = glowCenter,
                radius = w * 0.56f,
            ),
            radius = w * 0.56f,
            center = glowCenter,
        )

        when (day.motif) {
            Motif.REPUBLIC -> {
                val cPos = Offset(w * 0.77f, h * 0.28f)
                val cRad = h * 0.14f
                // Background rays start OUTSIDE the protective halo around the crescent & star
                drawRadiatingRaysOutside(
                    origin = Offset(w * 0.81f, h * 0.28f),
                    innerR = cRad * 2.15f,
                    outerR = w * 0.62f,
                    color = accent.copy(alpha = 0.09f + pulse * 0.03f),
                    count = 16,
                )
                drawCircle(
                    color = onBg.copy(alpha = 0.10f),
                    radius = cRad * 2.15f,
                    center = Offset(w * 0.81f, h * 0.28f),
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.40f + pulse * 0.20f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(cPos, cRad, onBg.copy(alpha = 0.26f))
            }

            Motif.VICTORY -> {
                val cPos = Offset(w * 0.77f, h * 0.27f)
                val cRad = h * 0.13f
                drawRadiatingRaysOutside(
                    origin = Offset(w * 0.81f, h * 0.27f),
                    innerR = cRad * 2.35f,
                    outerR = w * 0.60f,
                    color = accent.copy(alpha = 0.08f + pulse * 0.03f),
                    count = 14,
                )
                // Victory laurel arc sits generously below & outside the crescent halo
                drawWideLaurelArc(Offset(w * 0.81f, h * 0.27f), cRad * 2.25f, accent.copy(alpha = 0.22f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.28f + pulse * 0.14f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(cPos, cRad, onBg.copy(alpha = 0.26f))
            }

            Motif.TORCH -> {
                // 19 Mayıs: Iconic Bandırma Vapuru gliding on Black Sea waves below the crescent & star
                drawRadiatingRaysOutside(
                    origin = Offset(w * 0.80f, h * 0.24f),
                    innerR = h * 0.24f,
                    outerR = w * 0.56f,
                    color = accent.copy(alpha = 0.08f + pulse * 0.03f),
                    count = 12,
                )
                drawBandirmaShip(w, h, onBg.copy(alpha = 0.18f), accent.copy(alpha = 0.22f), pulse)
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(Offset(w * 0.77f, h * 0.22f), h * 0.12f, onBg.copy(alpha = 0.25f))
            }

            Motif.BALLOONS -> {
                // 23 Nisan: Glossy balloons strictly on the LEFT zone, crisp crescent & star strictly on the RIGHT
                drawBalloonsLeftZone(w, h, accent, onBg, pulse)
                drawSoftClouds(w, h, onBg.copy(alpha = 0.06f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.27f), h * 0.14f, onBg.copy(alpha = 0.25f))
            }

            Motif.FIREWORKS -> {
                drawFireworkBurst(Offset(w * 0.82f, h * 0.28f), h * 0.28f, accent.copy(alpha = 0.30f + pulse * 0.12f))
                drawFireworkBurst(Offset(w * 0.14f, h * 0.26f), h * 0.19f, onBg.copy(alpha = 0.18f + pulse * 0.08f))
                drawFireworkBurst(Offset(w * 0.56f, h * 0.16f), h * 0.13f, accent.copy(alpha = 0.22f + pulse * 0.10f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.34f + pulse * 0.16f))
            }

            Motif.SOLIDARITY -> {
                // 1 Mayıs: Smaller crossed wrench & hammer (alet edevat) on the lower-right, crescent clear above!
                drawRadiatingRaysOutside(
                    origin = Offset(w * 0.50f, h * 0.94f),
                    innerR = h * 0.18f,
                    outerR = w * 0.65f,
                    color = accent.copy(alpha = 0.07f + pulse * 0.02f),
                    count = 14,
                )
                drawToolsEmblem(Offset(w * 0.84f, h * 0.66f), h * 0.17f, onBg.copy(alpha = 0.18f), accent.copy(alpha = 0.24f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.21f), h * 0.11f, onBg.copy(alpha = 0.24f))
            }

            Motif.BRIDGE -> {
                drawDetailedBridge(w, h, onBg.copy(alpha = 0.16f), accent.copy(alpha = 0.32f + pulse * 0.12f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.19f), h * 0.11f, onBg.copy(alpha = 0.24f))
            }

            Motif.MONUMENT -> {
                drawRadiatingRaysOutside(
                    origin = Offset(w * 0.82f, h * 0.88f),
                    innerR = h * 0.12f,
                    outerR = w * 0.52f,
                    color = accent.copy(alpha = 0.07f),
                    count = 12,
                )
                drawCanakkaleMonument(w, h, onBg.copy(alpha = 0.18f))
                // ALWAYS topmost & unobstructed
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.20f), h * 0.11f, onBg.copy(alpha = 0.24f))
            }

            Motif.INFINITY_0905 -> {
                // 10 Kasım: Completely redesigned solemn Anıtkabir colonnade + thin mourning ribbon corner
                drawAnitkabir(w, h, onBg.copy(alpha = 0.17f), accent.copy(alpha = 0.14f))
                // Subtle diagonal mourning ribbon on far top-right edge
                val ribbon = Path().apply {
                    moveTo(w - 58.dp.toPx(), 0f)
                    lineTo(w - 42.dp.toPx(), 0f)
                    lineTo(w, 42.dp.toPx())
                    lineTo(w, 58.dp.toPx())
                    close()
                }
                drawPath(ribbon, color = Color.Black.copy(alpha = 0.48f))
            }

            Motif.LANTERNS -> {
                // Ramazan Bayramı: Islamic pointed arch lattice + ornate fanoos lanterns + Rub el Hizb stars
                drawIslamicOgeeArches(w, h, accent.copy(alpha = 0.10f))
                drawRubElHizb(Offset(w * 0.14f, h * 0.62f), 14.dp.toPx(), accent.copy(alpha = 0.16f))
                drawRubElHizb(Offset(w * 0.48f, h * 0.16f), 9.dp.toPx(), accent.copy(alpha = 0.20f + pulse * 0.08f))
                drawOrnateLantern(Offset(w * 0.80f, 0f), h * 0.16f, 1.0f, accent.copy(alpha = 0.28f + pulse * 0.10f), onBg.copy(alpha = 0.22f))
                drawOrnateLantern(Offset(w * 0.92f, 0f), h * 0.09f, 0.72f, onBg.copy(alpha = 0.20f + pulse * 0.06f), accent.copy(alpha = 0.24f))
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.28f + pulse * 0.14f))
                // ALWAYS topmost & unobstructed crescent on left
                drawTurkishCrescentStar(Offset(w * 0.15f, h * 0.23f), h * 0.12f, accent.copy(alpha = 0.26f))
            }

            Motif.CRESCENT_ARCH -> {
                // Kurban Bayramı: Detailed Ottoman Mosque (main dome + semi-domes + twin minarets w/ şerefe + cypresses) + Islamic motifs
                drawIslamicOgeeArches(w, h, accent.copy(alpha = 0.08f))
                drawRubElHizb(Offset(w * 0.18f, h * 0.22f), 11.dp.toPx(), accent.copy(alpha = 0.20f + pulse * 0.06f))
                drawRubElHizb(Offset(w * 0.46f, h * 0.14f), 7.dp.toPx(), onBg.copy(alpha = 0.16f))
                drawDetailedMosque(w, h, onBg.copy(alpha = 0.17f), accent.copy(alpha = 0.22f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.22f))
                // ALWAYS topmost & unobstructed crescent overhead
                drawTurkishCrescentStar(Offset(w * 0.77f, h * 0.20f), h * 0.12f, accent.copy(alpha = 0.26f))
            }
        }
    }
}

/**
 * Dedicated frosted banner pill sitting cleanly ABOVE the brand row so
 * the greeting text never crowds the "Vardı mı?" title.
 */
@Composable
fun SpecialDayBanner(day: SpecialDay, freeBadge: String? = null, modifier: Modifier = Modifier) {
    val accent = Color(day.accentColor)
    val onBg = Color(day.onBgColor)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(onBg.copy(alpha = if (day.isCommemoration) 0.11f else 0.15f))
            .border(1.dp, onBg.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.30f))
                    .border(1.dp, onBg.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(specialDayIconRes(day.motif)),
                    contentDescription = null,
                    tint = onBg,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = day.dateBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = accent,
                )
                Text(
                    text = day.heroGreeting,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = onBg.copy(alpha = 0.95f),
                    maxLines = 2,
                )
            }
        }
        if (freeBadge != null) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(onBg.copy(alpha = 0.18f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Filled.ConfirmationNumber, null, Modifier.size(13.dp), tint = onBg)
                Text(freeBadge, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = onBg)
            }
        }
    }
}

/**
 * Official Law 2893 Turkish Flag crescent & 5-pointed star.
 * Uses true PathOperation.Difference cutout and points the star straight LEFT (180°).
 */
private fun DrawScope.drawTurkishCrescentStar(center: Offset, outerRadius: Float, color: Color) {
    val outer = Path().apply { addOval(Rect(center = center, radius = outerRadius)) }
    val inner = Path().apply { addOval(Rect(center = Offset(center.x + outerRadius * 0.25f, center.y), radius = outerRadius * 0.80f)) }
    drawPath(Path.combine(PathOperation.Difference, outer, inner), color = color)

    val starCenter = Offset(center.x + outerRadius * 1.4167f, center.y)
    val starOuter = outerRadius * 0.50f
    val starInner = starOuter * 0.381966f
    val starPath = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) starOuter else starInner
        val a = (180.0 + i * 36.0) * PI / 180.0
        val px = starCenter.x + (r * cos(a)).toFloat()
        val py = starCenter.y + (r * sin(a)).toFloat()
        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
    }
    starPath.close()
    drawPath(starPath, color = color)
}

/** Draws sunrays starting strictly OUTSIDE innerR so the crescent & star remain 100% unobstructed. */
private fun DrawScope.drawRadiatingRaysOutside(origin: Offset, innerR: Float, outerR: Float, color: Color, count: Int) {
    val step = 360f / count
    for (i in 0 until count) {
        rotate(degrees = i * step, pivot = origin) {
            val ray = Path().apply {
                moveTo(origin.x - 3.dp.toPx(), origin.y - innerR)
                lineTo(origin.x + 3.dp.toPx(), origin.y - innerR)
                lineTo(origin.x + 11.dp.toPx(), origin.y - outerR)
                lineTo(origin.x - 11.dp.toPx(), origin.y - outerR)
                close()
            }
            drawPath(ray, color = color)
        }
    }
}

private fun DrawScope.drawWideLaurelArc(center: Offset, radius: Float, color: Color) {
    drawArc(
        color = color,
        startAngle = 14f,
        sweepAngle = 152f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = 1.8.dp.toPx()),
    )
    for (angle in listOf(28, 52, 76, 104, 128, 152)) {
        val rad = angle * PI / 180.0
        val p = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat())
        rotate(degrees = angle.toFloat() + 90f, pivot = p) {
            drawOval(color = color, topLeft = Offset(p.x - 2.dp.toPx(), p.y - 5.dp.toPx()), size = Size(4.dp.toPx(), 10.dp.toPx()))
        }
    }
}

/** 1 Mayıs: Compact crossed wrench & hammer (alet edevat), cleanly separated from the crescent & star. */
private fun DrawScope.drawToolsEmblem(center: Offset, r: Float, color: Color, accent: Color) {
    // Wrench angled +45°
    rotate(degrees = 45f, pivot = center) {
        drawRoundRect(
            color = color,
            topLeft = Offset(center.x - r * 0.14f, center.y - r * 0.85f),
            size = Size(r * 0.28f, r * 1.70f),
            cornerRadius = CornerRadius(r * 0.10f),
        )
        drawCircle(color = color, radius = r * 0.30f, center = Offset(center.x, center.y - r * 0.82f))
    }
    // Hammer angled -45°
    rotate(degrees = -45f, pivot = center) {
        drawRoundRect(
            color = accent,
            topLeft = Offset(center.x - r * 0.11f, center.y - r * 0.80f),
            size = Size(r * 0.22f, r * 1.65f),
            cornerRadius = CornerRadius(r * 0.08f),
        )
        drawRoundRect(
            color = accent,
            topLeft = Offset(center.x - r * 0.44f, center.y - r * 0.96f),
            size = Size(r * 0.88f, r * 0.34f),
            cornerRadius = CornerRadius(r * 0.08f),
        )
    }
}

/** 19 Mayıs: Iconic Bandırma Vapuru historic steamer gliding over Black Sea waves. */
private fun DrawScope.drawBandirmaShip(w: Float, h: Float, color: Color, smokeColor: Color, pulse: Float) {
    val waterY = h * 0.86f
    val sx = w * 0.74f
    val sw = 108.dp.toPx()

    // Gentle waves
    val wave = Path().apply {
        moveTo(w * 0.38f, waterY)
        var x = w * 0.38f
        while (x < w) {
            quadraticTo(x + 14.dp.toPx(), waterY - 4.dp.toPx(), x + 28.dp.toPx(), waterY)
            x += 28.dp.toPx()
        }
    }
    drawPath(wave, color = color.copy(alpha = color.alpha * 0.85f), style = Stroke(width = 1.6.dp.toPx()))

    // Hull
    val hull = Path().apply {
        moveTo(sx - sw * 0.50f, waterY - 12.dp.toPx())
        lineTo(sx + sw * 0.52f, waterY - 14.dp.toPx())
        lineTo(sx + sw * 0.42f, waterY)
        lineTo(sx - sw * 0.40f, waterY)
        close()
    }
    drawPath(hull, color = color)

    // Upper cabin deck
    drawRect(color = color.copy(alpha = color.alpha * 0.85f), topLeft = Offset(sx - sw * 0.28f, waterY - 24.dp.toPx()), size = Size(sw * 0.56f, 12.dp.toPx()))

    // Twin iconic funnels (smokestacks)
    listOf(-12f, 8f).forEach { dx ->
        drawRect(color = color, topLeft = Offset(sx + dx.dp.toPx(), waterY - 42.dp.toPx()), size = Size(8.dp.toPx(), 18.dp.toPx()))
    }
    // Mast
    drawLine(color = color, start = Offset(sx + 26.dp.toPx(), waterY - 24.dp.toPx()), end = Offset(sx + 26.dp.toPx(), waterY - 46.dp.toPx()), strokeWidth = 1.5.dp.toPx())

    // Soft drifting smoke puffs
    val drift = (pulse - 0.5f) * 5.dp.toPx()
    drawCircle(color = smokeColor, radius = 5.dp.toPx(), center = Offset(sx - 12.dp.toPx() - drift * 0.5f, waterY - 48.dp.toPx()))
    drawCircle(color = smokeColor.copy(alpha = smokeColor.alpha * 0.7f), radius = 7.dp.toPx(), center = Offset(sx - 24.dp.toPx() - drift, waterY - 52.dp.toPx()))
    drawCircle(color = smokeColor.copy(alpha = smokeColor.alpha * 0.5f), radius = 6.dp.toPx(), center = Offset(sx - 2.dp.toPx() - drift * 0.6f, waterY - 50.dp.toPx()))
}

/** 10 Kasım: Dignified Anıtkabir monumental colonnade silhouette & stepped plaza. */
private fun DrawScope.drawAnitkabir(w: Float, h: Float, color: Color, glowColor: Color) {
    val baseY = h * 0.90f
    val cx = w * 0.76f
    val mw = 132.dp.toPx()
    val colTop = h * 0.44f
    val colBot = baseY - 14.dp.toPx()

    // Quiet architectural horizon line
    drawLine(color = color.copy(alpha = color.alpha * 0.5f), start = Offset(w * 0.25f, baseY), end = Offset(w, baseY), strokeWidth = 1.5.dp.toPx())

    // Soft dawn halo behind mausoleum
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(glowColor, Color.Transparent),
            center = Offset(cx, colBot - 16.dp.toPx()),
            radius = 96.dp.toPx(),
        ),
        radius = 96.dp.toPx(),
        center = Offset(cx, colBot - 16.dp.toPx()),
    )

    // Stepped platform stairs
    drawRect(color = color, topLeft = Offset(cx - mw * 0.58f, baseY - 6.dp.toPx()), size = Size(mw * 1.16f, 6.dp.toPx()))
    drawRect(color = color.copy(alpha = color.alpha * 0.85f), topLeft = Offset(cx - mw * 0.52f, baseY - 14.dp.toPx()), size = Size(mw * 1.04f, 8.dp.toPx()))

    // Classical flat marble roof entablature
    drawRect(color = color, topLeft = Offset(cx - mw * 0.50f, colTop - 12.dp.toPx()), size = Size(mw, 12.dp.toPx()))
    drawRect(color = color.copy(alpha = color.alpha * 0.7f), topLeft = Offset(cx - mw * 0.52f, colTop - 15.dp.toPx()), size = Size(mw * 1.04f, 3.dp.toPx()))

    // 8 rhythmic columns
    val cols = 8
    val spacing = (mw * 0.88f) / (cols - 1)
    for (i in 0 until cols) {
        val x = cx - mw * 0.44f + i * spacing
        drawRect(color = color, topLeft = Offset(x - 3.dp.toPx(), colTop), size = Size(6.dp.toPx(), colBot - colTop))
    }
}

/** Authentic Islamic 8-pointed Rub el Hizb star. */
private fun DrawScope.drawRubElHizb(center: Offset, r: Float, color: Color) {
    for (deg in listOf(0f, 45f)) {
        rotate(degrees = deg, pivot = center) {
            drawRect(
                color = color,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }
    }
    drawCircle(color = color, radius = r * 0.35f, center = center, style = Stroke(width = 1.dp.toPx()))
}

/** Delicate Islamic pointed ogee arch frieze along the bottom edge. */
private fun DrawScope.drawIslamicOgeeArches(w: Float, h: Float, color: Color) {
    val span = 48.dp.toPx()
    var x = 0f
    while (x < w + span) {
        val arch = Path().apply {
            moveTo(x, h * 0.94f)
            lineTo(x, h * 0.74f)
            quadraticTo(x + span * 0.10f, h * 0.58f, x + span * 0.5f, h * 0.54f)
            quadraticTo(x + span * 0.90f, h * 0.58f, x + span, h * 0.74f)
            lineTo(x + span, h * 0.94f)
        }
        drawPath(arch, color = color, style = Stroke(width = 1.2.dp.toPx()))
        x += span
    }
}

/** Detailed Ottoman Mosque silhouette: central dome + alem, two semi-domes, twin minarets w/ şerefe balconies, arched portal & courtyard cypresses. */
private fun DrawScope.drawDetailedMosque(w: Float, h: Float, color: Color, accent: Color) {
    val baseY = h * 0.92f
    val cx = w * 0.78f

    // Ground horizon line
    drawLine(color = color.copy(alpha = color.alpha * 0.65f), start = Offset(w * 0.36f, baseY), end = Offset(w, baseY), strokeWidth = 1.8.dp.toPx())

    // Flanking courtyard cypress trees
    listOf(-68f, 68f).forEach { dx ->
        drawOval(color = color.copy(alpha = color.alpha * 0.65f), topLeft = Offset(cx + dx.dp.toPx() - 5.dp.toPx(), baseY - 28.dp.toPx()), size = Size(10.dp.toPx(), 24.dp.toPx()))
    }

    // Semi-domes
    listOf(-34f, 34f).forEach { dx ->
        drawArc(
            color = color.copy(alpha = color.alpha * 0.90f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx + dx.dp.toPx() - 18.dp.toPx(), baseY - 46.dp.toPx()),
            size = Size(36.dp.toPx(), 32.dp.toPx()),
        )
    }

    // Main central dome
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(cx - 28.dp.toPx(), baseY - 68.dp.toPx()),
        size = Size(56.dp.toPx(), 54.dp.toPx()),
    )
    // Dome finial (alem)
    drawLine(color = accent, start = Offset(cx, baseY - 68.dp.toPx()), end = Offset(cx, baseY - 76.dp.toPx()), strokeWidth = 1.5.dp.toPx())

    // Main sanctuary block
    drawRect(color = color, topLeft = Offset(cx - 46.dp.toPx(), baseY - 30.dp.toPx()), size = Size(92.dp.toPx(), 30.dp.toPx()))

    // Warm lit arched facade windows & portal doorway
    listOf(-30f, -18f, 18f, 30f).forEach { dx ->
        drawRoundRect(
            color = accent.copy(alpha = 0.28f),
            topLeft = Offset(cx + dx.dp.toPx() - 2.5.dp.toPx(), baseY - 20.dp.toPx()),
            size = Size(5.dp.toPx(), 9.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx()),
        )
    }
    drawRoundRect(
        color = accent.copy(alpha = 0.35f),
        topLeft = Offset(cx - 6.dp.toPx(), baseY - 21.dp.toPx()),
        size = Size(12.dp.toPx(), 21.dp.toPx()),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )

    // Twin slender minarets with şerefe balconies & conical spires
    listOf(-54f, 48f).forEach { dx ->
        val mx = cx + dx.dp.toPx()
        drawRect(color = color, topLeft = Offset(mx, baseY - 74.dp.toPx()), size = Size(6.dp.toPx(), 74.dp.toPx()))
        // Two şerefe balconies
        drawRect(color = accent.copy(alpha = 0.40f), topLeft = Offset(mx - 2.5.dp.toPx(), baseY - 58.dp.toPx()), size = Size(11.dp.toPx(), 3.dp.toPx()))
        drawRect(color = accent.copy(alpha = 0.40f), topLeft = Offset(mx - 2.dp.toPx(), baseY - 40.dp.toPx()), size = Size(10.dp.toPx(), 2.5.dp.toPx()))
        // Conical spire
        val spire = Path().apply {
            moveTo(mx + 3.dp.toPx(), baseY - 92.dp.toPx())
            lineTo(mx + 6.5.dp.toPx(), baseY - 74.dp.toPx())
            lineTo(mx - 0.5.dp.toPx(), baseY - 74.dp.toPx())
            close()
        }
        drawPath(spire, color = color)
    }
}

private fun DrawScope.drawFireworkBurst(center: Offset, radius: Float, color: Color) {
    val rays = 14
    for (i in 0 until rays) {
        val a = (i * 360.0 / rays) * PI / 180.0
        val innerR = radius * 0.22f
        val endR = radius * (if (i % 2 == 0) 1.0f else 0.74f)
        val start = Offset(center.x + (innerR * cos(a)).toFloat(), center.y + (innerR * sin(a)).toFloat())
        val end = Offset(center.x + (endR * cos(a)).toFloat(), center.y + (endR * sin(a)).toFloat())
        drawLine(color = color, start = start, end = end, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = color, radius = (if (i % 2 == 0) 2.6 else 1.8).dp.toPx(), center = end)
    }
}

private fun DrawScope.drawDiamondSparkles(w: Float, h: Float, color: Color) {
    val pts = listOf(
        Offset(w * 0.14f, h * 0.18f) to 4.5f,
        Offset(w * 0.34f, h * 0.12f) to 3.0f,
        Offset(w * 0.56f, h * 0.20f) to 3.6f,
        Offset(w * 0.68f, h * 0.14f) to 5.0f,
        Offset(w * 0.94f, h * 0.18f) to 3.5f,
    )
    pts.forEach { (c, s) ->
        val r = s.dp.toPx()
        val p = Path().apply {
            moveTo(c.x, c.y - r); lineTo(c.x + r * 0.32f, c.y - r * 0.32f)
            lineTo(c.x + r, c.y); lineTo(c.x + r * 0.32f, c.y + r * 0.32f)
            lineTo(c.x, c.y + r); lineTo(c.x - r * 0.32f, c.y + r * 0.32f)
            lineTo(c.x - r, c.y); lineTo(c.x - r * 0.32f, c.y - r * 0.32f)
            close()
        }
        drawPath(p, color = color)
    }
}

private fun DrawScope.drawBalloonsLeftZone(w: Float, h: Float, accent: Color, onBg: Color, pulse: Float) {
    val lift = (pulse - 0.5f) * 6.dp.toPx()
    val balloons = listOf(
        Triple(Offset(w * 0.10f, h * 0.28f + lift), 14.dp.toPx(), accent.copy(alpha = 0.24f)),
        Triple(Offset(w * 0.21f, h * 0.15f - lift), 11.dp.toPx(), onBg.copy(alpha = 0.16f)),
        Triple(Offset(w * 0.31f, h * 0.34f + lift * 0.7f), 10.dp.toPx(), accent.copy(alpha = 0.18f)),
    )
    balloons.forEach { (c, r, col) ->
        drawOval(color = col, topLeft = Offset(c.x - r * 0.85f, c.y - r), size = Size(r * 1.7f, r * 2f))
        drawOval(color = Color.White.copy(alpha = 0.16f), topLeft = Offset(c.x - r * 0.48f, c.y - r * 0.65f), size = Size(r * 0.38f, r * 0.62f))
        val string = Path().apply {
            moveTo(c.x, c.y + r)
            quadraticTo(c.x - 4.dp.toPx(), c.y + r + 10.dp.toPx(), c.x + 2.dp.toPx(), c.y + r + 22.dp.toPx())
        }
        drawPath(string, color = col, style = Stroke(width = 1.dp.toPx()))
    }
}

private fun DrawScope.drawSoftClouds(w: Float, h: Float, color: Color) {
    drawRoundRect(color = color, topLeft = Offset(w * 0.42f, h * 0.16f), size = Size(48.dp.toPx(), 14.dp.toPx()), cornerRadius = CornerRadius(8.dp.toPx()))
    drawCircle(color = color, radius = 9.dp.toPx(), center = Offset(w * 0.45f + 12.dp.toPx(), h * 0.15f))
}

private fun DrawScope.drawDetailedBridge(w: Float, h: Float, color: Color, lightColor: Color) {
    val deckY = h * 0.80f
    val t1 = w * 0.62f
    val t2 = w * 0.90f
    val topY = h * 0.38f
    listOf(t1, t2).forEach { tx ->
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY), size = Size(4.dp.toPx(), deckY - topY))
        drawRect(color = color, topLeft = Offset(tx + 5.dp.toPx(), topY), size = Size(4.dp.toPx(), deckY - topY))
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY + 12.dp.toPx()), size = Size(13.dp.toPx(), 2.5.dp.toPx()))
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY + 26.dp.toPx()), size = Size(13.dp.toPx(), 2.5.dp.toPx()))
        drawCircle(color = lightColor, radius = 3.dp.toPx(), center = Offset(tx + 2.5.dp.toPx(), topY - 2.dp.toPx()))
    }
    val cable = Path().apply {
        moveTo(w * 0.44f, deckY)
        quadraticTo(w * 0.53f, h * 0.62f, t1 + 2.dp.toPx(), topY + 2.dp.toPx())
        quadraticTo((t1 + t2) * 0.5f, h * 0.68f, t2 + 2.dp.toPx(), topY + 2.dp.toPx())
        quadraticTo(w * 0.96f, h * 0.60f, w, deckY - 12.dp.toPx())
    }
    drawPath(cable, color = color, style = Stroke(width = 2.dp.toPx()))
    drawLine(color = color, start = Offset(w * 0.40f, deckY), end = Offset(w, deckY), strokeWidth = 3.dp.toPx())
    drawLine(color = lightColor.copy(alpha = 0.22f), start = Offset(w * 0.52f, deckY + 10.dp.toPx()), end = Offset(w * 0.72f, deckY + 10.dp.toPx()), strokeWidth = 1.5.dp.toPx())
}

private fun DrawScope.drawCanakkaleMonument(w: Float, h: Float, color: Color) {
    val baseY = h * 0.92f
    val topY = h * 0.44f
    val cx = w * 0.82f
    drawRect(color = color, topLeft = Offset(cx - 42.dp.toPx(), baseY - 6.dp.toPx()), size = Size(84.dp.toPx(), 6.dp.toPx()))
    listOf(-26f, -10f, 10f, 26f).forEach { dx ->
        drawRect(
            color = color.copy(alpha = if (dx == -26f || dx == 26f) color.alpha else color.alpha * 0.75f),
            topLeft = Offset(cx + dx.dp.toPx() - 4.dp.toPx(), topY + 10.dp.toPx()),
            size = Size(8.dp.toPx(), baseY - topY - 16.dp.toPx()),
        )
    }
    drawRect(color = color, topLeft = Offset(cx - 34.dp.toPx(), topY), size = Size(68.dp.toPx(), 10.dp.toPx()))
}

private fun DrawScope.drawOrnateLantern(top: Offset, drop: Float, scale: Float, bodyColor: Color, trimColor: Color) {
    val bottomCord = top.y + drop
    drawLine(color = trimColor, start = top, end = Offset(top.x, bottomCord), strokeWidth = 1.4.dp.toPx())
    val rw = 14.dp.toPx() * scale
    val rh = 20.dp.toPx() * scale
    drawArc(
        color = trimColor,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(top.x - rw * 0.65f, bottomCord - rh * 0.1f),
        size = Size(rw * 1.3f, rh * 0.55f),
    )
    drawOval(color = bodyColor, topLeft = Offset(top.x - rw * 0.85f, bottomCord + rh * 0.18f), size = Size(rw * 1.7f, rh * 1.3f))
    drawOval(color = trimColor, topLeft = Offset(top.x - rw * 0.45f, bottomCord + rh * 0.18f), size = Size(rw * 0.9f, rh * 1.3f), style = Stroke(width = 1.dp.toPx()))
    drawLine(color = trimColor, start = Offset(top.x, bottomCord + rh * 1.48f), end = Offset(top.x, bottomCord + rh * 1.92f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
}
