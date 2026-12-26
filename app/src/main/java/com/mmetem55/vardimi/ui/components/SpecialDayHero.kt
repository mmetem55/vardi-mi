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
 * Uses true PathOperation.Difference cutouts for the crescent and official Law 2893 proportions
 * (5-pointed star pointing left toward the crescent), with zero overlapping elements.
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

        // Subtle radial ambient glow anchored cleanly behind the right motif zone
        val glowCenter = Offset(w * 0.82f, h * 0.34f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = (if (day.isCommemoration) 0.14f else 0.24f) + pulse * 0.05f),
                    Color.Transparent,
                ),
                center = glowCenter,
                radius = w * 0.54f,
            ),
            radius = w * 0.54f,
            center = glowCenter,
        )

        when (day.motif) {
            Motif.REPUBLIC -> {
                drawSunRays(Offset(w * 0.82f, h * 0.36f), w * 0.56f, accent.copy(alpha = 0.09f + pulse * 0.03f), count = 16)
                drawCircle(
                    color = onBg.copy(alpha = 0.09f),
                    radius = h * 0.34f,
                    center = Offset(w * 0.82f, h * 0.36f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawTurkishCrescentStar(
                    center = Offset(w * 0.77f, h * 0.36f),
                    outerRadius = h * 0.17f,
                    color = onBg.copy(alpha = 0.24f),
                )
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.42f + pulse * 0.2f))
            }

            Motif.VICTORY -> {
                drawSunRays(Offset(w * 0.82f, h * 0.38f), w * 0.56f, accent.copy(alpha = 0.08f + pulse * 0.03f), count = 14)
                drawLaurelArc(Offset(w * 0.82f, h * 0.36f), h * 0.29f, accent.copy(alpha = 0.22f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.77f, h * 0.36f),
                    outerRadius = h * 0.14f,
                    color = onBg.copy(alpha = 0.22f),
                )
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.26f + pulse * 0.14f))
            }

            Motif.TORCH -> {
                drawSunRays(Offset(w * 0.85f, h * 0.52f), w * 0.52f, accent.copy(alpha = 0.10f + pulse * 0.04f), count = 12)
                drawTorchSilhouette(Offset(w * 0.88f, h * 0.86f), h * 0.48f, onBg.copy(alpha = 0.16f), accent.copy(alpha = 0.32f + pulse * 0.10f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.68f, h * 0.28f),
                    outerRadius = h * 0.12f,
                    color = onBg.copy(alpha = 0.20f),
                )
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.26f))
            }

            Motif.BALLOONS -> {
                // Balloons STRICTLY on the left side — zero overlap with the Turkish crescent & star on the right!
                drawBalloonsLeftZone(w, h, accent, onBg, pulse)
                drawSoftClouds(w, h, onBg.copy(alpha = 0.06f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.78f, h * 0.32f),
                    outerRadius = h * 0.15f,
                    color = onBg.copy(alpha = 0.22f),
                )
            }

            Motif.FIREWORKS -> {
                drawFireworkBurst(Offset(w * 0.82f, h * 0.28f), h * 0.28f, accent.copy(alpha = 0.30f + pulse * 0.12f))
                drawFireworkBurst(Offset(w * 0.15f, h * 0.26f), h * 0.19f, onBg.copy(alpha = 0.18f + pulse * 0.08f))
                drawFireworkBurst(Offset(w * 0.58f, h * 0.16f), h * 0.13f, accent.copy(alpha = 0.22f + pulse * 0.10f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.34f + pulse * 0.16f))
            }

            Motif.SOLIDARITY -> {
                drawSunRays(Offset(w * 0.52f, h * 0.94f), w * 0.68f, accent.copy(alpha = 0.09f + pulse * 0.03f), count = 16)
                drawGearSilhouette(Offset(w * 0.84f, h * 0.42f), h * 0.24f, onBg.copy(alpha = 0.15f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.66f, h * 0.24f),
                    outerRadius = h * 0.10f,
                    color = onBg.copy(alpha = 0.17f),
                )
            }

            Motif.BRIDGE -> {
                drawDetailedBridge(w, h, onBg.copy(alpha = 0.15f), accent.copy(alpha = 0.32f + pulse * 0.12f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.78f, h * 0.20f),
                    outerRadius = h * 0.12f,
                    color = onBg.copy(alpha = 0.20f),
                )
            }

            Motif.MONUMENT -> {
                drawSunRays(Offset(w * 0.82f, h * 0.90f), w * 0.56f, accent.copy(alpha = 0.08f), count = 12)
                drawCanakkaleMonument(w, h, onBg.copy(alpha = 0.17f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.78f, h * 0.22f),
                    outerRadius = h * 0.12f,
                    color = onBg.copy(alpha = 0.19f),
                )
            }

            Motif.INFINITY_0905 -> {
                // Dignified 09:05 minimalist clock & subtle horizon
                drawClock0905(Offset(w * 0.82f, h * 0.36f), h * 0.24f, onBg.copy(alpha = 0.18f), accent.copy(alpha = 0.22f))
                drawInfinitySymbol(Offset(w * 0.82f, h * 0.74f), w * 0.12f, onBg.copy(alpha = 0.12f))
            }

            Motif.LANTERNS -> {
                drawOrnateLantern(Offset(w * 0.77f, 0f), h * 0.16f, 1.0f, accent.copy(alpha = 0.26f + pulse * 0.10f), onBg.copy(alpha = 0.20f))
                drawOrnateLantern(Offset(w * 0.91f, 0f), h * 0.08f, 0.76f, onBg.copy(alpha = 0.20f + pulse * 0.06f), accent.copy(alpha = 0.22f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.16f, h * 0.24f),
                    outerRadius = h * 0.13f,
                    color = accent.copy(alpha = 0.22f),
                )
                drawSeljukStar(Offset(w * 0.34f, h * 0.16f), 6.dp.toPx(), accent.copy(alpha = 0.26f + pulse * 0.12f))
                drawDiamondSparkles(w, h, accent.copy(alpha = 0.30f + pulse * 0.16f))
            }

            Motif.CRESCENT_ARCH -> {
                drawMosqueSilhouette(w, h, onBg.copy(alpha = 0.14f))
                drawTurkishCrescentStar(
                    center = Offset(w * 0.78f, h * 0.24f),
                    outerRadius = h * 0.14f,
                    color = accent.copy(alpha = 0.24f),
                )
                drawSeljukStar(Offset(w * 0.18f, h * 0.20f), 6.dp.toPx(), accent.copy(alpha = 0.22f))
                drawDiamondSparkles(w, h, onBg.copy(alpha = 0.24f))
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
 * Uses true PathOperation.Difference cutout (no opaque cover circle!)
 * and points the star straight LEFT (180°) directly into the crescent opening.
 */
private fun DrawScope.drawTurkishCrescentStar(center: Offset, outerRadius: Float, color: Color) {
    val outer = Path().apply {
        addOval(Rect(center = center, radius = outerRadius))
    }
    val innerCenter = Offset(center.x + outerRadius * 0.25f, center.y)
    val inner = Path().apply {
        addOval(Rect(center = innerCenter, radius = outerRadius * 0.80f))
    }
    val crescent = Path.combine(PathOperation.Difference, outer, inner)
    drawPath(crescent, color = color)

    // Official horizontal spacing from outer crescent center to star center = 1.4167 * R
    val starCenter = Offset(center.x + outerRadius * 1.4167f, center.y)
    val starOuter = outerRadius * 0.50f
    val starInner = starOuter * 0.381966f
    val starPath = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) starOuter else starInner
        // 180° makes vertex 0 point strictly LEFT toward the crescent
        val a = (180.0 + i * 36.0) * PI / 180.0
        val px = starCenter.x + (r * cos(a)).toFloat()
        val py = starCenter.y + (r * sin(a)).toFloat()
        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
    }
    starPath.close()
    drawPath(starPath, color = color)
}

