package com.mmetem55.vardimi.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.mmetem55.vardimi.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Self-update from GitHub releases. Flow: latest release -> pick the APK for this device ->
 * download and compare SHA-256 with SHA256SUMS.txt -> check package name, version and signing
 * certificate against the installed app -> hand the file to the system PackageInstaller.
 */
object AppUpdate {
    private const val REPO = "mmetem55/vardi-mi"
    const val ACTION = "com.mmetem55.vardimi.UPDATE_STATUS"

    class Asset(val name: String, val url: String, val size: Long)
    enum class Reason { Network, NoAsset, NoChecksum, ChecksumMismatch, SignatureMismatch, WrongPackage, NotNewer, InstallFailed }

    sealed interface State {
        object Idle : State
        object Checking : State
        class Latest(val version: String) : State
        class Available(val version: String, val notes: String, val apk: Asset, val sums: Asset?) : State
        class Downloading(val version: String, val percent: Int) : State
        object Verifying : State
        object Installing : State
        class Ready(val update: Available) : State
        class NeedPermission(val update: Available) : State
        class Failed(val reason: Reason) : State
    }

    val state = MutableStateFlow<State>(State.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var pendingApk: File? = null
    @Volatile private var triedFallback = false

    private fun busy() = state.value.let { it is State.Checking || it is State.Downloading || it is State.Verifying || it is State.Installing }

    private fun prefs(app: Context) = app.getSharedPreferences("appupdate", Context.MODE_PRIVATE)
    private fun updDir(app: Context) = File(app.filesDir, "update")

    /** Nightly download on an unmetered network; user can turn it off. */
    fun autoOn(ctx: Context) = prefs(ctx.applicationContext).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) { prefs(ctx.applicationContext).edit().putBoolean("auto", on).apply(); AppUpdateJob.schedule(ctx.applicationContext) }

    /** A verified APK left by the nightly job that is still newer than the installed app, or null. */
    private fun staged(app: Context): State.Available? {
        val p = prefs(app); val name = p.getString("name", null) ?: return null; val ver = p.getString("ver", null) ?: return null
        val f = File(updDir(app), name)
        val ok = f.isFile && runCatching { newer(ver, installed(app).versionName ?: "0") }.getOrDefault(false)
        if (!ok) { clearStaged(app); return null }
        return State.Available(ver, p.getString("notes", "") ?: "", Asset(name, "", f.length()), null)
    }
    private fun clearStaged(app: Context) { updDir(app).deleteRecursively(); prefs(app).edit().remove("name").remove("ver").remove("notes").apply() }

    /** Called on launch: shows an already downloaded update as ready. */
    fun restore(ctx: Context) {
        val app = ctx.applicationContext
        if (busy()) return
        val s = staged(app)
        if (s != null) state.value = State.Ready(s) else if (state.value is State.Ready) state.value = State.Idle
    }

