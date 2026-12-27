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
 * - API 27+ (Android 8.1+): Activity.setShowWhenLocked() & Activity.setTurnScreenOn()
 * - API 24–26 (Android 7.0–8.0): WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED & FLAG_TURN_SCREEN_ON
 * - API 26+: KeyguardManager.requestDismissKeyguard() for clean in-app unlock handoff
 * - Public visibility lock-screen notification (VISIBILITY_PUBLIC, silent IMPORTANCE_LOW)
 */
object LockScreen {
    const val CHANNEL_ID = "vardimi_lock_screen"
    const val NOTIF_ID = 4207
    const val EXTRA_OPEN_LOCK = "lock_screen_open"

    enum class Surface { NONE, MAP, LINE, STOP, PLAN }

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

    fun isKeyguardSecure(ctx: Context): Boolean {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardSecure
    }

    fun apiModeLabel(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            "Android ${Build.VERSION.RELEASE} · setShowWhenLocked (API 27+)"
        } else {
            "Android ${Build.VERSION.RELEASE} · Pencere bayrakları (API 24–26)"
        }

    fun isEligible(info: ContextInfo = current.value): Boolean {
        if (!UiPrefs.lockEnabled.value) return false
        return when (info.surface) {
            Surface.MAP -> UiPrefs.lockMap.value
            Surface.LINE -> UiPrefs.lockLine.value
            Surface.STOP -> UiPrefs.lockStop.value
            Surface.PLAN -> UiPrefs.lockPlan.value
            Surface.NONE -> false
        }
    }

    fun updateContext(surface: Surface, label: String, lineCode: String? = null, stopCode: Int? = null) {
        if (!lineCode.isNullOrBlank()) lastLine.value = lineCode
        if (stopCode != null) lastStop.value = stopCode
        current.value = ContextInfo(surface, label, lineCode, stopCode)
    }

    /** Applies official Android lock-screen window flags/APIs safely across API 24–37. */
    fun apply(activity: Activity) {
        val allowed = isEligible()
        val keepAwake = allowed && UiPrefs.lockKeepAwake.value && (locked.value || preview.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(allowed)
            activity.setTurnScreenOn(allowed && UiPrefs.lockEnabled.value)
        } else {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (allowed) activity.window.addFlags(flags) else activity.window.clearFlags(flags)
        }
        if (keepAwake) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
            description = "Kilit ekranında son açık harita, hat veya durak ekranına tek dokunuşla dönüş."
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    fun syncNotification(ctx: Context) {
        if (!UiPrefs.lockEnabled.value || !UiPrefs.lockNotif.value || !isEligible() || !Notifier.allowed(ctx)) {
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
        val title = if (info.label.isNotBlank()) "Kilit ekranı · ${info.label}" else "Vardı mı? Kilit ekranı"
        val body = when (info.surface) {
            Surface.MAP -> "Canlı harita ve konum kilit ekranında hazır"
            Surface.LINE -> "Hat takibi ve araçlar kilit ekranında hazır"
            Surface.STOP -> "Yaklaşan otobüsler kilit ekranında hazır"
            Surface.PLAN -> "Rota özeti kilit ekranında hazır"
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

    /** Opens app info screen so users on MIUI/Flyme/ColorOS can grant "Show on lock screen" permission. */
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