private fun DrawScope.drawSunRays(origin: Offset, length: Float, color: Color, count: Int) {
    val step = 360f / count
    for (i in 0 until count) {
        rotate(degrees = i * step, pivot = origin) {
            val ray = Path().apply {
                moveTo(origin.x, origin.y)
                lineTo(origin.x - 10.dp.toPx(), origin.y - length)
                lineTo(origin.x + 10.dp.toPx(), origin.y - length)
                close()
            }
            drawPath(ray, color = color)
        }
    }
}

private fun DrawScope.drawFireworkBurst(center: Offset, radius: Float, color: Color) {
    val rays = 14
    for (i in 0 until rays) {
        val a = (i * 360.0 / rays) * PI / 180.0
        val innerR = radius * 0.22f
        val midR = radius * (if (i % 2 == 0) 0.72f else 0.52f)
        val endR = radius * (if (i % 2 == 0) 1.0f else 0.74f)
        val start = Offset(center.x + (innerR * cos(a)).toFloat(), center.y + (innerR * sin(a)).toFloat())
        val end = Offset(center.x + (endR * cos(a)).toFloat(), center.y + (endR * sin(a)).toFloat())
        drawLine(color = color, start = start, end = end, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = color, radius = (if (i % 2 == 0) 2.6 else 1.8).dp.toPx(), center = end)
        drawCircle(color = color.copy(alpha = color.alpha * 0.6f), radius = 1.2.dp.toPx(), center = Offset(center.x + (midR * cos(a)).toFloat(), center.y + (midR * sin(a)).toFloat()))
    }
}

