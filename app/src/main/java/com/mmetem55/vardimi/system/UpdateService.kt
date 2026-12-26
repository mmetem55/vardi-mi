package com.mmetem55.vardimi.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import com.mmetem55.vardimi.MainActivity
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Updater
import kotlinx.coroutines.*

/**
 * Foreground service for data updates: keeps running after the app is left (Home button, screen off) and shows progress
 * in the notification. The database and the data packs are separate jobs and can run at the same time.
 */
class UpdateService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = HashMap<String, Job>() // touched on the main thread only
    private var watch: Job? = null
    private var lock: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun attachBaseContext(base: Context) { super.attachBaseContext(Lang.wrap(base)) } // the app language, not the system one

    private fun manager() = getSystemService(NotificationManager::class.java)

    private fun notification(): Notification {
        if (android.os.Build.VERSION.SDK_INT >= 26 && manager().getNotificationChannel(CH) == null) manager().createNotificationChannel(NotificationChannel(CH, getString(R.string.upd_channel), NotificationManager.IMPORTANCE_LOW))
        val parts = ArrayList<Pair<String, Float>>()
        if (Updater.dbRunning.value) parts += line(R.string.db_title, Updater.dbStep.value, Updater.dbProgress.value) to Updater.dbProgress.value
        if (Updater.running.value) parts += line(R.string.set_packs, Updater.step.value, Updater.progress.value) to Updater.progress.value
        val percent = if (parts.isEmpty()) 0 else (parts.map { it.second }.average() * 100).toInt()
        val text = parts.joinToString("\n") { it.first }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val nb = if (android.os.Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else @Suppress("DEPRECATION") Notification.Builder(this)
        return nb.setSmallIcon(R.drawable.ic_bus_mono).setContentTitle(getString(R.string.pack_updating)).setContentText(parts.firstOrNull()?.first.orEmpty())
            .setStyle(Notification.BigTextStyle().bigText(text)).setProgress(100, percent, parts.isEmpty()).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .apply { if (android.os.Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }

    private fun line(title: Int, step: String, progress: Float) =
        getString(title) + ": " + (if (step.isBlank()) "" else label(this, step) + " ") + getString(R.string.percent, (progress * 100).toInt())

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        // every startForegroundService call must be answered with startForeground
        val n = notification()
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        if (lock == null) lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vardimi:update").apply { setReferenceCounted(false) }
        lock?.acquire(2 * 3600_000L)
        val app = applicationContext
        val what = i?.getStringExtra("what") ?: "all"
        for (part in if (what == "all") listOf("db", "packs") else listOf(what)) {
            if (jobs[part]?.isActive == true) continue
            jobs[part] = scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        Repo.init(app)
                        when (part) { "db" -> Updater.runDatabase(app, true); "packs" -> Updater.runPacks(app, true); else -> Updater.runAll(app, false) }
                    }
                } catch (e: CancellationException) { throw e } catch (e: Throwable) { CrashLog.write(app, e, "update") }
                finally { jobs.remove(part); if (jobs.isEmpty()) finish() }
            }
        }
        if (watch?.isActive != true) watch = scope.launch { while (isActive) { delay(500); if (jobs.isNotEmpty()) manager().notify(ID, notification()) } }
        return START_NOT_STICKY
    }

    private fun finish() {
        watch?.cancel(); runCatching { lock?.release() }.let {}.let {}
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onTimeout(startId: Int) {
        // Android 14 (API 34) foreground service timeout callback
        finish()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ (API 35/36/37) required dataSync foreground service timeout callback
        finish()
    }

    override fun onDestroy() { scope.cancel(); runCatching { lock?.release() }; super.onDestroy() }

    companion object {
        private const val CH = "update"; private const val ID = 4714
        /** [what]: "db", "packs", "all" (both, forced) or "auto" (what is due, database first). */
        fun start(ctx: Context, what: String = "all") = androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, UpdateService::class.java).putExtra("what", what))

        /** Display name of an update step. */
        fun label(ctx: Context, key: String): String = ctx.getString(when (key) {
            "static" -> R.string.pack_static; "routes" -> R.string.pack_routes; "shapes" -> R.string.pack_shapes
            "segments" -> R.string.pack_segments; "transit" -> R.string.pack_minibus; else -> R.string.pack_city
        })
    }
}
