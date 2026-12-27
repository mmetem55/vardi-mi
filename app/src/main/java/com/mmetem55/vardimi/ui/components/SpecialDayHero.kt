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
 * Rule: whenever the crescent & star appears, it is drawn LAST (topmost Z-layer)
 * in a clean, unobstructed zone — nothing ever passes through it.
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
                    accent.copy(alpha = (if (day.isCommemoration) 0.16f else 0.24f) + pulse * 0.05f),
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
                val cPos = Offset(w * 0.77f, h * 0.26f)
                val cRad = h * 0.14f
                drawRadiatingRaysOutside(Offset(w * 0.81f, h * 0.26f), cRad * 2.15f, w * 0.62f, accent.copy(alpha = 0.09f + pulse * 0.03f), 16)
                drawCircle(color = onBg.copy(alpha = 0.10f), radius = cRad * 2.15f, center = Offset(w * 0.81f, h * 0.26f), style = Stroke(width = 1.4.dp.toPx()))
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.40f + pulse * 0.20f))
                drawTurkishCrescentStar(cPos, cRad, onBg.copy(alpha = 0.26f))
            }

            Motif.VICTORY -> {
                val cPos = Offset(w * 0.77f, h * 0.25f)
                val cRad = h * 0.13f
                drawRadiatingRaysOutside(Offset(w * 0.81f, h * 0.25f), cRad * 2.35f, w * 0.60f, accent.copy(alpha = 0.08f + pulse * 0.03f), 14)
                drawWideLaurelArc(Offset(w * 0.81f, h * 0.25f), cRad * 2.25f, accent.copy(alpha = 0.22f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.28f + pulse * 0.14f))
                drawTurkishCrescentStar(cPos, cRad, onBg.copy(alpha = 0.26f))
            }

            Motif.TORCH -> {
                // 19 Mayıs: Iconic Bandırma Vapuru gliding on Black Sea waves
                drawRadiatingRaysOutside(Offset(w * 0.80f, h * 0.22f), h * 0.24f, w * 0.56f, accent.copy(alpha = 0.08f + pulse * 0.03f), 12)
                drawBandirmaShip(w, h, onBg.copy(alpha = 0.20f), accent.copy(alpha = 0.22f), pulse)
                drawTurkishCrescentStar(Offset(w * 0.77f, h * 0.21f), h * 0.12f, onBg.copy(alpha = 0.26f))
            }

            Motif.BALLOONS -> {
                // 23 Nisan: Glossy balloons strictly on LEFT zone, crescent & star strictly on RIGHT
                drawBalloonsLeftZone(w, h, accent, onBg, pulse)
                drawSoftClouds(w, h, onBg.copy(alpha = 0.06f))
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.25f), h * 0.14f, onBg.copy(alpha = 0.25f))
            }

            Motif.FIREWORKS -> {
                drawFireworkBurst(Offset(w * 0.82f, h * 0.26f), h * 0.28f, accent.copy(alpha = 0.32f + pulse * 0.12f))
                drawFireworkBurst(Offset(w * 0.14f, h * 0.24f), h * 0.19f, onBg.copy(alpha = 0.18f + pulse * 0.08f))
                drawFireworkBurst(Offset(w * 0.56f, h * 0.15f), h * 0.13f, accent.copy(alpha = 0.24f + pulse * 0.10f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.34f + pulse * 0.16f))
            }

            Motif.SOLIDARITY -> {
                // 1 Mayıs: Detailed realistic crossed open-end wrench & claw hammer placed visibly in OPEN center-left area
                drawRadiatingRaysOutside(Offset(w * 0.50f, h * 0.94f), h * 0.18f, w * 0.65f, accent.copy(alpha = 0.07f + pulse * 0.02f), 14)
                drawDetailedToolsEmblem(
                    center = Offset(w * 0.52f, h * 0.48f),
                    r = h * 0.22f,
                )
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.24f + pulse * 0.10f))
                // Turkish crescent & star always topmost & unobstructed on right
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.22f), h * 0.12f, onBg.copy(alpha = 0.28f))
            }

            Motif.BRIDGE -> {
                drawDetailedBridge(w, h, onBg.copy(alpha = 0.16f), accent.copy(alpha = 0.32f + pulse * 0.12f))
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.19f), h * 0.11f, onBg.copy(alpha = 0.25f))
            }

            Motif.MONUMENT -> {
                drawRadiatingRaysOutside(Offset(w * 0.82f, h * 0.88f), h * 0.12f, w * 0.52f, accent.copy(alpha = 0.07f), 12)
                drawCanakkaleMonument(w, h, onBg.copy(alpha = 0.18f))
                drawTurkishCrescentStar(Offset(w * 0.78f, h * 0.20f), h * 0.11f, onBg.copy(alpha = 0.25f))
            }

            Motif.INFINITY_0905 -> {
                // 10 Kasım: Realistic travertine-gold Anıtkabir positioned cleanly above the search bar with 3D shadow relief
                drawRealisticAnitkabir(w, h, pulse)
                // Thin dignified corner mourning ribbon
                val ribbon = Path().apply {
                    moveTo(w - 52.dp.toPx(), 0f)
                    lineTo(w - 38.dp.toPx(), 0f)
                    lineTo(w, 38.dp.toPx())
                    lineTo(w, 52.dp.toPx())
                    close()
                }
                drawPath(ribbon, color = Color.Black.copy(alpha = 0.62f))
            }

            Motif.LANTERNS -> {
                // Ramazan Bayramı: Authentic Islamic geometric arches, brass-gold fanoos lanterns, Rub el Hizb stars, slightly left-tilted crescent
                drawIslamicOgeeArches(w, h, Color(0xFFF6D365).copy(alpha = 0.13f))
                drawRubElHizb(Offset(w * 0.12f, h * 0.64f), 15.dp.toPx(), Color(0xFFF6D365).copy(alpha = 0.20f))
                drawRubElHizb(Offset(w * 0.48f, h * 0.18f), 10.dp.toPx(), Color(0xFFF6D365).copy(alpha = 0.24f + pulse * 0.08f))
                drawOrnateBrassLantern(Offset(w * 0.78f, 0f), h * 0.12f, 1.05f, pulse)
                drawOrnateBrassLantern(Offset(w * 0.91f, 0f), h * 0.06f, 0.76f, 1f - pulse)
                drawDiamondSparkles(w, h, Color(0xFFFFE082).copy(alpha = 0.34f + pulse * 0.14f))
                // Slightly left-tilted Islamic crescent & star unobstructed on top-left
                drawIslamicCrescentStar(Offset(w * 0.16f, h * 0.23f), h * 0.12f, Color(0xFFFFE082).copy(alpha = 0.32f))
            }

            Motif.CRESCENT_ARCH -> {
                // Kurban Bayramı: Grand travertine/ivory Ottoman Mosque, Islamic geometric arches, Rub el Hizb stars, slightly left-tilted crescent
                drawIslamicOgeeArches(w, h, Color(0xFFE9C46A).copy(alpha = 0.12f))
                drawRubElHizb(Offset(w * 0.16f, h * 0.22f), 12.dp.toPx(), Color(0xFFE9C46A).copy(alpha = 0.24f + pulse * 0.06f))
                drawRubElHizb(Offset(w * 0.45f, h * 0.16f), 8.dp.toPx(), Color(0xFFFDF3D7).copy(alpha = 0.20f))
                drawGrandOttomanMosque(w, h)
                drawDiamondSparkles(w, h, Color(0xFFFFECB3).copy(alpha = 0.28f))
                // Slightly left-tilted Islamic crescent & star unobstructed overhead
                drawIslamicCrescentStar(Offset(w * 0.78f, h * 0.19f), h * 0.12f, Color(0xFFFFE082).copy(alpha = 0.34f))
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
            .background(onBg.copy(alpha = if (day.isCommemoration) 0.12f else 0.15f))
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
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.30f))
                    .border(1.dp, onBg.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(specialDayIconRes(day.motif)),
                    contentDescription = null,
                    tint = onBg,
                    modifier = Modifier.size(20.dp),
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

/** Official Law 2893 Turkish Flag crescent & left-pointing 5-pointed star. */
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

/** Slightly left-tilted Islamic crescent & star for Ramazan and Kurban Bayramı. */
private fun DrawScope.drawIslamicCrescentStar(center: Offset, outerRadius: Float, color: Color) {
    rotate(degrees = -24f, pivot = center) {
        drawTurkishCrescentStar(center, outerRadius, color)
    }
}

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

/**
 * 1 Mayıs: Detailed realistic crossed open-end wrench & carpenter claw hammer
 * with U-shaped jaw cutout, recessed grip groove, wood handle, and metal head.
 */
private fun DrawScope.drawDetailedToolsEmblem(center: Offset, r: Float) {
    val steelLight = Color(0xFFE5E7EB).copy(alpha = 0.28f)
    val steelDark = Color(0xFF9CA3AF).copy(alpha = 0.22f)
    val woodHandle = Color(0xFFD9A066).copy(alpha = 0.30f)
    val woodShade = Color(0xFF9C6B3B).copy(alpha = 0.24f)

    // 1. Open-end steel wrench angled +42°
    rotate(degrees = 42f, pivot = center) {
        val shaft = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = center.x - r * 0.14f,
                    top = center.y - r * 0.72f,
                    right = center.x + r * 0.14f,
                    bottom = center.y + r * 0.90f,
                    cornerRadius = CornerRadius(r * 0.10f),
                ),
            )
        }
        val headOuter = Path().apply { addOval(Rect(center = Offset(center.x, center.y - r * 0.76f), radius = r * 0.34f)) }
        val jawCut = Path().apply {
            moveTo(center.x - r * 0.14f, center.y - r * 1.15f)
            lineTo(center.x + r * 0.14f, center.y - r * 1.15f)
            lineTo(center.x + r * 0.12f, center.y - r * 0.72f)
            lineTo(center.x - r * 0.12f, center.y - r * 0.72f)
            close()
        }
        val wrenchHead = Path.combine(PathOperation.Difference, headOuter, jawCut)
        drawPath(shaft, color = steelLight)
        drawPath(wrenchHead, color = steelLight)
        // Recessed center groove on wrench shaft
        drawRoundRect(
            color = steelDark,
            topLeft = Offset(center.x - r * 0.05f, center.y - r * 0.42f),
            size = Size(r * 0.10f, r * 1.02f),
            cornerRadius = CornerRadius(r * 0.04f),
        )
        // Ring hole at bottom handle
        drawCircle(color = steelDark, radius = r * 0.07f, center = Offset(center.x, center.y + r * 0.76f))
    }

    // 2. Claw hammer angled -42°
    rotate(degrees = -42f, pivot = center) {
        // Warm wooden handle with grip shading
        drawRoundRect(
            color = woodHandle,
            topLeft = Offset(center.x - r * 0.11f, center.y - r * 0.62f),
            size = Size(r * 0.22f, r * 1.54f),
            cornerRadius = CornerRadius(r * 0.09f),
        )
        drawRoundRect(
            color = woodShade,
            topLeft = Offset(center.x, center.y - r * 0.54f),
            size = Size(r * 0.08f, r * 1.38f),
            cornerRadius = CornerRadius(r * 0.04f),
        )
        // Metal neck collar
        drawRect(
            color = steelDark,
            topLeft = Offset(center.x - r * 0.13f, center.y - r * 0.68f),
            size = Size(r * 0.26f, r * 0.12f),
        )
        // Sculpted steel head with striking face & curved claw
        val head = Path().apply {
            moveTo(center.x - r * 0.52f, center.y - r * 0.94f)
            lineTo(center.x + r * 0.22f, center.y - r * 0.94f)
            // Curved claw sweeping down-right
            quadraticTo(center.x + r * 0.56f, center.y - r * 0.92f, center.x + r * 0.54f, center.y - r * 0.58f)
            lineTo(center.x + r * 0.40f, center.y - r * 0.62f)
            quadraticTo(center.x + r * 0.36f, center.y - r * 0.76f, center.x + r * 0.12f, center.y - r * 0.72f)
            lineTo(center.x - r * 0.52f, center.y - r * 0.72f)
            close()
        }
        drawPath(head, color = steelLight)
        // Striking face cap
        drawRoundRect(
            color = steelDark,
            topLeft = Offset(center.x - r * 0.58f, center.y - r * 0.98f),
            size = Size(r * 0.12f, r * 0.30f),
            cornerRadius = CornerRadius(r * 0.04f),
        )
    }
}