private fun DrawScope.drawDiamondSparkles(w: Float, h: Float, color: Color) {
    val pts = listOf(
        Offset(w * 0.14f, h * 0.18f) to 4.5f,
        Offset(w * 0.34f, h * 0.12f) to 3.0f,
        Offset(w * 0.56f, h * 0.20f) to 3.6f,
        Offset(w * 0.68f, h * 0.14f) to 5.0f,
        Offset(w * 0.94f, h * 0.18f) to 3.5f,
        Offset(w * 0.64f, h * 0.58f) to 2.8f,
    )
    pts.forEach { (c, s) ->
        val r = s.dp.toPx()
        val p = Path().apply {
            moveTo(c.x, c.y - r)
            lineTo(c.x + r * 0.32f, c.y - r * 0.32f)
            lineTo(c.x + r, c.y)
            lineTo(c.x + r * 0.32f, c.y + r * 0.32f)
            lineTo(c.x, c.y + r)
            lineTo(c.x - r * 0.32f, c.y + r * 0.32f)
            lineTo(c.x - r, c.y)
            lineTo(c.x - r * 0.32f, c.y - r * 0.32f)
            close()
        }
        drawPath(p, color = color)
    }
}

private fun DrawScope.drawSeljukStar(center: Offset, r: Float, color: Color) {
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
}

/** Balloons strictly placed on the LEFT side (x <= 0.34w) so the right-side Turkish crescent is completely unobstructed. */
private fun DrawScope.drawBalloonsLeftZone(w: Float, h: Float, accent: Color, onBg: Color, pulse: Float) {
    val lift = (pulse - 0.5f) * 6.dp.toPx()
    val balloons = listOf(
        Triple(Offset(w * 0.10f, h * 0.28f + lift), 14.dp.toPx(), accent.copy(alpha = 0.24f)),
        Triple(Offset(w * 0.21f, h * 0.15f - lift), 11.dp.toPx(), onBg.copy(alpha = 0.16f)),
        Triple(Offset(w * 0.31f, h * 0.34f + lift * 0.7f), 10.dp.toPx(), accent.copy(alpha = 0.18f)),
    )
    balloons.forEach { (c, r, col) ->
        drawOval(color = col, topLeft = Offset(c.x - r * 0.85f, c.y - r), size = Size(r * 1.7f, r * 2f))
        // Subtle glossy highlight arc
        drawOval(
            color = Color.White.copy(alpha = 0.16f),
            topLeft = Offset(c.x - r * 0.48f, c.y - r * 0.65f),
            size = Size(r * 0.38f, r * 0.62f),
        )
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

private fun DrawScope.drawLaurelArc(center: Offset, radius: Float, color: Color) {
    drawArc(
        color = color,
        startAngle = 120f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = 2.dp.toPx()),
    )
    drawArc(
        color = color,
        startAngle = -60f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = 2.dp.toPx()),
    )
    for (angle in listOf(140, 165, 190, 215, -40, -15, 10, 35)) {
        val rad = angle * PI / 180.0
        val p = Offset(center.x + (radius * cos(rad)).toFloat(), center.y + (radius * sin(rad)).toFloat())
        rotate(degrees = angle.toFloat() + 90f, pivot = p) {
            drawOval(color = color, topLeft = Offset(p.x - 2.5.dp.toPx(), p.y - 6.dp.toPx()), size = Size(5.dp.toPx(), 12.dp.toPx()))
        }
    }
}

