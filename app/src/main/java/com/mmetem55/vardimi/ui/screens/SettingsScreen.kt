package com.mmetem55.vardimi.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Net
import com.mmetem55.vardimi.system.AppUpdate
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.UiPrefs
import com.mmetem55.vardimi.system.CrashLog
import com.mmetem55.vardimi.system.Notifier
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.Label
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.Segmented
import com.mmetem55.vardimi.ui.components.SmallButton
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: (() -> Unit)? = null, onLogs: () -> Unit = {}, onPerf: () -> Unit = {}, onApiStatus: () -> Unit = {}, onAbout: () -> Unit = {}) {
    val ctx = LocalContext.current
    val hats by Repo.hats.collectAsState(); val db by Repo.stops.collectAsState()
    val quota by Repo.quota.collectAsState(); val prog by Repo.routeProgress.collectAsState()
    val notify by Repo.notifyOn.collectAsState()
    val usageOn by com.mmetem55.vardimi.data.UsageTracker.enabled.collectAsState()
    var allowed by remember { mutableStateOf(Notifier.allowed(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = Notifier.allowed(ctx); Repo.setNotify(ok && allowed); Notifier.schedule(ctx)
        if (!ok) Toast.makeText(ctx, R.string.notify_denied, Toast.LENGTH_LONG).show()
    }
    var autoBackup by remember { mutableStateOf(com.mmetem55.vardimi.system.Backup.autoOn(ctx)) }
    var lastBackup by remember { mutableStateOf(com.mmetem55.vardimi.system.Backup.last(ctx)) }
    val lastRestore = remember { com.mmetem55.vardimi.system.Backup.lastRestore(ctx) }
    val crashes = remember { CrashLog.count(ctx) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (onBack != null) ScreenHeader(stringResource(R.string.tab_settings), null, Modifier.padding(top = 8.dp), onBack)
        val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + navPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                Icon(painterResource(R.drawable.ic_bus_mono), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            }
            SectionCard(stringResource(R.string.set_notify)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) { Hint(stringResource(R.string.set_notify_sub)) }
                    Switch(notify && allowed, { on ->
                        if (!on) { Repo.setNotify(false); Notifier.schedule(ctx) }
                        else if (Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(ctx)) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else { Repo.setNotify(true); Notifier.ensureChannel(ctx); Notifier.schedule(ctx); allowed = Notifier.allowed(ctx) }
                    })
                }
            }
            LockScreenCard(onOpenSettings = { com.mmetem55.vardimi.system.LockScreen.openAppSettings(ctx) })
            SectionCard("Aylık ve Yıllık özetler") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Hint("Hat ve durak kullanımını yalnızca cihazda sayar. Sunucuya veri göndermez ve yedeklemeye dahildir.")
                    }
                    Switch(usageOn, { com.mmetem55.vardimi.data.UsageTracker.setEnabled(it) })
                }
            }
            AppearanceCard()
            DataSaverCard()
            SectionCard(stringResource(R.string.set_backup)) {
                Hint(stringResource(R.string.set_backup_sub))
                if (lastBackup > 0) Hint(stringResource(R.string.last_backup, CrashLog.fmt(lastBackup)))
                if (lastRestore > 0) Hint(stringResource(R.string.last_restore, CrashLog.fmt(lastRestore)))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(stringResource(R.string.backup_now), {
                        com.mmetem55.vardimi.system.Backup.now(ctx)
                        lastBackup = com.mmetem55.vardimi.system.Backup.last(ctx)
                        Toast.makeText(ctx, R.string.backup_requested, Toast.LENGTH_LONG).show()
                    }, Icons.Filled.Backup, filled = true)
                    SmallButton(stringResource(R.string.backup_system_settings), {
                        com.mmetem55.vardimi.system.Backup.openSystemSettings(ctx)
                    }, Icons.Filled.Settings)
                }
                Hint(stringResource(R.string.restore_note))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.auto_backup), style = MaterialTheme.typography.titleSmall); Hint(stringResource(R.string.auto_backup_sub)) }
                    Switch(autoBackup, { autoBackup = it; com.mmetem55.vardimi.system.Backup.setAuto(ctx, it) })
                }
            }
            SectionCard(stringResource(R.string.quota_label)) {
                LinearProgressIndicator(progress = { quota / Repo.limiter.limit.toFloat() }, Modifier.fillMaxWidth())
                Text("$quota / ${Repo.limiter.limit}", style = MaterialTheme.typography.titleMedium)
                Hint(stringResource(R.string.quota_hint))
            }
            DataPacksCard()
            DatabaseCard(hats.size, db?.size ?: 0, prog)
            SectionCard(stringResource(R.string.set_logs)) {
                if (crashes > 0) Text(stringResource(R.string.crash_banner), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                Hint(stringResource(R.string.set_logs_sub))
                SmallButton(stringResource(R.string.logs_open) + if (crashes > 0) " ($crashes)" else "", onLogs, Icons.Filled.BugReport, filled = crashes > 0)
            }
            SectionCard(stringResource(R.string.set_perf)) {
                Hint(stringResource(R.string.set_perf_sub))
                SmallButton(stringResource(R.string.perf_open), onPerf, Icons.Filled.Speed)
            }
            SectionCard(stringResource(R.string.set_api_diag)) {
                Hint(stringResource(R.string.set_api_diag_sub))
                SmallButton(stringResource(R.string.api_diag_open), onApiStatus, Icons.Filled.NetworkCheck)
            }
            AppUpdateCard()
            SectionCard(stringResource(R.string.about_title)) {
                Text(stringResource(R.string.app_name) + " · " + stringResource(R.string.about_version) + " " + appVersion(ctx), style = MaterialTheme.typography.bodyLarge)
                Hint(stringResource(R.string.about_developer) + ": mmetem55 · GPL-3.0-or-later")
                Hint(stringResource(R.string.about_not_official))
                Hint(stringResource(R.string.about_contact))
                SmallButton(stringResource(R.string.about_more), onAbout, Icons.Filled.Info)
            }
        }
    }
}

