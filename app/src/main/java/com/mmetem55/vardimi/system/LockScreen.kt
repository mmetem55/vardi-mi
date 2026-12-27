package com.mmetem55.vardimi.system

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.mmetem55.vardimi.data.UiPrefs
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Android 7–17 (API 24–37) compliant lock-screen display controller.
 *
 * When [UiPrefs.lockEnabled] is on, all public transit & city screens appear
 * directly over the lock screen. No lock-screen notification is posted.
 */
object LockScreen {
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
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        locked.value = isKeyguardLocked(context)
                        apply(activity)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        locked.value = false
                        preview.value = false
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
