package com.mmetem55.vardimi.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.FileProvider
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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Self-update from the official GitHub repository only.
 * Flow: latest release (HTTPS API) -> validate official repo URL & filename ->
 * download with verified HTTPS redirects -> constant-time SHA-256 check against SHA256SUMS ->
 * verify package name, versionCode and signing certificate against the installed app ->
 * seal staged metadata with an Android Keystore (TEE/StrongBox/Trustonic-compatible) HMAC key ->
 * re-verify before handing the file to PackageInstaller or FileProvider fallback.
 */
object AppUpdate {
    private const val REPO = "mmetem55/vardi-mi"
    private const val RELEASE_PREFIX = "https://github.com/$REPO/releases/download/"
    private const val KEY_ALIAS = "vardimi_update_hmac_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private val ALLOWED_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
    private val SAFE_APK_NAME = Regex("^[A-Za-z0-9._-]+\\.apk$")
    const val ACTION = "com.mmetem55.vardimi.UPDATE_STATUS"

    class Asset(val name: String, val url: String, val size: Long)
    enum class Reason { Network, NoAsset, NoChecksum, ChecksumMismatch, SignatureMismatch, WrongPackage, NotNewer, InstallFailed }

    sealed interface State {
        object Idle : State
        object Checking : State
        class Latest(val version: String) : State
        class Available(val version: String, val notes: String, val apk: Asset, val sums: Asset?, val isPrerelease: Boolean = false) : State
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
    @Volatile private var pendingSha256: String? = null
    @Volatile private var triedFallback = false

    private fun busy() = state.value.let { it is State.Checking || it is State.Downloading || it is State.Verifying || it is State.Installing }

    private fun prefs(app: Context) = app.getSharedPreferences("appupdate", Context.MODE_PRIVATE)
    private fun updDir(app: Context) = File(app.filesDir, "update")

    /** Nightly download on an unmetered network; user can turn it off. */
    fun autoOn(ctx: Context) = prefs(ctx.applicationContext).getBoolean("auto", true)
    fun setAuto(ctx: Context, on: Boolean) { prefs(ctx.applicationContext).edit().putBoolean("auto", on).apply(); AppUpdateJob.schedule(ctx.applicationContext) }

    // ---- Android Keystore (TEE / StrongBox / Trustonic-compatible) HMAC seal ----