@Composable
private fun AppearanceCard() {
    val mode by UiPrefs.themeMode.collectAsState(); val amoled by UiPrefs.amoled.collectAsState(); val glass by UiPrefs.glass.collectAsState(); val pal by UiPrefs.palette.collectAsState()
    val dyn = android.os.Build.VERSION.SDK_INT >= 31
    val actx = LocalContext.current
    var lang by remember { mutableStateOf(com.mmetem55.vardimi.system.Lang.pref(actx)) }
    SectionCard(stringResource(R.string.set_appearance)) {
        Label(stringResource(R.string.set_language))
        Segmented(listOf("" to stringResource(R.string.lang_system), "tr" to "Türkçe", "en" to "English"), lang, { lang = it; com.mmetem55.vardimi.system.Lang.set(actx as android.app.Activity, it) })
        Segmented(listOf(0 to stringResource(R.string.theme_system), 1 to stringResource(R.string.theme_light), 2 to stringResource(R.string.theme_dark)), mode, { UiPrefs.setMode(it) })
        val names = androidx.compose.ui.res.stringArrayResource(R.array.palette_names)
        val curName = if (pal == 0 && dyn) stringResource(R.string.theme_dynamic) else names.getOrElse((if (pal == 0) 1 else pal) - 1) { "" }
        Row(verticalAlignment = Alignment.CenterVertically) { Label(stringResource(R.string.theme_color)); Spacer(Modifier.width(8.dp)); Text(curName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dyn) Dot(androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color(0xFF4285F4), Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF34A853), Color(0xFF4285F4))), pal == 0) { UiPrefs.setPalette(0) }
            UiPrefs.PALETTES.forEachIndexed { i, (h, k) ->
                Dot(androidx.compose.ui.graphics.SolidColor(Color.hsl(h, (.62f * k).coerceIn(0f, 1f), .45f)), pal == i + 1 || (!dyn && pal == 0 && i == 0)) { UiPrefs.setPalette(i + 1) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.theme_amoled), style = MaterialTheme.typography.titleSmall); Hint(stringResource(R.string.theme_amoled_sub)) }
            Switch(amoled, { UiPrefs.setAmoled(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.theme_glass), style = MaterialTheme.typography.titleSmall); Hint(stringResource(R.string.theme_glass_sub)) }
            Switch(glass, { UiPrefs.setGlass(it) })
        }
    }
}

