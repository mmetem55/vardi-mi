package com.mmetem55.vardimi.system

import android.content.Context
import android.graphics.*
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.SpecialDays.Motif
import com.mmetem55.vardimi.data.SpecialDays.SpecialDay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Android Canvas art renderer for rich special-day notifications.
 * Safe to invoke from background JobService without Compose.
 */
object SpecialDayArt {

    @DrawableRes
    fun iconRes(motif: Motif): Int = when (motif) {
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

    /** Circular themed emblem for Notification.setLargeIcon (API 24+). */
    fun renderBadgeBitmap(ctx: Context, day: SpecialDay, sizePx: Int = 192): Bitmap? = runCatching {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = sizePx / 2f
        val r = sizePx / 2f - 4f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, sizePx.toFloat(), sizePx.toFloat(),
                day.bgColor.toInt(), day.bgColorEnd.toInt(),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawCircle(cx, cx, r, bg)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.032f
            color = withAlpha(day.accentColor.toInt(), 180)
        }
        c.drawCircle(cx, cx, r - sizePx * 0.025f, ring)

        val d = ContextCompat.getDrawable(ctx, iconRes(day.motif))?.mutate()
        if (d != null) {
            d.setTint(day.onBgColor.toInt())
            val pad = (sizePx * 0.25f).toInt()
            d.setBounds(pad, pad, sizePx - pad, sizePx - pad)
            d.draw(c)
        }
        bmp
    }.getOrNull()

    /** Wide themed banner for NotificationCompat.BigPictureStyle (expanded notification). */
    fun renderBannerBitmap(
        ctx: Context,
        day: SpecialDay,
        freeBadge: String? = null,
        widthPx: Int = 1080,
        heightPx: Int = 420,
    ): Bitmap? = runCatching {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = widthPx.toFloat()
        val h = heightPx.toFloat()

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(day.bgColor.toInt(), day.bgColorEnd.toInt(), darken(day.bgColorEnd.toInt(), 0.72f)),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w, h, bgPaint)

        // Ambient glow behind right motif zone
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.80f, h * 0.50f, h * 0.85f,
                withAlpha(day.accentColor.toInt(), if (day.isCommemoration) 55 else 92),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        c.drawCircle(w * 0.80f, h * 0.50f, h * 0.85f, glow)

        val fgSoft = withAlpha(day.onBgColor.toInt(), 62)
        val accentSoft = withAlpha(day.accentColor.toInt(), 96)