/**
 * 10 Kasım: Realistic architectural Anıtkabir in warm travertine limestone tones
 * with dark inner sanctuary relief, 8 fluted columns, cornice roof, and grand stairway.
 */
private fun DrawScope.drawRealisticAnitkabir(w: Float, h: Float, pulse: Float) {
    val travLight = Color(0xFFE6D5B8).copy(alpha = 0.40f)
    val travMid = Color(0xFFC8B08A).copy(alpha = 0.34f)
    val travDark = Color(0xFF8C7656).copy(alpha = 0.36f)
    val recessDark = Color(0xFF14110D).copy(alpha = 0.52f)
    val dawnGlow = Color(0xFFD9C29B).copy(alpha = 0.14f + pulse * 0.04f)

    val baseY = h * 0.88f
    val cx = w * 0.68f
    val mw = 156.dp.toPx()
    val colTop = h * 0.34f
    val colBot = baseY - 22.dp.toPx()

    // Soft memorial dawn glow behind mausoleum
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(dawnGlow, Color.Transparent),
            center = Offset(cx, colBot - 20.dp.toPx()),
            radius = 128.dp.toPx(),
        ),
        radius = 128.dp.toPx(),
        center = Offset(cx, colBot - 20.dp.toPx()),
    )

    // Deep dark recessed colonnade backdrop so every travertine column pops cleanly
    drawRect(
        color = recessDark,
        topLeft = Offset(cx - mw * 0.47f, colTop),
        size = Size(mw * 0.94f, colBot - colTop),
    )

    // 8 realistic travertine columns with slight highlight bevels
    val cols = 8
    val span = mw * 0.86f
    val step = span / (cols - 1)
    for (i in 0 until cols) {
        val x = cx - span * 0.5f + i * step
        // Column shaft
        drawRect(
            color = travMid,
            topLeft = Offset(x - 4.2.dp.toPx(), colTop),
            size = Size(8.4.dp.toPx(), colBot - colTop),
        )
        // Left sunlit travertine edge
        drawRect(
            color = travLight,
            topLeft = Offset(x - 4.2.dp.toPx(), colTop),
            size = Size(2.4.dp.toPx(), colBot - colTop),
        )
        // Small capital & base
        drawRect(color = travLight, topLeft = Offset(x - 5.2.dp.toPx(), colTop - 2.dp.toPx()), size = Size(10.4.dp.toPx(), 3.dp.toPx()))
        drawRect(color = travLight, topLeft = Offset(x - 5.2.dp.toPx(), colBot - 2.dp.toPx()), size = Size(10.4.dp.toPx(), 3.dp.toPx()))
    }

    // Classical marble entablature / frieze roof
    drawRect(color = travMid, topLeft = Offset(cx - mw * 0.51f, colTop - 16.dp.toPx()), size = Size(mw * 1.02f, 15.dp.toPx()))
    drawRect(color = travLight, topLeft = Offset(cx - mw * 0.53f, colTop - 20.dp.toPx()), size = Size(mw * 1.06f, 4.dp.toPx()))
    drawRect(color = travDark, topLeft = Offset(cx - mw * 0.51f, colTop - 4.dp.toPx()), size = Size(mw * 1.02f, 2.5.dp.toPx()))

    // Grand central podium & stepped stairs with flanking stone walls
    drawRect(color = travMid, topLeft = Offset(cx - mw * 0.54f, colBot), size = Size(mw * 1.08f, 22.dp.toPx()))
    // Subtle step lines down the center
    val stairW = mw * 0.44f
    for (s in 0..4) {
        val sy = colBot + 4.dp.toPx() + s * 4.dp.toPx()
        drawLine(
            color = travDark,
            start = Offset(cx - stairW * 0.5f, sy),
            end = Offset(cx + stairW * 0.5f, sy),
            strokeWidth = 1.4.dp.toPx(),
        )
    }
    // Flanking parapet cheek walls
    drawRect(color = travLight, topLeft = Offset(cx - mw * 0.56f, colBot - 3.dp.toPx()), size = Size(mw * 0.30f, 5.dp.toPx()))
    drawRect(color = travLight, topLeft = Offset(cx + mw * 0.26f, colBot - 3.dp.toPx()), size = Size(mw * 0.30f, 5.dp.toPx()))

    // Quiet horizon ground line
    drawLine(color = travDark, start = Offset(w * 0.16f, baseY), end = Offset(w, baseY), strokeWidth = 1.6.dp.toPx())
}