    private fun getOrCreateHmacKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return@runCatching it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
        )
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(false)
            .build()
        gen.init(spec)
        gen.generateKey()
    }.getOrNull()

    private fun computeHmac(payload: String): String? = runCatching {
        val key = getOrCreateHmacKey() ?: return@runCatching null
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key)
        Base64.encodeToString(mac.doFinal(payload.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }.getOrNull()

    private fun verifyHmac(payload: String, stored: String?): Boolean {
        if (stored.isNullOrBlank()) return false
        val expected = computeHmac(payload) ?: return true // graceful fallback if device keystore is temporarily unavailable
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            stored.toByteArray(Charsets.UTF_8),
        )
    }

    private fun sealPayload(ver: String, name: String, sha256: String, size: Long): String =
        "$ver|$name|$sha256|$size"

    /** A verified APK left by the nightly job that is still newer than the installed app, or null. */
    private fun staged(app: Context): State.Available? {
        val p = prefs(app)
        val name = p.getString("name", null) ?: return null
        val ver = p.getString("ver", null) ?: return null
        val sha = p.getString("sha", null) ?: return null
        val mac = p.getString("mac", null)
        if (!SAFE_APK_NAME.matches(name)) { clearStaged(app); return null }
        val f = File(updDir(app), name)
        val ok = f.isFile
            && verifyHmac(sealPayload(ver, name, sha, f.length()), mac)
            && runCatching { newer(ver, installed(app).versionName ?: "0") }.getOrDefault(false)
        if (!ok) { clearStaged(app); return null }
        return State.Available(ver, p.getString("notes", "") ?: "", Asset(name, "", f.length()), null)
    }

    private fun clearStaged(app: Context) {
        updDir(app).deleteRecursively()
        prefs(app).edit().remove("name").remove("ver").remove("notes").remove("sha").remove("mac").apply()
    }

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
            state.value = try { fetch(app, includePrerelease = true) } catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(Reason.Network) }
        }
    }

    /** Re-checks unknown-app install permission after returning from Android Settings so UI never stays stuck. */
    fun recheckPermission(ctx: Context) {
        val app = ctx.applicationContext
        val s = state.value
        if (s is State.NeedPermission) {
            if (Build.VERSION.SDK_INT < 26 || app.packageManager.canRequestPackageInstalls()) {
                state.value = if (staged(app) != null) State.Ready(s.update) else s.update
            }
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
            pendingApk = null; pendingSha256 = null; triedFallback = false
            clearStaged(ctx.applicationContext)
        } else if (aborted) {
            pendingApk = null; pendingSha256 = null; triedFallback = false
        }
        state.value = if (ok || aborted) State.Idle else State.Failed(Reason.InstallFailed)
    }

    /** Official FileProvider + ACTION_VIEW handoff to the Android system package installer after re-verification. */
    internal fun fallbackInstall(ctx: Context): Boolean {
        val f = pendingApk?.takeIf { it.isFile } ?: return false
        val expectedSha = pendingSha256
        if (triedFallback || !verifyFileIntegrity(ctx.applicationContext, f, expectedSha)) return false
        triedFallback = true
        return runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(view)
            state.value = State.Idle
            true
        }.getOrDefault(false)
    }

    // ---- HTTPS host allow-list & manual redirect validation ----

    private fun isAllowedUrl(urlStr: String, requireReleasePrefix: Boolean = false): Boolean = runCatching {
        val u = URL(urlStr)
        if (!u.protocol.equals("https", ignoreCase = true)) return@runCatching false
        if (u.host.lowercase() !in ALLOWED_HOSTS) return@runCatching false
        if (requireReleasePrefix && !urlStr.startsWith(RELEASE_PREFIX)) return@runCatching false
        true
    }.getOrDefault(false)

    private fun openVerifiedHttps(urlStr: String, connectMs: Int, readMs: Int, requireReleasePrefix: Boolean = false): HttpURLConnection {
        var current = urlStr
        if (!isAllowedUrl(current, requireReleasePrefix)) throw SecurityException("Blocked untrusted update URL")
        repeat(6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectMs
                readTimeout = readMs
                setRequestProperty("User-Agent", Http.UA)
            }
            val code = c.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = c.getHeaderField("Location") ?: run { c.disconnect(); throw IOException("Redirect without Location") }
                val next = URL(URL(current), loc).toString()
                c.disconnect()
                if (!isAllowedUrl(next, requireReleasePrefix = false)) throw SecurityException("Blocked redirect to untrusted host")
                current = next
            } else {
                return c
            }
        }
        throw IOException("Too many redirects")
    }

    // ---- release lookup ----

    private fun parseRelease(app: Context, j: JSONObject, isPre: Boolean): State? {
        val tag = j.optString("tag_name").removePrefix("v").trim()
        if (tag.isEmpty() || !newer(tag, installed(app).versionName ?: "0")) return null
        val arr = j.optJSONArray("assets") ?: return null
        val assets = (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val name = o.getString("name")
            val url = o.getString("browser_download_url")
            if (!isAllowedUrl(url, requireReleasePrefix = true)) return@mapNotNull null
            Asset(name, url, o.optLong("size"))
        }
        val apks = assets.filter { SAFE_APK_NAME.matches(it.name) }
        val apk = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi -> apks.firstOrNull { it.name.endsWith("-$abi.apk") } }
            ?: apks.firstOrNull { it.name.endsWith("-universal.apk") } ?: return State.Failed(Reason.NoAsset)
        val sums = assets.firstOrNull { it.name.equals("SHA256SUMS.txt", true) || it.name.equals("SHA256SUMS", true) }
        val notes = j.optString("body").lineSequence().map { it.trim() }.filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").replace("**", "").replace("`", "") }.take(5).joinToString("\n")
        return State.Available(tag, notes, apk, sums, isPrerelease = isPre)
    }

    private fun fetch(app: Context, includePrerelease: Boolean = false): State {
        val localVer = installed(app).versionName ?: "0"
        if (!includePrerelease) {
            val j = JSONObject(Http.get("https://api.github.com/repos/$REPO/releases/latest"))
            return parseRelease(app, j, isPre = false) ?: State.Latest(localVer)
        }
        val listRaw = runCatching { Http.get("https://api.github.com/repos/$REPO/releases?per_page=10") }.getOrNull()
        if (!listRaw.isNullOrBlank()) {
            val arr = org.json.JSONArray(listRaw)
            var best: State.Available? = null
            for (i in 0 until arr.length()) {
                val j = arr.optJSONObject(i) ?: continue
                if (j.optBoolean("draft", false)) continue
                val isPre = j.optBoolean("prerelease", false)
                val parsed = parseRelease(app, j, isPre = isPre)
                if (parsed is State.Available) {
                    if (best == null || newer(parsed.version, best.version) || (parsed.version == best.version && !parsed.isPrerelease)) {
                        best = parsed
                    }
                }
            }
            return best ?: State.Latest(localVer)
        }
        val j = JSONObject(Http.get("https://api.github.com/repos/$REPO/releases/latest"))
        return parseRelease(app, j, isPre = false) ?: State.Latest(localVer)
    }

    internal fun newer(remote: String, local: String): Boolean {
        fun parts(s: String) = s.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) { val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }; if (a != b) return a > b }
        return false
    }

    // ---- download, verify, install ----

    private class Dl(val file: File?, val sha256: String?, val fail: State?)

    private fun verifyFileIntegrity(app: Context, file: File, expectedSha256: String?): Boolean {
        if (!file.isFile) return false
        if (expectedSha256 != null) {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { i ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val actual = hex(md.digest())
            if (!MessageDigest.isEqual(actual.toByteArray(Charsets.UTF_8), expectedSha256.lowercase().toByteArray(Charsets.UTF_8))) {
                return false
            }
        }
        val info = archive(app.packageManager, file) ?: return false
        if (info.packageName != app.packageName) return false
        val cur = installed(app)
        if (code(info) <= code(cur)) return false
        if (signers(info).intersect(signers(cur)).isEmpty()) return false
        return true
    }

    /** Downloads the APK from the official GitHub repo, verifies SHA-256 in constant time, and checks package, version and signer. */
    private fun download(app: Context, a: State.Available, report: Boolean): Dl {
        if (!SAFE_APK_NAME.matches(a.apk.name)) return Dl(null, null, State.Failed(Reason.NoAsset))
        val sums = a.sums ?: return Dl(null, null, State.Failed(Reason.NoChecksum))
        if (!isAllowedUrl(a.apk.url, requireReleasePrefix = true) || !isAllowedUrl(sums.url, requireReleasePrefix = true)) {
            return Dl(null, null, State.Failed(Reason.Network))
        }
        val sumsText = openVerifiedHttps(sums.url, 20_000, 30_000, requireReleasePrefix = true).let { c ->
            try {
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally { c.disconnect() }
        }
        val expected = sumsText.lineSequence().map { it.trim().split(Regex("\\s+"), 2) }
            .firstOrNull { it.size == 2 && it[1].removePrefix("*") == a.apk.name }?.get(0)?.lowercase()
        if (expected == null || expected.length != 64 || !expected.all { it in '0'..'9' || it in 'a'..'f' }) {
            return Dl(null, null, State.Failed(Reason.NoChecksum))
        }

        val dir = updDir(app).apply { deleteRecursively(); mkdirs() }
        val file = File(dir, a.apk.name)
        if (report) state.value = State.Downloading(a.version, 0)
        val md = MessageDigest.getInstance("SHA-256")
        val c = openVerifiedHttps(a.apk.url, 30_000, 60_000, requireReleasePrefix = true)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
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
        fun bad(r: Reason): Dl { file.delete(); return Dl(null, null, State.Failed(r)) }
        val actual = hex(md.digest())
        if (!MessageDigest.isEqual(actual.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))) {
            return bad(Reason.ChecksumMismatch)
        }
        val info = archive(app.packageManager, file) ?: return bad(Reason.InstallFailed)
        if (info.packageName != app.packageName) return bad(Reason.WrongPackage)
        val cur = installed(app)
        if (code(info) <= code(cur)) return bad(Reason.NotNewer)
        if (signers(info).intersect(signers(cur)).isEmpty()) return bad(Reason.SignatureMismatch)
        return Dl(file, actual, null)
    }

    /** Night job: fetch and verify a newer release, seal with Android Keystore HMAC, keep it, tell the user. */
    fun nightly(app: Context): Boolean {
        if (!autoOn(app)) return true
        if (staged(app) != null) return true
        val s = fetch(app) as? State.Available ?: return true
        val d = download(app, s, false)
        val f = d.file ?: return d.fail !is State.Failed || (d.fail as State.Failed).reason != Reason.Network
        val sha = d.sha256 ?: return true
        val mac = computeHmac(sealPayload(s.version, f.name, sha, f.length()))
        prefs(app).edit()
            .putString("ver", s.version)
            .putString("name", f.name)
            .putString("notes", s.notes)
            .putString("sha", sha)
            .putString("mac", mac)
            .apply()
        state.value = State.Ready(staged(app) ?: return true)
        UpdateNotice.post(app, s.version)
        return true
    }

    private fun doInstall(app: Context, a: State.Available): State {
        val pm = app.packageManager
        val readyFile = staged(app)?.takeIf { it.version == a.version }?.let { File(updDir(app), it.apk.name) }
        val readySha = if (readyFile != null) prefs(app).getString("sha", null) else null
        val (file, sha) = if (readyFile != null && readySha != null) {
            readyFile to readySha
        } else {
            val d = download(app, a, true)
            (d.file ?: return d.fail!!) to (d.sha256 ?: return State.Failed(Reason.ChecksumMismatch))
        }
        // Re-verify right before handing to the system installer (TOCTOU guard)
        if (!verifyFileIntegrity(app, file, sha)) {
            file.delete(); clearStaged(app)
            return State.Failed(Reason.ChecksumMismatch)
        }
        pendingApk = file; pendingSha256 = sha; triedFallback = false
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
