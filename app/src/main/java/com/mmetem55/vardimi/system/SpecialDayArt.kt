package com.mmetem55.vardimi.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.SpecialDays.Motif
import com.mmetem55.vardimi.data.SpecialDays.SpecialDay

/**
 * Pure Android XML VectorDrawable renderer for themed special-day notifications.
 * Uses dedicated monochrome small icons (status bar) and dedicated multi-layered
 * themed medallion XML drawables (notification largeIcon). Zero banner images.
 */
object SpecialDayArt {

    /** Monochrome white 24dp vector icon for the status bar (setSmallIcon). */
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

    /** Multi-layered themed 48dp XML medallion icon for the notification (setLargeIcon). */
    @DrawableRes
    fun medallionRes(motif: Motif): Int = when (motif) {
        Motif.FIREWORKS -> R.drawable.ic_notif_sd_yilbasi
        Motif.MONUMENT -> R.drawable.ic_notif_sd_18_mart
        Motif.BALLOONS -> R.drawable.ic_notif_sd_23_nisan
        Motif.SOLIDARITY -> R.drawable.ic_notif_sd_1_mayis
        Motif.TORCH -> R.drawable.ic_notif_sd_19_mayis
        Motif.BRIDGE -> R.drawable.ic_notif_sd_15_temmuz
        Motif.VICTORY -> R.drawable.ic_notif_sd_30_agustos
        Motif.REPUBLIC -> R.drawable.ic_notif_sd_29_ekim
        Motif.INFINITY_0905 -> R.drawable.ic_notif_sd_10_kasim
        Motif.LANTERNS -> R.drawable.ic_notif_sd_ramazan
        Motif.CRESCENT_ARCH -> R.drawable.ic_notif_sd_kurban
    }

    /** Inflates the day's dedicated XML medallion VectorDrawable into a crisp Bitmap for setLargeIcon. */
    fun renderBadgeBitmap(ctx: Context, day: SpecialDay, sizePx: Int = 192): Bitmap? = runCatching {
        val drawable = ContextCompat.getDrawable(ctx, medallionRes(day.motif))?.mutate() ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bmp
    }.getOrNull()
}