/** 19 Mayıs: Iconic Bandırma Vapuru historic steamer gliding over Black Sea waves. */
private fun DrawScope.drawBandirmaShip(w: Float, h: Float, color: Color, smokeColor: Color, pulse: Float) {
    val waterY = h * 0.86f
    val sx = w * 0.72f
    val sw = 108.dp.toPx()

    val wave = Path().apply {
        moveTo(w * 0.36f, waterY)
        var x = w * 0.36f
        while (x < w) {
            quadraticTo(x + 14.dp.toPx(), waterY - 4.dp.toPx(), x + 28.dp.toPx(), waterY)
            x += 28.dp.toPx()
        }
    }
    drawPath(wave, color = color.copy(alpha = color.alpha * 0.85f), style = Stroke(width = 1.6.dp.toPx()))

    val hull = Path().apply {
        moveTo(sx - sw * 0.50f, waterY - 12.dp.toPx())
        lineTo(sx + sw * 0.52f, waterY - 14.dp.toPx())
        lineTo(sx + sw * 0.42f, waterY)
        lineTo(sx - sw * 0.40f, waterY)
        close()
    }
    drawPath(hull, color = color)
    drawRect(color = color.copy(alpha = color.alpha * 0.85f), topLeft = Offset(sx - sw * 0.28f, waterY - 24.dp.toPx()), size = Size(sw * 0.56f, 12.dp.toPx()))
    listOf(-12f, 8f).forEach { dx ->
        drawRect(color = color, topLeft = Offset(sx + dx.dp.toPx(), waterY - 42.dp.toPx()), size = Size(8.dp.toPx(), 18.dp.toPx()))
    }
    drawLine(color = color, start = Offset(sx + 26.dp.toPx(), waterY - 24.dp.toPx()), end = Offset(sx + 26.dp.toPx(), waterY - 46.dp.toPx()), strokeWidth = 1.5.dp.toPx())

    val drift = (pulse - 0.5f) * 5.dp.toPx()
    drawCircle(color = smokeColor, radius = 5.dp.toPx(), center = Offset(sx - 12.dp.toPx() - drift * 0.5f, waterY - 48.dp.toPx()))
    drawCircle(color = smokeColor.copy(alpha = smokeColor.alpha * 0.7f), radius = 7.dp.toPx(), center = Offset(sx - 24.dp.toPx() - drift, waterY - 52.dp.toPx()))
    drawCircle(color = smokeColor.copy(alpha = smokeColor.alpha * 0.5f), radius = 6.dp.toPx(), center = Offset(sx - 2.dp.toPx() - drift * 0.6f, waterY - 50.dp.toPx()))
}