private fun DrawScope.drawTorchSilhouette(base: Offset, height: Float, handleColor: Color, flameColor: Color) {
    val handleTop = base.y - height * 0.56f
    val handle = Path().apply {
        moveTo(base.x - 4.dp.toPx(), base.y)
        lineTo(base.x + 4.dp.toPx(), base.y)
        lineTo(base.x + 9.dp.toPx(), handleTop)
        lineTo(base.x - 9.dp.toPx(), handleTop)
        close()
    }
    drawPath(handle, color = handleColor)
    drawRoundRect(
        color = handleColor,
        topLeft = Offset(base.x - 13.dp.toPx(), handleTop - 5.dp.toPx()),
        size = Size(26.dp.toPx(), 7.dp.toPx()),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
    val flame = Path().apply {
        moveTo(base.x, handleTop - height * 0.44f)
        quadraticTo(base.x + 15.dp.toPx(), handleTop - height * 0.16f, base.x, handleTop - 4.dp.toPx())
        quadraticTo(base.x - 15.dp.toPx(), handleTop - height * 0.16f, base.x, handleTop - height * 0.44f)
        close()
    }
    drawPath(flame, color = flameColor)
}

private fun DrawScope.drawGearSilhouette(center: Offset, radius: Float, color: Color) {
    val teeth = 12
    val outer = Path()
    for (i in 0 until teeth * 2) {
        val r = if (i % 2 == 0) radius else radius * 0.80f
        val a1 = ((i * 180.0 / teeth) - 4.5) * PI / 180.0
        val a2 = ((i * 180.0 / teeth) + 4.5) * PI / 180.0
        val p1 = Offset(center.x + (r * cos(a1)).toFloat(), center.y + (r * sin(a1)).toFloat())
        val p2 = Offset(center.x + (r * cos(a2)).toFloat(), center.y + (r * sin(a2)).toFloat())
        if (i == 0) outer.moveTo(p1.x, p1.y) else outer.lineTo(p1.x, p1.y)
        outer.lineTo(p2.x, p2.y)
    }
    outer.close()
    val hole = Path().apply { addOval(Rect(center = center, radius = radius * 0.36f)) }
    drawPath(Path.combine(PathOperation.Difference, outer, hole), color = color)
}

private fun DrawScope.drawDetailedBridge(w: Float, h: Float, color: Color, lightColor: Color) {
    val deckY = h * 0.80f
    val t1 = w * 0.62f
    val t2 = w * 0.90f
    val topY = h * 0.32f
    listOf(t1, t2).forEach { tx ->
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY), size = Size(4.dp.toPx(), deckY - topY))
        drawRect(color = color, topLeft = Offset(tx + 5.dp.toPx(), topY), size = Size(4.dp.toPx(), deckY - topY))
        // Crossbeams
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY + 12.dp.toPx()), size = Size(13.dp.toPx(), 2.5.dp.toPx()))
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), topY + 28.dp.toPx()), size = Size(13.dp.toPx(), 2.5.dp.toPx()))
        drawCircle(color = lightColor, radius = 3.dp.toPx(), center = Offset(tx + 2.5.dp.toPx(), topY - 2.dp.toPx()))
    }
    val cable = Path().apply {
        moveTo(w * 0.44f, deckY)
        quadraticTo(w * 0.53f, h * 0.60f, t1 + 2.dp.toPx(), topY + 2.dp.toPx())
        quadraticTo((t1 + t2) * 0.5f, h * 0.66f, t2 + 2.dp.toPx(), topY + 2.dp.toPx())
        quadraticTo(w * 0.96f, h * 0.58f, w, deckY - 12.dp.toPx())
    }
    drawPath(cable, color = color, style = Stroke(width = 2.dp.toPx()))
    // Vertical suspender cables
    val steps = 8
    for (i in 1 until steps) {
        val frac = i.toFloat() / steps
        val x = t1 + (t2 - t1) * frac
        val midCurve = 4f * frac * (1f - frac)
        val yTop = topY + 2.dp.toPx() + midCurve * (h * 0.66f - topY - 2.dp.toPx()) * 0.5f
        drawLine(color = color.copy(alpha = color.alpha * 0.7f), start = Offset(x, yTop), end = Offset(x, deckY), strokeWidth = 1.dp.toPx())
    }
    drawLine(color = color, start = Offset(w * 0.40f, deckY), end = Offset(w, deckY), strokeWidth = 3.dp.toPx())
    // Subtle water ripples
    drawLine(color = lightColor.copy(alpha = 0.22f), start = Offset(w * 0.52f, deckY + 10.dp.toPx()), end = Offset(w * 0.72f, deckY + 10.dp.toPx()), strokeWidth = 1.5.dp.toPx())
    drawLine(color = lightColor.copy(alpha = 0.16f), start = Offset(w * 0.76f, deckY + 16.dp.toPx()), end = Offset(w * 0.94f, deckY + 16.dp.toPx()), strokeWidth = 1.5.dp.toPx())
}

