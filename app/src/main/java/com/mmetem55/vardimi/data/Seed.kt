package com.mmetem55.vardimi.data

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream

/** Unpacks the line, stop and route data bundled in the APK on first run, so nothing waits for the network. */
object Seed {
    private const val VERSION = 1

    /** Returns true when the bundled data was installed. An existing install keeps its own (newer) data. */
    fun install(ctx: Context): Boolean {
        val marker = File(ctx.filesDir, ".seed")
        if (marker.exists()) return false
        if (File(ctx.filesDir, "static/durak.json").exists()) { marker.writeText("$VERSION"); return false }
        val ok = runCatching {
            ctx.assets.open("seed.zip").use { raw ->
                ZipInputStream(raw.buffered(1 shl 16)).use { z ->
                    val now = System.currentTimeMillis()
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.isDirectory || e.name.contains("..")) continue
                        val f = File(ctx.filesDir, e.name).also { it.parentFile?.mkdirs() }
                        f.outputStream().use { o -> z.copyTo(o, 1 shl 16) }
                        f.setLastModified(now)
                    }
                }
            }
        }.isSuccess
        if (ok) marker.writeText("$VERSION")
        return ok
    }
}