/** Authentic Islamic 8-pointed Rub el Hizb star. */
private fun DrawScope.drawRubElHizb(center: Offset, r: Float, color: Color) {
    for (deg in listOf(0f, 45f)) {
        rotate(degrees = deg, pivot = center) {
            drawRect(color = color, topLeft = Offset(center.x - r, center.y - r), size = Size(r * 2f, r * 2f), style = Stroke(width = 1.4.dp.toPx()))
        }
    }
    drawCircle(color = color, radius = r * 0.35f, center = center, style = Stroke(width = 1.dp.toPx()))
}

/** Delicate Islamic pointed ogee arch frieze along the bottom horizon. */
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

/** Ornate brass-gold hanging Ramadan fanoos lantern with glowing flame & geometric ribs. */
private fun DrawScope.drawOrnateBrassLantern(top: Offset, drop: Float, scale: Float, glowPulse: Float) {
    val brass = Color(0xFFF6D365).copy(alpha = 0.34f)
    val amberGlow = Color(0xFFFFB74D).copy(alpha = 0.24f + glowPulse * 0.10f)
    val bottomCord = top.y + drop
    val rw = 15.dp.toPx() * scale
    val rh = 22.dp.toPx() * scale

    drawLine(color = brass, start = top, end = Offset(top.x, bottomCord), strokeWidth = 1.5.dp.toPx())
    // Finial ring
    drawCircle(color = brass, radius = 3.dp.toPx() * scale, center = Offset(top.x, bottomCord - 2.dp.toPx()), style = Stroke(width = 1.2.dp.toPx()))
    // Stepped domed cap
    drawArc(color = brass, startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(top.x - rw * 0.68f, bottomCord - rh * 0.06f), size = Size(rw * 1.36f, rh * 0.56f))
    // Inner glowing core halo
    drawCircle(
        brush = Brush.radialGradient(colors = listOf(amberGlow, Color.Transparent), center = Offset(top.x, bottomCord + rh * 0.85f), radius = rw * 1.8f),
        radius = rw * 1.8f,
        center = Offset(top.x, bottomCord + rh * 0.85f),
    )
    // Lantern glass cage
    drawOval(color = amberGlow, topLeft = Offset(top.x - rw * 0.82f, bottomCord + rh * 0.22f), size = Size(rw * 1.64f, rh * 1.24f))
    drawOval(color = brass, topLeft = Offset(top.x - rw * 0.82f, bottomCord + rh * 0.22f), size = Size(rw * 1.64f, rh * 1.24f), style = Stroke(width = 1.3.dp.toPx()))
    drawOval(color = brass, topLeft = Offset(top.x - rw * 0.40f, bottomCord + rh * 0.22f), size = Size(rw * 0.80f, rh * 1.24f), style = Stroke(width = 1.dp.toPx()))
    // Base & tassel
    drawRoundRect(color = brass, topLeft = Offset(top.x - rw * 0.56f, bottomCord + rh * 1.44f), size = Size(rw * 1.12f, 3.5.dp.toPx() * scale), cornerRadius = CornerRadius(2.dp.toPx()))
    drawLine(color = brass, start = Offset(top.x, bottomCord + rh * 1.58f), end = Offset(top.x, bottomCord + rh * 1.98f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
}

/** Grand Ottoman Mosque with warm ivory/gold tones, semi-domes, alem finial, arched windows, portal & twin şerefe minarets. */
private fun DrawScope.drawGrandOttomanMosque(w: Float, h: Float) {
    val ivory = Color(0xFFF3E5C8).copy(alpha = 0.24f)
    val ivoryShade = Color(0xFFD1BA8F).copy(alpha = 0.20f)
    val gold = Color(0xFFF6D365).copy(alpha = 0.34f)
    val winGlow = Color(0xFFFFD54F).copy(alpha = 0.28f)

    val baseY = h * 0.92f
    val cx = w * 0.76f

    drawLine(color = gold.copy(alpha = 0.22f), start = Offset(w * 0.30f, baseY), end = Offset(w, baseY), strokeWidth = 1.6.dp.toPx())

    // Flanking cypresses
    listOf(-72f, 72f).forEach { dx ->
        drawOval(color = Color(0xFF81C784).copy(alpha = 0.16f), topLeft = Offset(cx + dx.dp.toPx() - 5.dp.toPx(), baseY - 30.dp.toPx()), size = Size(10.dp.toPx(), 26.dp.toPx()))
    }

    // Semi-domes
    listOf(-36f, 36f).forEach { dx ->
        drawArc(color = ivoryShade, startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(cx + dx.dp.toPx() - 20.dp.toPx(), baseY - 50.dp.toPx()), size = Size(40.dp.toPx(), 34.dp.toPx()))
    }

    // Central grand dome + golden alem finial
    drawArc(color = ivory, startAngle = 180f, sweepAngle = 180f, useCenter = true, topLeft = Offset(cx - 32.dp.toPx(), baseY - 76.dp.toPx()), size = Size(64.dp.toPx(), 60.dp.toPx()))
    drawLine(color = gold, start = Offset(cx, baseY - 76.dp.toPx()), end = Offset(cx, baseY - 86.dp.toPx()), strokeWidth = 1.6.dp.toPx())

    // Sanctuary facade
    drawRect(color = ivory, topLeft = Offset(cx - 50.dp.toPx(), baseY - 32.dp.toPx()), size = Size(100.dp.toPx(), 32.dp.toPx()))
    // Arched glowing windows & central portal
    listOf(-34f, -22f, 22f, 34f).forEach { dx ->
        drawRoundRect(color = winGlow, topLeft = Offset(cx + dx.dp.toPx() - 2.5.dp.toPx(), baseY - 22.dp.toPx()), size = Size(5.dp.toPx(), 10.dp.toPx()), cornerRadius = CornerRadius(2.5.dp.toPx()))
    }
    drawRoundRect(color = gold, topLeft = Offset(cx - 7.dp.toPx(), baseY - 22.dp.toPx()), size = Size(14.dp.toPx(), 22.dp.toPx()), cornerRadius = CornerRadius(7.dp.toPx()))

    // Twin slender minarets with double şerefe balconies & conical spires
    listOf(-58f, 52f).forEach { dx ->
        val mx = cx + dx.dp.toPx()
        drawRect(color = ivory, topLeft = Offset(mx, baseY - 80.dp.toPx()), size = Size(6.5.dp.toPx(), 80.dp.toPx()))
        drawRect(color = gold, topLeft = Offset(mx - 2.5.dp.toPx(), baseY - 62.dp.toPx()), size = Size(11.5.dp.toPx(), 3.dp.toPx()))
        drawRect(color = gold, topLeft = Offset(mx - 2.dp.toPx(), baseY - 42.dp.toPx()), size = Size(10.5.dp.toPx(), 2.5.dp.toPx()))
        val spire = Path().apply {
            moveTo(mx + 3.25.dp.toPx(), baseY - 100.dp.toPx())
            lineTo(mx + 7.dp.toPx(), baseY - 80.dp.toPx())
            lineTo(mx - 0.5.dp.toPx(), baseY - 80.dp.toPx())
            close()
        }
        drawPath(spire, color = ivoryShade)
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
        drawRect(color = color.copy(alpha = if (dx == -26f || dx == 26f) color.alpha else color.alpha * 0.75f), topLeft = Offset(cx + dx.dp.toPx() - 4.dp.toPx(), topY + 10.dp.toPx()), size = Size(8.dp.toPx(), baseY - topY - 16.dp.toPx()))
    }
    drawRect(color = color, topLeft = Offset(cx - 34.dp.toPx(), topY), size = Size(68.dp.toPx(), 10.dp.toPx()))
}