    fun check(ctx: Context) {
        if (busy()) return
        val app = ctx.applicationContext
        staged(app)?.let { state.value = State.Ready(it); return }
        state.value = State.Checking
        job = scope.launch {
            state.value = try { fetch(app) } catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(Reason.Network) }
        }
    }

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val a = when (val s = state.value) { is State.Available -> s; is State.Ready -> s.update; is State.NeedPermission -> s.update; else -> return }
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) { state.value = State.NeedPermission(a); return }
        job = scope.launch {
            state.value = try { doInstall(app, a) } catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(Reason.Network) }
        }
    }

    internal fun finished(ctx: Context, ok: Boolean, aborted: Boolean) {
        if (ok) {
            pendingApk = null
            triedFallback = false
            clearStaged(ctx.applicationContext)
        } else if (aborted) {
            pendingApk = null
            triedFallback = false
        }
        state.value = if (ok || aborted) State.Idle else State.Failed(Reason.InstallFailed)
    }

    /** Official FileProvider + ACTION_VIEW handoff to the Android system package installer. */
    internal fun fallbackInstall(ctx: Context): Boolean {
        val f = pendingApk?.takeIf { it.isFile } ?: return false
        if (triedFallback) return false
        triedFallback = true
        return runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(view)
            state.value = State.Idle
            true
        }.getOrDefault(false)
    }

    // ---- release lookup ----

    private fun fetch(app: Context): State {
        val j = JSONObject(Http.get("https://api.github.com/repos/$REPO/releases/latest"))
        val tag = j.getString("tag_name").removePrefix("v")
        if (!newer(tag, installed(app).versionName ?: "0")) return State.Latest(installed(app).versionName ?: tag)
        val arr = j.getJSONArray("assets")
        val assets = (0 until arr.length()).map { i -> arr.getJSONObject(i).let { Asset(it.getString("name"), it.getString("browser_download_url"), it.optLong("size")) } }
        val apks = assets.filter { it.name.endsWith(".apk", true) }
        val apk = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi -> apks.firstOrNull { it.name.endsWith("-$abi.apk") } }
            ?: apks.firstOrNull { it.name.endsWith("-universal.apk") } ?: return State.Failed(Reason.NoAsset)
        val sums = assets.firstOrNull { it.name.equals("SHA256SUMS.txt", true) || it.name.equals("SHA256SUMS", true) }
        val notes = j.optString("body").lineSequence().map { it.trim() }.filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").replace("**", "").replace("`", "") }.take(5).joinToString("\n")
        return State.Available(tag, notes, apk, sums)
    }

    internal fun newer(remote: String, local: String): Boolean {
        fun parts(s: String) = s.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) { val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }; if (a != b) return a > b }
        return false
    }

    // ---- download, verify, install ----

    private class Dl(val file: File?, val fail: State?)

    /** Downloads the APK, compares SHA-256 with the release checksums and checks package, version and signer. */
    private fun download(app: Context, a: State.Available, report: Boolean): Dl {
        val sums = a.sums ?: return Dl(null, State.Failed(Reason.NoChecksum))
        val expected = Http.get(sums.url).lineSequence().map { it.trim().split(Regex("\\s+"), 2) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == a.apk.name }?.get(0)?.lowercase()
        if (expected == null || expected.length != 64) return Dl(null, State.Failed(Reason.NoChecksum))

        val dir = updDir(app).apply { deleteRecursively(); mkdirs() }
        val file = File(dir, a.apk.name)
        if (report) state.value = State.Downloading(a.version, 0)
        val md = MessageDigest.getInstance("SHA-256")
        val c = URL(a.apk.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 30_000; c.readTimeout = 60_000; c.setRequestProperty("User-Agent", Http.UA)
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: a.apk.size
            var done = 0L; var last = -1
            c.inputStream.use { i -> file.outputStream().use { o ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    o.write(buf, 0, n); md.update(buf, 0, n); done += n
                    val p = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                    if (report && p != last) { last = p; state.value = State.Downloading(a.version, p) }
                }
            } }
        } finally { c.disconnect() }

        if (report) state.value = State.Verifying
        fun bad(r: Reason): Dl { file.delete(); return Dl(null, State.Failed(r)) }
        if (hex(md.digest()) != expected) return bad(Reason.ChecksumMismatch)
        val info = archive(app.packageManager, file) ?: return bad(Reason.InstallFailed)
        if (info.packageName != app.packageName) return bad(Reason.WrongPackage)
        val cur = installed(app)
        if (code(info) <= code(cur)) return bad(Reason.NotNewer)
        if (signers(info).intersect(signers(cur)).isEmpty()) return bad(Reason.SignatureMismatch)
        return Dl(file, null)
    }

    /** Night job: fetch and verify a newer release, keep it, tell the user. Returns false when it should be retried. */
    fun nightly(app: Context): Boolean {
        if (!autoOn(app)) return true
        if (staged(app) != null) return true
        val s = fetch(app) as? State.Available ?: return true
        val d = download(app, s, false)
        val f = d.file ?: return d.fail !is State.Failed || (d.fail as State.Failed).reason != Reason.Network
        prefs(app).edit().putString("ver", s.version).putString("name", f.name).putString("notes", s.notes).apply()
        state.value = State.Ready(staged(app) ?: return true)
        UpdateNotice.post(app, s.version)
        return true
    }

    private fun doInstall(app: Context, a: State.Available): State {
        val pm = app.packageManager
        val ready = staged(app)?.takeIf { it.version == a.version }?.let { File(updDir(app), it.apk.name) }
        val file = ready ?: download(app, a, true).let { it.file ?: return it.fail!! }
        pendingApk = file; triedFallback = false
        val pi = pm.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= 26) setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            if (Build.VERSION.SDK_INT >= 33) setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
            if (Build.VERSION.SDK_INT >= 34) setRequestUpdateOwnership(true)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            file.inputStream().use { i -> s.openWrite("vardimi", 0, file.length()).use { o -> i.copyTo(o, 1 shl 16); s.fsync(o) } }
            val intent = Intent(app, UpdateReceiver::class.java).setAction(ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            state.value = State.Installing
            s.commit(PendingIntent.getBroadcast(app, id, intent, flags).intentSender)
        }
        return State.Installing
    }

    // ---- package helpers ----

    @Suppress("DEPRECATION")
    private val certFlags get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun installed(app: Context): PackageInfo = app.packageManager.getPackageInfo(app.packageName, certFlags)
    private fun archive(pm: PackageManager, f: File): PackageInfo? = pm.getPackageArchiveInfo(f.path, certFlags)

    @Suppress("DEPRECATION")
    private fun code(i: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(i: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) i.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else i.signatures
        return sigs?.map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }?.toSet() ?: emptySet()
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
}

/** Receives the PackageInstaller result: opens the system confirmation or reports the outcome. */
class UpdateReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(ctx: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val c = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                runCatching { c?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(c) }
            }
            PackageInstaller.STATUS_SUCCESS -> AppUpdate.finished(ctx, ok = true, aborted = false)
            PackageInstaller.STATUS_FAILURE_ABORTED -> AppUpdate.finished(ctx, ok = false, aborted = true)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                if (!AppUpdate.fallbackInstall(ctx)) AppUpdate.finished(ctx, ok = false, aborted = false)
            }
            else -> AppUpdate.finished(ctx, ok = false, aborted = false)
        }
    }
}
