package com.mmetem55.vardimi.system

import com.mmetem55.vardimi.R
import android.Manifest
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
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.mmetem55.vardimi.MainActivity
import com.mmetem55.vardimi.data.Announcement
import com.mmetem55.vardimi.data.Repo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

/** One-shot navigation request from outside Compose (notification tap). */
object Nav {
    val openLine = MutableStateFlow<String?>(null)
    val openWrapped = MutableStateFlow(false)
}

/** New İETT announcements for favourite lines become a notification. */
object Notifier {
    private const val CHANNEL = "line_news"
    private const val CHANNEL_SPECIAL = "special_days"
    private const val JOB_ID = 4711
    private const val GROUP = "line_news_group"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_DEFAULT).apply { description = ctx.getString(R.string.notif_channel_desc) })
        if (nm.getNotificationChannel(CHANNEL_SPECIAL) == null)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_SPECIAL, "Özel günler ve bayramlar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Resmi tatil, anma ve ücretsiz ulaşım duyuruları"
                    enableLights(true)
                }
            )
    }

    /** True when the system lets us post (runtime permission on Android 13+, and notifications not blocked). */
    fun allowed(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (!Repo.notifyOn.value) { js.cancel(JOB_ID); return }
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, AnnouncementJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(20 * 60_000L).setPersisted(true).build())
    }

    suspend fun check(ctx: Context) {
        Repo.init(ctx)
        runCatching { com.mmetem55.vardimi.data.UsageTracker.checkAndNotify(ctx) }.let {}
        runCatching { com.mmetem55.vardimi.data.SpecialDays.checkAndNotify(ctx) }.let {}
        if (!Repo.notifyOn.value || !allowed(ctx)) return
        val all = Repo.announcements(force = true)
        val prefs = ctx.getSharedPreferences("notif", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", null)
        fun key(a: Announcement) = "${a.hat}|${a.time}|${a.msg.hashCode()}"
        // remember every announcement, not only favourites, so a newly starred line does not trigger a flood
        prefs.edit().putStringSet("seen", all.map(::key).toSet()).apply()
        if (seen == null) return
        val favs = Repo.favLines.value
        val fresh = all.filter { it.hat in favs && key(it) !in seen }.take(5)
        if (fresh.isEmpty()) return
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        fresh.forEach { nm.notify(key(it).hashCode(), build(ctx, it)) }
        if (fresh.size > 1) nm.notify(GROUP.hashCode(), NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notif_bus).setGroup(GROUP).setGroupSummary(true)
            .setContentTitle(ctx.getString(R.string.notif_summary, fresh.size)).setAutoCancel(true).build())
    }

    fun postWrappedReady(ctx: Context, title: String, body: String) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val intent = Intent(ctx, MainActivity::class.java)
            .putExtra("open_wrapped", true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            ctx,
            4719,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_bus)
            .setColor(0xFF3D6FE0.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(4719, n)
    }

    fun postSpecialDay(
        ctx: Context,
        day: com.mmetem55.vardimi.data.SpecialDays.SpecialDay,
        body: String,
        freeBadge: String? = null,
    ) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            ctx,
            4721,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val badge = SpecialDayArt.renderBadgeBitmap(ctx, day)
        val banner = SpecialDayArt.renderBannerBitmap(ctx, day, freeBadge)

        val builder = NotificationCompat.Builder(ctx, CHANNEL_SPECIAL)
            .setSmallIcon(SpecialDayArt.iconRes(day.motif))
            .setColor(day.accentColor.toInt())
            .setSubText(day.dateBadge)
            .setContentTitle(day.title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pi)

        if (badge != null) builder.setLargeIcon(badge)

        if (banner != null) {
            val style = NotificationCompat.BigPictureStyle()
                .bigPicture(banner)
                .bigLargeIcon(null as android.graphics.Bitmap?)
                .setBigContentTitle(day.title)
                .setSummaryText(freeBadge ?: body)
            if (Build.VERSION.SDK_INT >= 31) {
                style.showBigPictureWhenCollapsed(false)
            }
            builder.setStyle(style)
        } else {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(body)
                    .setSummaryText(freeBadge ?: day.dateBadge)
            )
        }

        nm.notify(4721, builder.build())
    }

    fun postThemed(ctx: Context, title: String, body: String, accentColor: Int) {
        if (!allowed(ctx)) return
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            ctx,
            4721,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_bus)
            .setColor(accentColor)
            .setColorized(true)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(4721, n)
    }

    private fun build(ctx: Context, a: Announcement) = NotificationCompat.Builder(ctx, CHANNEL)
        .setSmallIcon(R.drawable.ic_notif_bus).setColor(0xFF3D6FE0.toInt())
        .setContentTitle("${a.hat} · ${ctx.getString(R.string.notif_new)}")
        .setContentText(a.msg)
        .setStyle(NotificationCompat.BigTextStyle().bigText(a.msg).setSummaryText(a.name))
        .setSubText(a.name)
        .setCategory(NotificationCompat.CATEGORY_STATUS).setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setGroup(GROUP).setAutoCancel(true)
        .setContentIntent(PendingIntent.getActivity(ctx, a.hat.hashCode(), Intent(ctx, MainActivity::class.java).putExtra("line", a.hat).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        .build()
}

class AnnouncementJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = CoroutineScope(Dispatchers.IO).launch { try { Notifier.check(applicationContext) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("VardiNotify", "check failed: $e") }; jobFinished(params, false) }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
}
