package com.mmetem55.vardimi.system

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CrashEntry(val time: Long, val where: String, val device: String, val text: String)

/** Local crash log (same idea as Prytinq). */
object CrashLog {
    private const val DIR = "crashes"
    private const val MAX = 30
    private val IST = TimeZone.getTimeZone("Europe/Istanbul")

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, t -> write(app, t, thread.name); previous?.uncaughtException(thread, t) }
    }

    fun write(ctx: Context, t: Throwable, where: String) {
        runCatching {
            val sw = StringWriter(); t.printStackTrace(PrintWriter(sw))
            val dir = File(ctx.filesDir, DIR).apply { mkdirs() }
            val pi = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
            val header = listOf(where, android.os.Build.VERSION.SDK_INT, android.os.Build.MANUFACTURER, android.os.Build.MODEL, pi?.versionName ?: "?").joinToString("|")
            File(dir, "${System.currentTimeMillis()}.txt").writeText("$header\n$sw")
            dir.listFiles()?.sortedBy { it.name }?.dropLast(MAX)?.forEach { it.delete() }
        }.let {}
    }

    fun entries(ctx: Context): List<CrashEntry> = runCatching {
        File(ctx.filesDir, DIR).listFiles().orEmpty().sortedByDescending { it.name }.mapNotNull { f ->
            val text = f.readText(); val head = text.substringBefore('\n').split('|')
            if (head.size < 5) return@mapNotNull null
            CrashEntry(f.nameWithoutExtension.toLongOrNull() ?: f.lastModified(), head[0], "${head[2]} ${head[3]} · Android ${head[1]} · v${head[4]}", text.substringAfter('\n'))
        }
    }.getOrDefault(emptyList())

    fun count(ctx: Context) = File(ctx.filesDir, DIR).list()?.size ?: 0
    fun clear(ctx: Context) { File(ctx.filesDir, DIR).listFiles()?.forEach { it.delete() } }

    fun fmt(ms: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("tr")).apply { timeZone = IST }.format(Date(ms))

    /** The text that would be shared; shown to the user first. Contains only the stack trace and device/app versions. */
    fun report(ctx: Context, list: List<CrashEntry>): String = buildString {
        val pi = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
        appendLine("Vardı mı? hata raporu")
        appendLine("Sürüm: ${pi?.versionName ?: "?"}")
        appendLine("Cihaz: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("Oluşturulma: ${fmt(System.currentTimeMillis())} (İstanbul saati)")
        list.forEach { e -> appendLine(); appendLine("──── ${fmt(e.time)} · ${e.where} ────"); appendLine(e.device); appendLine(e.text.trim()) }
    }

    /** Writes the report to cache/ as vardimi-hata-<date>.txt and opens the share sheet. */
    fun share(ctx: Context, text: String) {
        val name = "vardimi-hata-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).apply { timeZone = IST }.format(Date()) + ".txt"
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.startsWith("vardimi-hata-")) it.delete() }
        val f = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
