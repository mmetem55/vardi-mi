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
import com.mmetem55.vardimi.data.Repo

/** Backs up the small user-data preference files (favourites, notifications, UI settings, local usage summaries) to the Android backup service. */
class VardiBackupAgent : BackupAgentHelper() {
    override fun onCreate() { addHelper("prefs", SharedPreferencesBackupHelper(this, "fav", "notif", "ui", "usage")) }
}

/** Weekly request to the system backup service, plus the manual backup / restore used by Settings. */
object Backup {
    private const val JOB_ID = 4712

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

    /** Restore. Android 9+ does not let an app start a restore itself. */
    @Suppress("DEPRECATION")
    fun restore(ctx: Context, done: (Boolean) -> Unit) {
        Repo.reloadUserData(); Repo.resync()
        if (android.os.Build.VERSION.SDK_INT >= 28) { done(false); return }
        val r = runCatching {
            BackupManager(ctx).requestRestore(object : RestoreObserver() {
                override fun restoreFinished(error: Int) { if (error == 0) { Repo.reloadUserData(); Repo.resync() }; done(error == 0) }
            })
        }.getOrDefault(-1)
        if (r != 0) done(false)
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean { runCatching { Backup.now(applicationContext) }.let {}; return false }
    override fun onStopJob(params: JobParameters) = false
}