@Composable
private fun Dot(fill: androidx.compose.ui.graphics.Brush, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(30.dp).clip(CircleShape).background(fill).clickable(onClick = onClick).then(if (selected) Modifier.border(3.dp, cs.onSurface, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
        if (selected) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = Color.White)
    }
}

@Composable
private fun DataSaverCard() {
    val metered by Net.metered.collectAsState(); val saver by Net.saver.collectAsState(); val mode by Net.mode.collectAsState()
    SectionCard(stringResource(R.string.set_saver)) {
        Hint(stringResource(R.string.set_saver_sub))
        Segmented(listOf(0 to stringResource(R.string.saver_auto), 1 to stringResource(R.string.saver_on), 2 to stringResource(R.string.saver_off)), mode, { UiPrefs.setSaver(it) })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (metered) Icons.Filled.SignalCellularAlt else Icons.Filled.Wifi, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(if (metered) R.string.net_mobile else R.string.net_wifi) + " · " + stringResource(if (saver) R.string.saver_active else R.string.saver_inactive), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DataPacksCard() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val running by com.mmetem55.vardimi.data.Updater.running.collectAsState(); val step by com.mmetem55.vardimi.data.Updater.step.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) { tick++ }
    val bundled = stringResource(R.string.pack_bundled)
    fun date(key: String): String = com.mmetem55.vardimi.data.Updater.updatedAt(ctx, key).takeIf { it > 0 }?.let { CrashLog.fmt(it).substringBefore(' ') } ?: bundled
    SectionCard(stringResource(R.string.set_packs)) {
        key(tick) {
            Hint(stringResource(R.string.set_packs_sub))
            listOf("shapes" to R.string.pack_shapes, "segments" to R.string.pack_segments, "transit" to R.string.pack_minibus, "city" to R.string.pack_city).forEach { (k, label) ->
                Row { Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(date(k), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        key(tick) {
            val at = com.mmetem55.vardimi.system.Integrity.verifiedAt(ctx)
            if (at > 0) Hint(stringResource(if (com.mmetem55.vardimi.system.Integrity.lastResult(ctx) == "ok") R.string.pack_verified else R.string.pack_repaired, CrashLog.fmt(at).substringBefore(' ')))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallButton(stringResource(if (running) R.string.pack_updating else R.string.pack_update), { if (!running) com.mmetem55.vardimi.system.UpdateService.start(ctx.applicationContext, "packs") }, Icons.Filled.Refresh, filled = !running)
        }
        UpdateProgress(running, step, com.mmetem55.vardimi.data.Updater.progress)
    }
}

/** Progress of a running update: step name, percentage and bar; the same numbers as in the notification. */
@Composable
private fun UpdateProgress(running: Boolean, step: String, flow: kotlinx.coroutines.flow.StateFlow<Float>) {
    val value by flow.collectAsState()
    val smooth by androidx.compose.animation.core.animateFloatAsState(value, androidx.compose.animation.core.tween(400), label = "update")
    androidx.compose.animation.AnimatedVisibility(running) {
        val ctx = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LinearProgressIndicator(progress = { smooth }, Modifier.fillMaxWidth())
            Hint((if (step.isBlank()) "" else com.mmetem55.vardimi.system.UpdateService.label(ctx, step) + " · ") + stringResource(R.string.percent, (value * 100).toInt()))
            Hint(stringResource(R.string.update_background))
        }
    }
}

@Composable
private fun AppUpdateCard() {
    val ctx = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) AppUpdate.recheckPermission(ctx)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val st by AppUpdate.state.collectAsState()
    SectionCard(stringResource(R.string.upd_title)) {
        Hint(stringResource(R.string.upd_hint))
        var auto by remember { mutableStateOf(AppUpdate.autoOn(ctx)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(stringResource(R.string.upd_auto), style = MaterialTheme.typography.titleSmall); Hint(stringResource(R.string.upd_auto_sub)) }
            Switch(auto, { auto = it; AppUpdate.setAuto(ctx, it) })
        }
        when (val s = st) {
            is AppUpdate.State.Ready -> Text(stringResource(R.string.upd_banner_ready, s.update.version), style = MaterialTheme.typography.titleMedium)
            is AppUpdate.State.Checking -> Hint(stringResource(R.string.upd_checking))
            is AppUpdate.State.Latest -> Text(stringResource(R.string.upd_latest, s.version), style = MaterialTheme.typography.bodyMedium)
            is AppUpdate.State.Available -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.upd_available, s.version), style = MaterialTheme.typography.titleMedium)
                    if (s.isPrerelease) {
                        Box(Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text("Pre-release", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (s.isPrerelease) Hint("İsteğe bağlı ön sürüm. Otomatik indirilmez; yalnızca dokunursan kurulur.")
                if (s.notes.isNotBlank()) Hint(s.notes)
            }
            is AppUpdate.State.Downloading -> {
                Text(stringResource(R.string.upd_downloading, s.percent), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { s.percent / 100f }, Modifier.fillMaxWidth())
            }
            is AppUpdate.State.Verifying -> Hint(stringResource(R.string.upd_verifying))
            is AppUpdate.State.Installing -> Hint(stringResource(R.string.upd_installing))
            is AppUpdate.State.NeedPermission -> Text(stringResource(R.string.upd_need_perm), style = MaterialTheme.typography.bodyMedium)
            is AppUpdate.State.Failed -> Text(stringResource(when (s.reason) {
                AppUpdate.Reason.Network -> R.string.upd_err_network
                AppUpdate.Reason.NoAsset -> R.string.upd_err_noasset
                AppUpdate.Reason.NoChecksum -> R.string.upd_err_nosum
                AppUpdate.Reason.ChecksumMismatch -> R.string.upd_err_sum
                AppUpdate.Reason.SignatureMismatch -> R.string.upd_err_sig
                AppUpdate.Reason.WrongPackage -> R.string.upd_err_pkg
                AppUpdate.Reason.NotNewer -> R.string.upd_err_old
                AppUpdate.Reason.InstallFailed -> R.string.upd_err_install
            }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            else -> {}
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (st) {
                is AppUpdate.State.Available -> SmallButton(stringResource(R.string.upd_install), { AppUpdate.install(ctx) }, Icons.Filled.SystemUpdate, filled = true)
                is AppUpdate.State.Ready -> SmallButton(stringResource(R.string.upd_install_now), { AppUpdate.install(ctx) }, Icons.Filled.SystemUpdate, filled = true)
                is AppUpdate.State.NeedPermission -> {
                    SmallButton(stringResource(R.string.upd_open_settings), {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, Icons.Filled.Settings)
                    SmallButton(stringResource(R.string.upd_install), { AppUpdate.install(ctx) }, Icons.Filled.SystemUpdate, filled = true)
                }
                is AppUpdate.State.Checking, is AppUpdate.State.Downloading, is AppUpdate.State.Verifying, is AppUpdate.State.Installing -> {}
                else -> SmallButton(stringResource(R.string.upd_check), { AppUpdate.check(ctx) }, Icons.Filled.Refresh)
            }
        }
    }
}

@Composable
private fun DatabaseCard(hats: Int, stops: Int, prog: Pair<Int, Int>) {
    val ctx = LocalContext.current
    val running by com.mmetem55.vardimi.data.Updater.dbRunning.collectAsState()
    val step by com.mmetem55.vardimi.data.Updater.dbStep.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) { tick++ }
    SectionCard(stringResource(R.string.db_title)) {
        Text(stringResource(R.string.set_db_line, hats, stops, prog.first, prog.second), style = MaterialTheme.typography.bodyLarge)
        if (!running && prog.second > 0 && prog.first < prog.second) LinearProgressIndicator(progress = { prog.first / prog.second.toFloat() }, Modifier.fillMaxWidth())
        Hint(stringResource(R.string.db_sub))
        key(tick) {
            val bundled = stringResource(R.string.pack_bundled)
            listOf("static" to R.string.pack_static, "routes" to R.string.pack_routes).forEach { (k, label) ->
                val at = com.mmetem55.vardimi.data.Updater.updatedAt(ctx, k)
                Row { Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(if (at > 0) CrashLog.fmt(at).substringBefore(' ') else bundled, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            val at = com.mmetem55.vardimi.system.Integrity.dbVerifiedAt(ctx)
            if (at > 0) Hint(stringResource(if (com.mmetem55.vardimi.system.Integrity.dbResult(ctx) == "ok") R.string.db_verified else R.string.db_repaired, CrashLog.fmt(at).substringBefore(' ')))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallButton(stringResource(if (running) R.string.pack_updating else R.string.db_refresh), { if (!running) com.mmetem55.vardimi.system.UpdateService.start(ctx.applicationContext, "db") }, Icons.Filled.Refresh, filled = !running)
            SmallButton(stringResource(R.string.db_clear), { Repo.clearCaches() }, Icons.Filled.DeleteSweep)
        }
        UpdateProgress(running, step, com.mmetem55.vardimi.data.Updater.dbProgress)
    }
}


@Composable
private fun LockScreenCard(onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val enabled by UiPrefs.lockEnabled.collectAsState()
    val onMap by UiPrefs.lockMap.collectAsState()
    val onLine by UiPrefs.lockLine.collectAsState()
    val onStop by UiPrefs.lockStop.collectAsState()
    val onPlan by UiPrefs.lockPlan.collectAsState()
    val keepAwake by UiPrefs.lockKeepAwake.collectAsState()
    val notifOn by UiPrefs.lockNotif.collectAsState()
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(ctx, R.string.notify_denied, Toast.LENGTH_LONG).show()
    }
    SectionCard("Kilit ekranı modu") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Uygulama arayüzünü kilit ekranında göster", style = MaterialTheme.typography.titleSmall)
                Hint("Harita, hat, durak veya rota ekranındayken telefonu kilitlediğinde arayüz doğrudan kilit ekranında açılır.")
            }
            Switch(enabled, { v ->
                UiPrefs.setLockEnabled(v)
                (ctx as? android.app.Activity)?.let { com.mmetem55.vardimi.system.LockScreen.apply(it) }
            })
        }
        Hint(com.mmetem55.vardimi.system.LockScreen.apiModeLabel())
        if (enabled) {
            LockSubToggle("Harita ekranı", "Canlı konum ve araç takibini kilit ekranında tut", onMap) { UiPrefs.setLockMap(it) }
            LockSubToggle("Hat ekranı", "Açık olan hattın canlı araçlarını ve sırasını göster", onLine) { UiPrefs.setLockLine(it) }
            LockSubToggle("Durak ekranı", "Yaklaşan otobüsleri kilit ekranında göster", onStop) { UiPrefs.setLockStop(it) }
            LockSubToggle("Rota planı", "Nasıl giderim ekranını kilit ekranında açık tut", onPlan) { UiPrefs.setLockPlan(it) }
            LockSubToggle("Hızlı dönüş bildirimi", "Kilit ekranında herkese açık sessiz kısayol bildirimi", notifOn) { v ->
                if (v && Build.VERSION.SDK_INT >= 33 && !Notifier.allowed(ctx)) {
                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                UiPrefs.setLockNotif(v)
            }
            LockSubToggle("Ekranı açık tut", "Pil tüketimini artırır; yalnızca kilit ekranı modunda aktiftir", keepAwake) { UiPrefs.setLockKeepAwake(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("Önizle", {
                    com.mmetem55.vardimi.system.LockScreen.preview.value = true
                }, Icons.Filled.Visibility, filled = true)
                SmallButton("Sistem izinleri", onOpenSettings, Icons.Filled.Security)
            }
            Hint("MIUI / Flyme / ColorOS cihazlarda ek olarak Uygulama Bilgileri → Diğer İzinler → Kilit ekranında göster seçeneğini açman gerekebilir.")
        }
    }
}

@Composable
private fun LockSubToggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Hint(sub)
        }
        Switch(checked, { v ->
            onChange(v)
            (ctx as? android.app.Activity)?.let { com.mmetem55.vardimi.system.LockScreen.apply(it) }
        })
    }
}
