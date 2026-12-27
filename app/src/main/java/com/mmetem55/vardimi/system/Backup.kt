package com.mmetem55.vardimi.system

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.BackupManager
import android.app.backup.FullBackupDataOutput
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.provider.Settings
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.SecureStore
import com.mmetem55.vardimi.data.UiPrefs
import com.mmetem55.vardimi.data.UsageTracker
import java.io.File

/**
 * Official Android Auto Backup agent (paired with android:fullBackupOnly="true").
 *
 * `vardimi_vault.xml` stays encrypted locally with Android Keystore + Rust vault and is
 * excluded from backup. During [onFullBackup], an isolated plaintext snapshot
 * (`vault_backup.json`) is staged solely for Android's backup service and deleted
 * immediately afterward. On restore, [onRestoreFinished] re-encrypts it under the
 * new device's Keystore and deletes the temporary snapshot.
 */
class VardiBackupAgent : BackupAgent() {
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) {}
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) {}

    override fun onFullBackup(data: FullBackupDataOutput) {
        val snap = File(filesDir, BACKUP_FILE_NAME)
        try {
            val payload = runCatching { SecureStore.exportPlaintextJson(applicationContext) }.getOrNull()
            if (!payload.isNullOrBlank()) {
                snap.writeText(payload, Charsets.UTF_8)
            }
            super.onFullBackup(data)
        } finally {
            runCatching { if (snap.exists()) snap.delete() }
        }
    }

    override fun onRestoreFinished() {
        super.onRestoreFinished()
        val snap = File(filesDir, BACKUP_FILE_NAME)
        try {
            if (snap.exists()) {
                val json = runCatching { snap.readText(Charsets.UTF_8) }.getOrNull()
                if (!json.isNullOrBlank()) {
                    runCatching { SecureStore.importPlaintextJson(applicationContext, json) }
                }
            }
        } finally {
            runCatching { if (snap.exists()) snap.delete() }
        }
        runCatching {
            applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)
                .edit()
                .putLong("lastRestore", System.currentTimeMillis())
                .commit()
        }.let {}
        runCatching { Repo.reloadUserData() }.let {}
        runCatching { UiPrefs.reload() }.let {}
        runCatching { UsageTracker.reload() }.let {}
        runCatching { Repo.resync() }.let {}
    }

    companion object {
        const val BACKUP_FILE_NAME = "vault_backup.json"
    }
}

/** Coordinates automatic Android Backup Service requests and system settings access. */
object Backup {
    private const val JOB_ID = 4712

    fun scheduleWeekly(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (!autoOn(ctx)) { js.cancel(JOB_ID); return }
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(ctx, BackupJob::class.java))
                .setPeriodic(7L * 24 * 3600_000)
                .setPersisted(true)
                .build()
        )
    }

    fun autoOn(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("autobackup", true)

    fun setAuto(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("autobackup", on).apply()
        scheduleWeekly(ctx)
    }

    fun last(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong("lastBackup", 0L)
    fun lastRestore(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong("lastRestore", 0L)

    /** Notifies Android's Backup Service that user data changed so it is included in the next automatic run. */
    fun now(ctx: Context) {
        runCatching { BackupManager.dataChanged(ctx.packageName) }.let {}
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putLong("lastBackup", System.currentTimeMillis()).apply()
    }

    /** Opens Android's system Backup / Privacy settings screen. */
    fun openSystemSettings(ctx: Context) {
        val candidates = listOf(
            Intent("com.google.android.gms.backup.ACTION_BACKUP_SETTINGS"),
            Intent(Settings.ACTION_PRIVACY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(intent) }.isSuccess) return
        }
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        runCatching { Backup.now(applicationContext) }.let {}
        return false
    }
    override fun onStopJob(params: JobParameters) = false
}