private fun DrawScope.drawCanakkaleMonument(w: Float, h: Float, color: Color) {
    val baseY = h * 0.92f
    val topY = h * 0.40f
    val cx = w * 0.83f
    // Stepped platform base
    drawRect(color = color, topLeft = Offset(cx - 42.dp.toPx(), baseY - 6.dp.toPx()), size = Size(84.dp.toPx(), 6.dp.toPx()))
    // 4 monumental columns
    listOf(-26f, -10f, 10f, 26f).forEach { dx ->
        drawRect(
            color = color.copy(alpha = if (dx == -26f || dx == 26f) color.alpha else color.alpha * 0.75f),
            topLeft = Offset(cx + dx.dp.toPx() - 4.dp.toPx(), topY + 10.dp.toPx()),
            size = Size(8.dp.toPx(), baseY - topY - 16.dp.toPx()),
        )
    }
    // Roof slab
    drawRect(color = color, topLeft = Offset(cx - 34.dp.toPx(), topY), size = Size(68.dp.toPx(), 10.dp.toPx()))
    drawRect(color = color.copy(alpha = color.alpha * 0.65f), topLeft = Offset(cx - 31.dp.toPx(), topY - 4.dp.toPx()), size = Size(62.dp.toPx(), 4.dp.toPx()))
}

