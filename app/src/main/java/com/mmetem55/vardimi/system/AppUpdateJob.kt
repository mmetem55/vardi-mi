package com.mmetem55.vardimi.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.mmetem55.vardimi.MainActivity
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Checks for a new release between 01:00 and 06:00, once a day, on an unmetered network with the battery not low.
 * The verified APK is kept in app storage; installing still needs the user's confirmation.
 */
class AppUpdateJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        val p = app.getSharedPreferences("appupdate", Context.MODE_PRIVATE)
        val now = Calendar.getInstance()
        val today = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
        if (now.get(Calendar.HOUR_OF_DAY) !in 1..5 || p.getInt("day", 0) == today) return false
        job = CoroutineScope(Dispatchers.IO).launch {
            var retry = false
            try {
                Repo.init(app)
                val ok = AppUpdate.nightly(app)
                if (ok) p.edit().putInt("day", today).apply() else retry = true
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("VardiUpdate", "night update failed: $e"); retry = true }
            jobFinished(params, retry)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        private const val ID = 4714
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (!AppUpdate.autoOn(ctx)) { js.cancel(ID); return }
            if (js.getPendingJob(ID) != null) return
            js.schedule(JobInfo.Builder(ID, ComponentName(ctx, AppUpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(true).setPeriodic(2L * 3600_000).setPersisted(true).build())
        }
    }
}

/** "New version ready" notification; tapping it opens the app and starts the installation. */
object UpdateNotice {
    const val EXTRA = "install_update"
    private const val CHANNEL = "app_update"
    private const val ID = 4715

    fun post(ctx: Context, version: String) {
        if (!Repo.notifyOn.value || !Notifier.allowed(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.upd_notif_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, ID, Intent(ctx, MainActivity::class.java).putExtra(EXTRA, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(ID, NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notif_bus).setColor(0xFF3D6FE0.toInt())
            .setContentTitle(ctx.getString(R.string.upd_notif_title, version)).setContentText(ctx.getString(R.string.upd_notif_text))
            .setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_STATUS).setContentIntent(open).build())
    }
    fun cancel(ctx: Context) { ctx.getSystemService(NotificationManager::class.java).cancel(ID) }
}
