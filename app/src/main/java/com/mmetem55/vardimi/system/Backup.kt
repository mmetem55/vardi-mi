package com.mmetem55.vardimi.system

import android.app.backup.BackupAgentHelper
import android.app.backup.BackupManager
import android.app.backup.RestoreObserver
import android.app.backup.SharedPreferencesBackupHelper
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.UiPrefs
import com.mmetem55.vardimi.data.UsageTracker
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Backs up the small user-data preference files (favourites, notifications, UI settings, local usage summaries) to the Android backup service. */
class VardiBackupAgent : BackupAgentHelper() {
    override fun onCreate() { addHelper("prefs", SharedPreferencesBackupHelper(this, "fav", "notif", "ui", "usage")) }
}

/**
 * Backup & restore following Android standards:
 * - Android Auto Backup (cloud / device-to-device transfer on reinstall/setup) via fullBackupOnly="true".
 * - Storage Access Framework (SAF) JSON export/import for immediate user-controlled backup & restore
 *   (works after "Clear storage" without needing storage permissions).
 */
object Backup {
    private const val JOB_ID = 4712
    private const val BACKUP_VERSION = 1
    private val PREF_FILES = listOf("fav", "notif", "ui", "usage")

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "vardimi-backup-$stamp.json"
    }

    fun scheduleWeekly(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (!autoOn(ctx)) { js.cancel(JOB_ID); return }
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, BackupJob::class.java)).setPeriodic(7L * 24 * 3600_000).setPersisted(true).build())
    }
    fun autoOn(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("autobackup", true)
    fun setAuto(ctx: Context, on: Boolean) { ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("autobackup", on).apply(); scheduleWeekly(ctx) }
    fun last(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong("lastBackup", 0L)

    /** Asks Android to back up now (the system runs it shortly, usually while charging / on Wi-Fi). */
    fun now(ctx: Context) {
        BackupManager.dataChanged(ctx.packageName)
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putLong("lastBackup", System.currentTimeMillis()).apply()
    }

    /** Exports all user-data SharedPreferences to a user-chosen SAF document URI as versioned JSON. */
    fun exportToUri(ctx: Context, uri: Uri): Boolean = runCatching {
        val root = JSONObject()
        root.put("version", BACKUP_VERSION)
        root.put("app", ctx.packageName)
        root.put("exportedAt", System.currentTimeMillis())

        val prefsObj = JSONObject()
        for (name in PREF_FILES) {
            val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            val fileObj = JSONObject()
            for ((k, v) in sp.all) {
                val entry = JSONObject()
                when (v) {
                    is Boolean -> { entry.put("t", "bool"); entry.put("v", v) }
                    is Int -> { entry.put("t", "int"); entry.put("v", v) }
                    is Long -> { entry.put("t", "long"); entry.put("v", v) }
                    is Float -> { entry.put("t", "float"); entry.put("v", v.toDouble()) }
                    is String -> { entry.put("t", "str"); entry.put("v", v) }
                    is Set<*> -> {
                        entry.put("t", "set")
                        val arr = JSONArray()
                        v.forEach { if (it is String) arr.put(it) }
                        entry.put("v", arr)
                    }
                    else -> continue
                }
                fileObj.put(k, entry)
            }
            prefsObj.put(name, fileObj)
        }
        root.put("prefs", prefsObj)

        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: return false
        out.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putLong("lastBackup", System.currentTimeMillis()).apply()
        runCatching { BackupManager.dataChanged(ctx.packageName) }.let {}
        true
    }.getOrDefault(false)

    /** Imports user-data SharedPreferences from a SAF JSON backup URI and reloads all in-memory stores. */
    fun importFromUri(ctx: Context, uri: Uri): Boolean = runCatching {
        val stream = ctx.contentResolver.openInputStream(uri) ?: return false
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val prefsObj = root.optJSONObject("prefs") ?: return false

        var restoredAny = false
        for (name in PREF_FILES) {
            val fileObj = prefsObj.optJSONObject(name) ?: continue
            val editor = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            editor.clear()
            val keys = fileObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = fileObj.optJSONObject(k) ?: continue
                when (entry.optString("t")) {
                    "bool" -> editor.putBoolean(k, entry.optBoolean("v"))
                    "int" -> editor.putInt(k, entry.optInt("v"))
                    "long" -> editor.putLong(k, entry.optLong("v"))
                    "float" -> editor.putFloat(k, entry.optDouble("v").toFloat())
                    "str" -> editor.putString(k, entry.optString("v"))
                    "set" -> {
                        val arr = entry.optJSONArray("v") ?: JSONArray()
                        val set = LinkedHashSet<String>(arr.length())
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        editor.putStringSet(k, set)
                    }
                }
            }
            if (editor.commit()) restoredAny = true
        }
        if (!restoredAny) return false

        Repo.reloadUserData()
        UiPrefs.reload()
        UsageTracker.reload()
        Repo.resync()
        runCatching { BackupManager.dataChanged(ctx.packageName) }.let {}
        true
    }.getOrDefault(false)

    /** Legacy Android < 9 cloud restore. Android 9+ does not let apps trigger cloud restores directly. */
    @Suppress("DEPRECATION")
    fun restore(ctx: Context, done: (Boolean) -> Unit) {
        Repo.reloadUserData(); UiPrefs.reload(); UsageTracker.reload(); Repo.resync()
        if (android.os.Build.VERSION.SDK_INT >= 28) { done(false); return }
        val r = runCatching {
            BackupManager(ctx).requestRestore(object : RestoreObserver() {
                override fun restoreFinished(error: Int) {
                    if (error == 0) { Repo.reloadUserData(); UiPrefs.reload(); UsageTracker.reload(); Repo.resync() }
                    done(error == 0)
                }
            })
        }.getOrDefault(-1)
        if (r != 0) done(false)
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean { runCatching { Backup.now(applicationContext) }.let {}; return false }
    override fun onStopJob(params: JobParameters) = false
}
