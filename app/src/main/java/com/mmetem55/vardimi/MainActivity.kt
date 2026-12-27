package com.mmetem55.vardimi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.system.Backup
import com.mmetem55.vardimi.system.Lang
import com.mmetem55.vardimi.system.LockScreen
import com.mmetem55.vardimi.system.Nav
import com.mmetem55.vardimi.system.Notifier
import com.mmetem55.vardimi.system.UpdateJob
import com.mmetem55.vardimi.ui.App
import com.mmetem55.vardimi.ui.theme.VardiTheme
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) { super.attachBaseContext(Lang.wrap(newBase)) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        Repo.init(applicationContext)
        com.mmetem55.vardimi.ui.screens.Legal.init(applicationContext)
        LockScreen.register(this)
        Notifier.ensureChannel(this); Notifier.schedule(this); Notifier.scheduleSpecialDay(this); Backup.scheduleWeekly(this); UpdateJob.schedule(this); com.mmetem55.vardimi.system.AppUpdateJob.schedule(this)
        com.mmetem55.vardimi.system.AppUpdate.restore(this); handleUpdate(intent)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { com.mmetem55.vardimi.data.SpecialDays.checkAndNotify(applicationContext) }.let {}; kotlinx.coroutines.delay(4_000); if (!com.mmetem55.vardimi.data.Net.isSaver) com.mmetem55.vardimi.system.AppUpdate.check(applicationContext) }
        intent?.getStringExtra("line")?.let { Nav.openLine.value = it }
        if (intent?.getBooleanExtra("open_wrapped", false) == true) Nav.openWrapped.value = true
        runCatching { com.mmetem55.vardimi.data.UsageTracker.checkAndNotify(applicationContext) }.let {}
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { kotlinx.coroutines.delay(20_000); runCatching { com.mmetem55.vardimi.data.Updater.maybeRun(applicationContext) }.let {} }
        setContent { VardiTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        LockScreen.locked.value = LockScreen.isKeyguardLocked(this)
        LockScreen.apply(this)
    }

    override fun onStop() {
        super.onStop()
        LockScreen.syncNotification(this)
    }

    override fun onDestroy() {
        LockScreen.unregister(this)
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("line")?.let { Nav.openLine.value = it }
        if (intent.getBooleanExtra("open_wrapped", false)) Nav.openWrapped.value = true
        if (intent.getBooleanExtra(LockScreen.EXTRA_OPEN_LOCK, false)) {
            LockScreen.locked.value = LockScreen.isKeyguardLocked(this)
            LockScreen.apply(this)
        }
        handleUpdate(intent)
    }

    /** Tap on the "update ready" notification: start the installation. */
    private fun handleUpdate(i: android.content.Intent?) {
        if (i?.getBooleanExtra(com.mmetem55.vardimi.system.UpdateNotice.EXTRA, false) != true) return
        i.removeExtra(com.mmetem55.vardimi.system.UpdateNotice.EXTRA)
        com.mmetem55.vardimi.system.UpdateNotice.cancel(this)
        com.mmetem55.vardimi.system.AppUpdate.restore(this); com.mmetem55.vardimi.system.AppUpdate.install(this)
    }
}
