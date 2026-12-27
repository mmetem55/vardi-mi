package com.mmetem55.vardimi.data

import android.app.backup.BackupManager
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Appearance, data-saver and lock-screen choices. Stored in the "ui" preferences file, which is part of the Android backup. */
object UiPrefs {
    /** 0 = system, 1 = light, 2 = dark */
    val themeMode = MutableStateFlow(0)
    /** pure black dark theme (AMOLED) instead of dark grey */
    val amoled = MutableStateFlow(true)
    /** translucent frosted glass effect (Haze blur), enabled by default on Android 12+ */
    val glass = MutableStateFlow(android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
    /** 0 = wallpaper colours (Android 12+), 1.. = fixed palette (see [PALETTES]) */
    val palette = MutableStateFlow(0)

    /** Lock-screen mode preferences (backed up with Android backup). */
    val lockEnabled = MutableStateFlow(false)
    val lockMap = MutableStateFlow(true)
    val lockLine = MutableStateFlow(true)
    val lockStop = MutableStateFlow(true)
    val lockPlan = MutableStateFlow(true)
    val lockKeepAwake = MutableStateFlow(false)
    val lockNotif = MutableStateFlow(true)

    private lateinit var p: SharedPreferences
    private lateinit var ctx: Context

    /** hue, saturation scale (names: string-array palette_names, same order) */
    val PALETTES = listOf(2f to 1f, 14f to 1f, 28f to 1f, 44f to 1f, 58f to 1f, 82f to 1f, 104f to 1f, 138f to 1f, 158f to 1f, 178f to 1f,
        197f to 1f, 214f to 1f, 228f to 1f, 245f to 1f, 270f to 1f, 292f to 1f, 322f to 1f, 346f to 1f, 25f to .4f, 215f to .1f,
        355f to .82f, 18f to .72f, 92f to .68f, 168f to .78f, 205f to .62f, 282f to .65f)

    fun init(c: Context) { ctx = c.applicationContext; p = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE); reload() }
    fun reload() {
        themeMode.value = p.getInt("mode", 0); amoled.value = p.getBoolean("amoled", true); glass.value = p.getBoolean("glass", android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
        palette.value = p.getInt("palette", if (android.os.Build.VERSION.SDK_INT >= 31) 0 else 1)
        lockEnabled.value = p.getBoolean("lock_enabled", false)
        lockMap.value = p.getBoolean("lock_map", true)
        lockLine.value = p.getBoolean("lock_line", true)
        lockStop.value = p.getBoolean("lock_stop", true)
        lockPlan.value = p.getBoolean("lock_plan", true)
        lockKeepAwake.value = p.getBoolean("lock_keep_awake", false)
        lockNotif.value = p.getBoolean("lock_notif", true)
        Net.setMode(p.getInt("saver", 0))
    }
    private fun changed() { runCatching { BackupManager.dataChanged(ctx.packageName) }.let {} }
    fun setMode(v: Int) { themeMode.value = v; p.edit().putInt("mode", v).apply(); changed() }
    fun setAmoled(v: Boolean) { amoled.value = v; p.edit().putBoolean("amoled", v).apply(); changed() }
    fun setGlass(v: Boolean) { glass.value = v; p.edit().putBoolean("glass", v).apply(); changed() }
    fun setPalette(v: Int) { palette.value = v; p.edit().putInt("palette", v).apply(); changed() }
    fun setSaver(v: Int) { Net.setMode(v); p.edit().putInt("saver", v).apply(); changed() }

    fun setLockEnabled(v: Boolean) { lockEnabled.value = v; p.edit().putBoolean("lock_enabled", v).apply(); changed() }
    fun setLockMap(v: Boolean) { lockMap.value = v; p.edit().putBoolean("lock_map", v).apply(); changed() }
    fun setLockLine(v: Boolean) { lockLine.value = v; p.edit().putBoolean("lock_line", v).apply(); changed() }
    fun setLockStop(v: Boolean) { lockStop.value = v; p.edit().putBoolean("lock_stop", v).apply(); changed() }
    fun setLockPlan(v: Boolean) { lockPlan.value = v; p.edit().putBoolean("lock_plan", v).apply(); changed() }
    fun setLockKeepAwake(v: Boolean) { lockKeepAwake.value = v; p.edit().putBoolean("lock_keep_awake", v).apply(); changed() }
    fun setLockNotif(v: Boolean) { lockNotif.value = v; p.edit().putBoolean("lock_notif", v).apply(); changed() }
}