        // Motif artwork kept cleanly on the right side (left side reserved for typography)
        when (day.motif) {
            Motif.REPUBLIC, Motif.VICTORY -> {
                drawSunRays(c, w * 0.80f, h * 0.50f, h * 0.95f, withAlpha(day.accentColor.toInt(), 30), 14)
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.50f, h * 0.25f, withAlpha(day.onBgColor.toInt(), 88))
            }
            Motif.BALLOONS -> {
                // Keep Turkish crescent & star completely clear on right
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.48f, h * 0.23f, withAlpha(day.onBgColor.toInt(), 88))
                // Small subtle balloons tucked at far bottom-right edge away from crescent
                drawBalloon(c, w * 0.94f, h * 0.72f, 22f, accentSoft)
                drawBalloon(c, w * 0.62f, h * 0.82f, 16f, fgSoft)
            }
            Motif.FIREWORKS -> {
                drawFirework(c, w * 0.80f, h * 0.44f, h * 0.34f, accentSoft)
                drawFirework(c, w * 0.66f, h * 0.24f, h * 0.18f, fgSoft)
            }
            Motif.BRIDGE -> {
                drawBridge(c, w, h, fgSoft, accentSoft)
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.28f, h * 0.13f, withAlpha(day.onBgColor.toInt(), 75))
            }
            Motif.MONUMENT -> {
                drawMonument(c, w * 0.80f, h * 0.92f, h * 0.54f, fgSoft)
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.24f, h * 0.13f, withAlpha(day.onBgColor.toInt(), 75))
            }
            Motif.INFINITY_0905 -> {
                drawClock0905(c, w * 0.80f, h * 0.50f, h * 0.29f, withAlpha(day.onBgColor.toInt(), 82), accentSoft)
            }
            Motif.LANTERNS -> {
                drawLantern(c, w * 0.75f, 0f, h * 0.28f, accentSoft, fgSoft)
                drawLantern(c, w * 0.88f, 0f, h * 0.14f, fgSoft, accentSoft)
            }
            Motif.CRESCENT_ARCH -> {
                drawMosque(c, w * 0.80f, h * 0.92f, fgSoft)
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.28f, h * 0.15f, withAlpha(day.accentColor.toInt(), 88))
            }
            Motif.SOLIDARITY -> {
                drawGear(c, w * 0.81f, h * 0.50f, h * 0.29f, fgSoft)
            }
            Motif.TORCH -> {
                drawSunRays(c, w * 0.80f, h * 0.55f, h * 0.85f, withAlpha(day.accentColor.toInt(), 28), 10)
                drawTurkishCrescentStar(c, w * 0.74f, h * 0.44f, h * 0.22f, withAlpha(day.onBgColor.toInt(), 82))
            }
        }

        // Crisp left typography
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = day.accentColor.toInt()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        c.drawText(day.dateBadge, 64f, 128f, badgePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = day.onBgColor.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleText = if (day.title.length > 26) day.title.take(25) + "…" else day.title
        c.drawText(titleText, 64f, 200f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(day.onBgColor.toInt(), 220)
            textSize = 28f
        }
        val greetText = if (day.heroGreeting.length > 42) day.heroGreeting.take(41) + "…" else day.heroGreeting
        c.drawText(greetText, 64f, 256f, subPaint)

        if (!freeBadge.isNullOrBlank()) {
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(day.onBgColor.toInt(), 46)
            }
            val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = day.onBgColor.toInt()
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val tw = pillTextPaint.measureText(freeBadge)
            val rect = RectF(64f, 294f, 64f + tw + 44f, 344f)
            c.drawRoundRect(rect, 25f, 25f, pillPaint)
            c.drawText(freeBadge, 86f, 327f, pillTextPaint)
        }

        // Small crisp vector icon badge on bottom-left accent if no freeBadge
        val icon = ContextCompat.getDrawable(ctx, iconRes(day.motif))?.mutate()
        if (icon != null && freeBadge.isNullOrBlank()) {
            val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(day.accentColor.toInt(), 70) }
            c.drawCircle(86f, 324f, 22f, chipPaint)
            icon.setTint(day.onBgColor.toInt())
            icon.setBounds(72, 310, 100, 338)
            icon.draw(c)
        }

        bmp
    }.getOrNull()

    /** Official Law 2893 crescent & left-pointing 5-pointed star using Path.Op.DIFFERENCE. */
    private fun drawTurkishCrescentStar(c: Canvas, cx: Float, cy: Float, rOut: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val outer = Path().apply { addCircle(cx, cy, rOut, Path.Direction.CW) }
        val inner = Path().apply { addCircle(cx + rOut * 0.25f, cy, rOut * 0.80f, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        c.drawPath(outer, p)

        val sx = cx + rOut * 1.4167f
        val sOut = rOut * 0.50f
        val sIn = sOut * 0.381966f
        val star = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) sOut else sIn
            val a = (180.0 + i * 36.0) * PI / 180.0
            val px = sx + (r * cos(a)).toFloat()
            val py = cy + (r * sin(a)).toFloat()
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        c.drawPath(star, p)
    }

    private fun drawSunRays(c: Canvas, ox: Float, oy: Float, len: Float, color: Int, count: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val step = 360f / count
        for (i in 0 until count) {
            c.save()
            c.rotate(i * step, ox, oy)
            val ray = Path().apply {
                moveTo(ox, oy)
                lineTo(ox - 18f, oy - len)
                lineTo(ox + 18f, oy - len)
                close()
            }
            c.drawPath(ray, p)
            c.restore()
        }
    }

    private fun drawFirework(c: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 14) {
            val a = (i * 360.0 / 14.0) * PI / 180.0
            val endR = radius * (if (i % 2 == 0) 1f else 0.72f)
            val ex = cx + (endR * cos(a)).toFloat()
            val ey = cy + (endR * sin(a)).toFloat()
            c.drawLine(cx + (radius * 0.22f * cos(a)).toFloat(), cy + (radius * 0.22f * sin(a)).toFloat(), ex, ey, p)
            c.drawCircle(ex, ey, if (i % 2 == 0) 5f else 3f, p)
        }
    }

    private fun drawBalloon(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawOval(cx - r * 0.85f, cy - r, cx + r * 0.85f, cy + r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        c.drawLine(cx, cy + r, cx, cy + r + 32f, p)
    }

    private fun drawBridge(c: Canvas, w: Float, h: Float, color: Int, light: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val deckY = h * 0.82f
        val topY = h * 0.36f
        val t1 = w * 0.68f
        val t2 = w * 0.90f
        listOf(t1, t2).forEach { tx ->
            c.drawRect(tx - 6f, topY, tx + 2f, deckY, p)
            c.drawRect(tx + 8f, topY, tx + 16f, deckY, p)
            c.drawCircle(tx + 5f, topY - 4f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = light })
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        val cable = Path().apply {
            moveTo(w * 0.56f, deckY)
            quadTo(w * 0.62f, h * 0.62f, t1 + 5f, topY + 4f)
            quadTo((t1 + t2) * 0.5f, h * 0.70f, t2 + 5f, topY + 4f)
            quadTo(w * 0.96f, h * 0.62f, w, deckY - 18f)
        }
        c.drawPath(cable, p)
        p.strokeWidth = 6f
        c.drawLine(w * 0.54f, deckY, w, deckY, p)
    }

    private fun drawMonument(c: Canvas, cx: Float, baseY: Float, h: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val topY = baseY - h
        c.drawRect(cx - 72f, baseY - 16f, cx + 72f, baseY, p)
        listOf(-46f, -18f, 18f, 46f).forEach { dx ->
            c.drawRect(cx + dx - 8f, topY + 24f, cx + dx + 8f, baseY - 16f, p)
        }
        c.drawRect(cx - 60f, topY, cx + 60f, topY + 24f, p)
    }

    private fun drawClock0905(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, accent: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawCircle(cx, cy, r, p)
        c.drawLine(cx, cy, cx - r * 0.54f, cy, p)
        val mr = (-60.0) * PI / 180.0
        c.drawLine(cx, cy, cx + (r * 0.72f * cos(mr)).toFloat(), cy + (r * 0.72f * sin(mr)).toFloat(), p)
        c.drawCircle(cx, cy, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = accent })
    }

    private fun drawLantern(c: Canvas, cx: Float, topY: Float, drop: Float, body: Int, trim: Int) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = trim; strokeWidth = 3f }
        c.drawLine(cx, topY, cx, topY + drop, tp)
        c.drawOval(cx - 28f, topY + drop, cx + 28f, topY + drop + 76f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = body })
        c.drawLine(cx, topY + drop + 76f, cx, topY + drop + 104f, tp)
    }

    private fun drawMosque(c: Canvas, cx: Float, baseY: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawArc(cx - 64f, baseY - 120f, cx + 64f, baseY - 12f, 180f, 180f, true, p)
        c.drawRect(cx - 64f, baseY - 66f, cx + 64f, baseY, p)
        listOf(-86f, 70f).forEach { dx ->
            c.drawRect(cx + dx, baseY - 156f, cx + dx + 14f, baseY, p)
            val spire = Path().apply {
                moveTo(cx + dx + 7f, baseY - 186f)
                lineTo(cx + dx + 16f, baseY - 156f)
                lineTo(cx + dx - 2f, baseY - 156f)
                close()
            }
            c.drawPath(spire, p)
        }
    }

    private fun drawGear(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val outer = Path()
        for (i in 0 until 24) {
            val rr = if (i % 2 == 0) r else r * 0.80f
            val a1 = ((i * 15.0) - 4.0) * PI / 180.0
            val a2 = ((i * 15.0) + 4.0) * PI / 180.0
            val p1x = cx + (rr * cos(a1)).toFloat()
            val p1y = cy + (rr * sin(a1)).toFloat()
            val p2x = cx + (rr * cos(a2)).toFloat()
            val p2y = cy + (rr * sin(a2)).toFloat()
            if (i == 0) outer.moveTo(p1x, p1y) else outer.lineTo(p1x, p1y)
            outer.lineTo(p2x, p2y)
        }
        outer.close()
        val hole = Path().apply { addCircle(cx, cy, r * 0.36f, Path.Direction.CW) }
        outer.op(hole, Path.Op.DIFFERENCE)
        c.drawPath(outer, p)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun darken(color: Int, factor: Float): Int =
        Color.argb(
            Color.alpha(color),
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255),
        )
}
