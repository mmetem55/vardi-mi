package com.mmetem55.vardimi.system

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.mmetem55.vardimi.data.Repo
import kotlinx.coroutines.launch

/** Weekly data refresh job: only on an unmetered network, battery not low. */
class UpdateJob : JobService() {
    private var job: kotlinx.coroutines.Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        Repo.init(applicationContext)
        job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { var ok = false; try { ok = com.mmetem55.vardimi.data.Updater.runAll(applicationContext, false) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("VardiUpdate", "job failed: $e") }; jobFinished(params, !ok) }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
    companion object {
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(4713) != null) return
            js.schedule(JobInfo.Builder(4713, ComponentName(ctx, UpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setRequiresBatteryNotLow(true).setPeriodic(7L * 24 * 3600_000).setPersisted(true).build())
        }
    }
}
