package com.mmetem55.vardimi.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Foreground service for a manual data update: keeps running with the screen off and shows progress in the notification. */
class UpdateService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var lock: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?): IBinder? = null

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(NotificationChannel(CH, getString(R.string.upd_channel), NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CH).setSmallIcon(R.drawable.ic_bus_mono).setContentTitle(getString(R.string.pack_updating)).setContentText(text).setOngoing(true).setOnlyAlertOnce(true).build()
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (job?.isActive == true) return START_NOT_STICKY
        val n = notification("")
        if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vardimi:update").apply { setReferenceCounted(false); acquire(2 * 3600_000L) }
        val app = applicationContext
        val what = i?.getStringExtra("what") ?: "all"
        job = scope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            val w1 = launch { Updater.dbStep.collect { s -> if (s.isNotBlank()) nm.notify(ID, notification(label(s))) } }
            val w2 = launch { Updater.step.collect { s -> if (s.isNotBlank()) nm.notify(ID, notification(label(s))) } }
            val watch = launch { w1.join(); w2.join() }
            try { Repo.init(app); when (what) { "db" -> Updater.runDatabase(app, true); "packs" -> Updater.runPacks(app, true); else -> { Updater.runDatabase(app, true); Updater.runPacks(app, true) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("VardiUpdate", "service failed: $e") }
            finally { w1.cancel(); w2.cancel(); watch.cancel(); runCatching { lock?.release() }; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun label(key: String): String = getString(when (key) { "static" -> R.string.pack_static; "routes" -> R.string.pack_routes; "shapes" -> R.string.pack_shapes; "segments" -> R.string.pack_segments; "transit" -> R.string.pack_minibus; else -> R.string.pack_city })

    override fun onDestroy() { job?.cancel(); runCatching { lock?.release() }; super.onDestroy() }

    companion object {
        private const val CH = "update"; private const val ID = 4714
        /** [what]: "db", "packs" or "all". */
        fun start(ctx: Context, what: String = "all") = androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, UpdateService::class.java).putExtra("what", what))
    }
}
