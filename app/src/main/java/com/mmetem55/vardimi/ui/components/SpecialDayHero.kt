package com.mmetem55.vardimi.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.data.SpecialDays
import com.mmetem55.vardimi.data.SpecialDays.Motif
import com.mmetem55.vardimi.data.SpecialDays.SpecialDay
import nl.dionsegijn.konfetti.compose.rememberReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun specialDayIcon(motif: Motif): ImageVector = when (motif) {
    Motif.FIREWORKS -> Icons.Filled.Celebration
    Motif.MONUMENT -> Icons.Filled.Shield
    Motif.BALLOONS -> Icons.Filled.Stars
    Motif.SOLIDARITY -> Icons.Filled.Groups
    Motif.TORCH -> Icons.Filled.Whatshot
    Motif.BRIDGE -> Icons.Filled.Flag
    Motif.VICTORY -> Icons.Filled.MilitaryTech
    Motif.REPUBLIC -> Icons.Filled.Flag
    Motif.INFINITY_0905 -> Icons.Filled.Schedule
    Motif.LANTERNS -> Icons.Filled.NightsStay
    Motif.CRESCENT_ARCH -> Icons.Filled.Mosque
}

/**
 * Rich vector backdrop drawn behind the Home hero on official Turkish special days.
 * Respects reduced-motion settings cleanly.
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
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }

    val accent = Color(day.accentColor)
    val onBg = Color(day.onBgColor)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient radial glow behind right side of hero
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = (if (day.isCommemoration) 0.14f else 0.22f) + pulse * 0.05f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.84f, h * 0.34f),
                radius = w * 0.56f,
            ),
            radius = w * 0.56f,
            center = Offset(w * 0.84f, h * 0.34f),
        )

        when (day.motif) {
            Motif.REPUBLIC, Motif.VICTORY -> {
                drawSunRays(Offset(w * 0.86f, h * 0.40f), w * 0.58f, accent.copy(alpha = 0.08f + pulse * 0.03f), count = 14)
                drawCrescentStar(Offset(w * 0.85f, h * 0.36f), h * 0.20f, onBg.copy(alpha = 0.15f), Color(day.bgColor))
                drawSparkles(w, h, accent.copy(alpha = 0.38f + pulse * 0.2f))
            }
            Motif.TORCH -> {
                drawSunRays(Offset(w * 0.84f, h * 0.52f), w * 0.50f, accent.copy(alpha = 0.10f + pulse * 0.04f), count = 10)
                drawCrescentStar(Offset(w * 0.84f, h * 0.30f), h * 0.17f, onBg.copy(alpha = 0.16f), Color(day.bgColor))
                drawSparkles(w, h, onBg.copy(alpha = 0.24f + pulse * 0.12f))
            }
            Motif.BALLOONS -> {
                drawBalloons(w, h, accent, onBg, pulse)
                drawCrescentStar(Offset(w * 0.84f, h * 0.32f), h * 0.15f, onBg.copy(alpha = 0.15f), Color(day.bgColor))
            }
            Motif.FIREWORKS -> {
                drawFireworkBurst(Offset(w * 0.82f, h * 0.30f), h * 0.28f, accent.copy(alpha = 0.26f + pulse * 0.12f))
                drawFireworkBurst(Offset(w * 0.16f, h * 0.26f), h * 0.18f, onBg.copy(alpha = 0.15f + pulse * 0.08f))
                drawFireworkBurst(Offset(w * 0.62f, h * 0.18f), h * 0.14f, accent.copy(alpha = 0.18f + pulse * 0.10f))
                drawSparkles(w, h, onBg.copy(alpha = 0.30f))
            }
            Motif.SOLIDARITY -> {
                drawSunRays(Offset(w * 0.50f, h * 0.92f), w * 0.72f, accent.copy(alpha = 0.09f + pulse * 0.03f), count = 16)
                drawCrescentStar(Offset(w * 0.86f, h * 0.34f), h * 0.15f, onBg.copy(alpha = 0.13f), Color(day.bgColor))
            }
            Motif.BRIDGE -> {
                drawBridgeSilhouette(w, h, onBg.copy(alpha = 0.11f), accent.copy(alpha = 0.28f + pulse * 0.10f))
                drawCrescentStar(Offset(w * 0.85f, h * 0.26f), h * 0.14f, onBg.copy(alpha = 0.14f), Color(day.bgColor))
            }
            Motif.MONUMENT -> {
                drawSunRays(Offset(w * 0.84f, h * 0.85f), w * 0.55f, accent.copy(alpha = 0.08f), count = 12)
                drawMonumentSilhouette(w, h, onBg.copy(alpha = 0.13f))
                drawCrescentStar(Offset(w * 0.84f, h * 0.26f), h * 0.13f, onBg.copy(alpha = 0.14f), Color(day.bgColor))
            }
            Motif.INFINITY_0905 -> {
                // Dignified infinity silhouette & subtle soft starlight
                drawInfinitySymbol(Offset(w * 0.82f, h * 0.38f), w * 0.18f, onBg.copy(alpha = 0.14f))
                drawCircle(
                    color = onBg.copy(alpha = 0.08f),
                    radius = h * 0.28f,
                    center = Offset(w * 0.82f, h * 0.38f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.06f),
                    radius = h * 0.38f,
                    center = Offset(w * 0.82f, h * 0.38f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            Motif.LANTERNS -> {
                drawLantern(Offset(w * 0.78f, h * 0.04f), h * 0.30f, accent.copy(alpha = 0.24f + pulse * 0.1f))
                drawLantern(Offset(w * 0.90f, h * 0.00f), h * 0.22f, onBg.copy(alpha = 0.18f + pulse * 0.06f))
                drawCrescentStar(Offset(w * 0.18f, h * 0.28f), h * 0.15f, accent.copy(alpha = 0.18f), Color(day.bgColor))
                drawSparkles(w, h, accent.copy(alpha = 0.32f + pulse * 0.16f))
            }
            Motif.CRESCENT_ARCH -> {
                drawArchPattern(w, h, accent.copy(alpha = 0.12f))
                drawCrescentStar(Offset(w * 0.84f, h * 0.32f), h * 0.18f, accent.copy(alpha = 0.20f), Color(day.bgColor))
                drawSparkles(w, h, onBg.copy(alpha = 0.22f))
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
            .background(onBg.copy(alpha = if (day.isCommemoration) 0.10f else 0.14f))
            .border(1.dp, onBg.copy(alpha = 0.20f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = specialDayIcon(day.motif),
                    contentDescription = null,
                    tint = onBg,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = day.dateBadge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = accent,
                )
                Text(
                    text = day.heroGreeting,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = onBg.copy(alpha = 0.94f),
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

private fun DrawScope.drawCrescentStar(center: Offset, radius: Float, fg: Color, bgCut: Color) {
    drawCircle(color = fg, radius = radius, center = center)
    drawCircle(color = bgCut.copy(alpha = 0.92f), radius = radius * 0.80f, center = Offset(center.x + radius * 0.28f, center.y))
    val starCenter = Offset(center.x + radius * 0.88f, center.y)
    val starPath = Path()
    val outer = radius * 0.34f
    val inner = outer * 0.40f
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer else inner
        val angle = (i * 36.0 - 90.0) * PI / 180.0
        val px = starCenter.x + (r * cos(angle)).toFloat()
        val py = starCenter.y + (r * sin(angle)).toFloat()
        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
    }
    starPath.close()
    drawPath(starPath, color = fg)
}

private fun DrawScope.drawSunRays(origin: Offset, length: Float, color: Color, count: Int) {
    val step = 360f / count
    for (i in 0 until count) {
        rotate(degrees = i * step, pivot = origin) {
            drawRect(
                color = color,
                topLeft = Offset(origin.x - 4.dp.toPx(), origin.y - length),
                size = Size(8.dp.toPx(), length),
            )
        }
    }
}

private fun DrawScope.drawFireworkBurst(center: Offset, radius: Float, color: Color) {
    val rays = 12
    for (i in 0 until rays) {
        val a = (i * 360.0 / rays) * PI / 180.0
        val start = Offset(center.x + (radius * 0.25f * cos(a)).toFloat(), center.y + (radius * 0.25f * sin(a)).toFloat())
        val end = Offset(center.x + (radius * cos(a)).toFloat(), center.y + (radius * sin(a)).toFloat())
        drawLine(color = color, start = start, end = end, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = color, radius = 2.5.dp.toPx(), center = end)
    }
}

private fun DrawScope.drawSparkles(w: Float, h: Float, color: Color) {
    val pts = listOf(
        Offset(w * 0.14f, h * 0.18f) to 2.2f,
        Offset(w * 0.34f, h * 0.12f) to 1.6f,
        Offset(w * 0.56f, h * 0.22f) to 2.0f,
        Offset(w * 0.71f, h * 0.15f) to 2.6f,
        Offset(w * 0.92f, h * 0.20f) to 1.8f,
        Offset(w * 0.65f, h * 0.56f) to 1.5f,
        Offset(w * 0.94f, h * 0.58f) to 2.2f,
    )
    pts.forEach { (p, r) -> drawCircle(color = color, radius = r.dp.toPx(), center = p) }
}

private fun DrawScope.drawBalloons(w: Float, h: Float, accent: Color, onBg: Color, pulse: Float) {
    val lift = (pulse - 0.5f) * 6.dp.toPx()
    val balloons = listOf(
        Triple(Offset(w * 0.12f, h * 0.24f + lift), 14.dp.toPx(), accent.copy(alpha = 0.22f)),
        Triple(Offset(w * 0.22f, h * 0.14f - lift), 11.dp.toPx(), onBg.copy(alpha = 0.14f)),
        Triple(Offset(w * 0.74f, h * 0.18f - lift), 16.dp.toPx(), accent.copy(alpha = 0.20f)),
        Triple(Offset(w * 0.91f, h * 0.44f + lift), 12.dp.toPx(), onBg.copy(alpha = 0.14f)),
    )
    balloons.forEach { (c, r, col) ->
        drawOval(color = col, topLeft = Offset(c.x - r * 0.85f, c.y - r), size = Size(r * 1.7f, r * 2f))
        drawLine(color = col, start = Offset(c.x, c.y + r), end = Offset(c.x, c.y + r + 18.dp.toPx()), strokeWidth = 1.dp.toPx())
    }
}

private fun DrawScope.drawBridgeSilhouette(w: Float, h: Float, color: Color, lightColor: Color) {
    val deckY = h * 0.82f
    // Two bridge towers
    listOf(w * 0.64f, w * 0.90f).forEach { tx ->
        drawRect(color = color, topLeft = Offset(tx - 4.dp.toPx(), h * 0.34f), size = Size(8.dp.toPx(), deckY - h * 0.34f))
        drawRect(color = color, topLeft = Offset(tx + 8.dp.toPx(), h * 0.34f), size = Size(5.dp.toPx(), deckY - h * 0.34f))
        drawCircle(color = lightColor, radius = 3.dp.toPx(), center = Offset(tx, h * 0.33f))
    }
    // Suspension cable curve
    val cable = Path().apply {
        moveTo(w * 0.46f, deckY)
        quadraticTo(w * 0.56f, h * 0.62f, w * 0.64f, h * 0.36f)
        quadraticTo(w * 0.77f, h * 0.68f, w * 0.90f, h * 0.36f)
        quadraticTo(w * 0.96f, h * 0.60f, w, deckY - 12.dp.toPx())
    }
    drawPath(cable, color = color, style = Stroke(width = 2.dp.toPx()))
    // Deck line
    drawLine(color = color, start = Offset(w * 0.42f, deckY), end = Offset(w, deckY), strokeWidth = 3.dp.toPx())
}

private fun DrawScope.drawMonumentSilhouette(w: Float, h: Float, color: Color) {
    val baseY = h * 0.92f
    val topY = h * 0.42f
    val cx = w * 0.84f
    val pw = 10.dp.toPx()
    drawRect(color = color, topLeft = Offset(cx - 24.dp.toPx(), topY), size = Size(pw, baseY - topY))
    drawRect(color = color, topLeft = Offset(cx + 14.dp.toPx(), topY), size = Size(pw, baseY - topY))
    drawRect(color = color, topLeft = Offset(cx - 32.dp.toPx(), topY), size = Size(64.dp.toPx(), 10.dp.toPx()))
}

private fun DrawScope.drawInfinitySymbol(center: Offset, halfSpan: Float, color: Color) {
    val r = halfSpan * 0.44f
    drawCircle(color = color, radius = r, center = Offset(center.x - r * 0.92f, center.y), style = Stroke(width = 3.dp.toPx()))
    drawCircle(color = color, radius = r, center = Offset(center.x + r * 0.92f, center.y), style = Stroke(width = 3.dp.toPx()))
}

private fun DrawScope.drawLantern(top: Offset, drop: Float, color: Color) {
    drawLine(color = color, start = top, end = Offset(top.x, top.y + drop), strokeWidth = 1.5.dp.toPx())
    val cy = top.y + drop + 14.dp.toPx()
    drawOval(color = color, topLeft = Offset(top.x - 10.dp.toPx(), cy - 14.dp.toPx()), size = Size(20.dp.toPx(), 28.dp.toPx()))
    drawRect(color = color, topLeft = Offset(top.x - 6.dp.toPx(), cy - 17.dp.toPx()), size = Size(12.dp.toPx(), 4.dp.toPx()))
}

private fun DrawScope.drawArchPattern(w: Float, h: Float, color: Color) {
    val step = 52.dp.toPx()
    var x = -step * 0.5f
    while (x < w + step) {
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(x, h * 0.46f),
            size = Size(step, h * 0.90f),
            style = Stroke(width = 1.5.dp.toPx()),
        )
        x += step
    }
}