private fun DrawScope.drawClock0905(center: Offset, radius: Float, color: Color, accent: Color) {
    drawCircle(color = color, radius = radius, center = center, style = Stroke(width = 2.dp.toPx()))
    drawCircle(color = accent.copy(alpha = 0.25f), radius = radius * 1.22f, center = center, style = Stroke(width = 1.dp.toPx()))
    // 12 hour tick marks
    for (i in 0 until 12) {
        val a = (i * 30.0 - 90.0) * PI / 180.0
        val inner = radius * (if (i % 3 == 0) 0.78f else 0.86f)
        drawLine(
            color = color,
            start = Offset(center.x + (inner * cos(a)).toFloat(), center.y + (inner * sin(a)).toFloat()),
            end = Offset(center.x + (radius * 0.94f * cos(a)).toFloat(), center.y + (radius * 0.94f * sin(a)).toFloat()),
            strokeWidth = (if (i % 3 == 0) 2.0 else 1.1).dp.toPx(),
        )
    }
    // Exact 09:05 hands
    drawLine(color = color, start = center, end = Offset(center.x - radius * 0.54f, center.y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
    val minRad = (-60.0) * PI / 180.0
    drawLine(color = color, start = center, end = Offset(center.x + (radius * 0.72f * cos(minRad)).toFloat(), center.y + (radius * 0.72f * sin(minRad)).toFloat()), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(color = accent, radius = 3.dp.toPx(), center = center)
}

private fun DrawScope.drawInfinitySymbol(center: Offset, halfSpan: Float, color: Color) {
    val r = halfSpan * 0.44f
    drawCircle(color = color, radius = r, center = Offset(center.x - r * 0.92f, center.y), style = Stroke(width = 2.5.dp.toPx()))
    drawCircle(color = color, radius = r, center = Offset(center.x + r * 0.92f, center.y), style = Stroke(width = 2.5.dp.toPx()))
}

private fun DrawScope.drawOrnateLantern(top: Offset, drop: Float, scale: Float, bodyColor: Color, trimColor: Color) {
    val bottomCord = top.y + drop
    drawLine(color = trimColor, start = top, end = Offset(top.x, bottomCord), strokeWidth = 1.4.dp.toPx())
    val rw = 14.dp.toPx() * scale
    val rh = 20.dp.toPx() * scale
    // Domed cap
    drawArc(
        color = trimColor,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(top.x - rw * 0.65f, bottomCord - rh * 0.1f),
        size = Size(rw * 1.3f, rh * 0.55f),
    )
    // Lantern glass body
    drawOval(
        color = bodyColor,
        topLeft = Offset(top.x - rw * 0.85f, bottomCord + rh * 0.18f),
        size = Size(rw * 1.7f, rh * 1.3f),
    )
    // Decorative ribs
    drawOval(
        color = trimColor,
        topLeft = Offset(top.x - rw * 0.45f, bottomCord + rh * 0.18f),
        size = Size(rw * 0.9f, rh * 1.3f),
        style = Stroke(width = 1.dp.toPx()),
    )
    // Bottom tassel
    drawLine(
        color = trimColor,
        start = Offset(top.x, bottomCord + rh * 1.48f),
        end = Offset(top.x, bottomCord + rh * 1.92f),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawMosqueSilhouette(w: Float, h: Float, color: Color) {
    val baseY = h * 0.92f
    val cx = w * 0.82f
    // Main dome
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset(cx - 28.dp.toPx(), h * 0.56f),
        size = Size(56.dp.toPx(), 46.dp.toPx()),
    )
    drawRect(color = color, topLeft = Offset(cx - 28.dp.toPx(), h * 0.72f), size = Size(56.dp.toPx(), baseY - h * 0.72f))
    // Twin minarets
    listOf(-38f, 32f).forEach { dx ->
        drawRect(color = color, topLeft = Offset(cx + dx.dp.toPx(), h * 0.44f), size = Size(6.dp.toPx(), baseY - h * 0.44f))
        val spire = Path().apply {
            moveTo(cx + dx.dp.toPx() + 3.dp.toPx(), h * 0.34f)
            lineTo(cx + dx.dp.toPx() + 6.5.dp.toPx(), h * 0.44f)
            lineTo(cx + dx.dp.toPx() - 0.5.dp.toPx(), h * 0.44f)
            close()
        }
        drawPath(spire, color = color)
    }
    // Base horizon line
    drawLine(color = color.copy(alpha = color.alpha * 0.7f), start = Offset(w * 0.46f, baseY), end = Offset(w, baseY), strokeWidth = 2.dp.toPx())
}
