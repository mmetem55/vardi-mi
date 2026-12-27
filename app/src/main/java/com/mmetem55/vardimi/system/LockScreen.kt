package com.mmetem55.vardimi.system

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mmetem55.vardimi.MainActivity
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.UiPrefs
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Android 7–17 (API 24–37) compliant lock-screen display controller.
 *
 * When [UiPrefs.lockEnabled] is on, all public transit & city screens and the
 * silent quick-return notification are enabled automatically.
 */
object LockScreen {
    const val CHANNEL_ID = "vardimi_lock_screen"
    const val NOTIF_ID = 4207
    const val EXTRA_OPEN_LOCK = "lock_screen_open"

    enum class Surface {
        NONE, HOME, MAP, LINE, STOP, PLAN, FAVORITES, NEWS,
        LINES, STOPS, METROBUS, RAIL, CITY, PARK
    }

    data class ContextInfo(
        val surface: Surface = Surface.NONE,
        val label: String = "",
        val lineCode: String? = null,
        val stopCode: Int? = null,
    )

    val locked = MutableStateFlow(false)
    val preview = MutableStateFlow(false)
    val current = MutableStateFlow(ContextInfo())
    val lastLine = MutableStateFlow<String?>(null)
    val lastStop = MutableStateFlow<Int?>(null)

    private var receiver: BroadcastReceiver? = null

    fun isKeyguardLocked(ctx: Context): Boolean {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked
    }

    fun isEligible(info: ContextInfo = current.value): Boolean =
        UiPrefs.lockEnabled.value && info.surface != Surface.NONE

    fun updateContext(surface: Surface, label: String, lineCode: String? = null, stopCode: Int? = null) {
        if (!lineCode.isNullOrBlank()) lastLine.value = lineCode
        if (stopCode != null) lastStop.value = stopCode
        current.value = ContextInfo(surface, label, lineCode, stopCode)
    }

    /** Applies official Android lock-screen APIs safely across API 24–37. */
    fun apply(activity: Activity) {
        val allowed = isEligible()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(allowed)
            activity.setTurnScreenOn(allowed)
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (allowed) activity.window.addFlags(flags) else activity.window.clearFlags(flags)
        }
        syncNotification(activity)
    }

    fun register(activity: Activity) {
        locked.value = isKeyguardLocked(activity)
        apply(activity)
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        locked.value = true
                        syncNotification(context)
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        locked.value = isKeyguardLocked(context)
                        apply(activity)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        locked.value = false
                        preview.value = false
                        cancelNotification(context)
                        apply(activity)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                activity.registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                activity.registerReceiver(r, filter)
            }
            receiver = r
        }
    }

    fun unregister(activity: Activity) {
        receiver?.let { runCatching { activity.unregisterReceiver(it) } }
        receiver = null
    }

    fun requestUnlock(activity: Activity, onUnlocked: () -> Unit = {}) {
        preview.value = false
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            onUnlocked()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    locked.value = false
                    apply(activity)
                    onUnlocked()
                }
            })
        } else {
            @Suppress("DEPRECATION")
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
            onUnlocked()
        }
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Kilit ekranı hızlı erişim",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Kilit ekranında son açık ekranlara tek dokunuşla dönüş."
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    fun syncNotification(ctx: Context) {
        if (!UiPrefs.lockEnabled.value || !isEligible() || !Notifier.allowed(ctx)) {
            cancelNotification(ctx)
            return
        }
        ensureChannel(ctx)
        val info = current.value
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_LOCK, true)
            info.lineCode?.let { putExtra("line", it) }
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(ctx, NOTIF_ID, openIntent, piFlags)
        val title = if (info.label.isNotBlank()) "Vardı mı? · ${info.label}" else "Vardı mı?"
        val body = when (info.surface) {
            Surface.HOME -> "Ana sayfa kilit ekranında hazır"
            Surface.MAP -> "Canlı harita kilit ekranında hazır"
            Surface.LINE -> "Hat takibi kilit ekranında hazır"
            Surface.STOP -> "Yaklaşan otobüsler kilit ekranında hazır"
            Surface.PLAN -> "Nasıl Giderim? kilit ekranında hazır"
            Surface.FAVORITES -> "Favoriler kilit ekranında hazır"
            Surface.NEWS -> "Duyurular kilit ekranında hazır"
            Surface.LINES -> "Hat listesi kilit ekranında hazır"
            Surface.STOPS -> "Durak arama kilit ekranında hazır"
            Surface.METROBUS -> "Metrobüs kilit ekranında hazır"
            Surface.RAIL -> "Raylı sistemler kilit ekranında hazır"
            Surface.CITY -> "Şehir verileri kilit ekranında hazır"
            Surface.PARK -> "Otoparklar kilit ekranında hazır"
            Surface.NONE -> "Açmak için dokun"
        }
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bus_mono)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, notif) }
    }

    fun cancelNotification(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIF_ID) }
    }

    fun openAppSettings(ctx: Context) {
        runCatching {
            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", ctx.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        }
    }
}
