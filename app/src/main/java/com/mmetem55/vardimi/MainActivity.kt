package com.mmetem55.vardimi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.system.Backup
import com.mmetem55.vardimi.system.Lang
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
        Notifier.ensureChannel(this); Notifier.schedule(this); Backup.scheduleWeekly(this); UpdateJob.schedule(this)
        intent?.getStringExtra("line")?.let { Nav.openLine.value = it }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { kotlinx.coroutines.delay(20_000); runCatching { com.mmetem55.vardimi.data.Updater.maybeRun(applicationContext) } }
        setContent { VardiTheme { App() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("line")?.let { Nav.openLine.value = it }
    }
}
