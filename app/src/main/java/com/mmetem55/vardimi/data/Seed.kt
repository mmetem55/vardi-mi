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
        // a first start that was cut off leaves lists without routes: unpack what is missing, never overwrite
        val routes = File(ctx.filesDir, "routes").list()?.size ?: 0
        if (marker.exists() && routes > 300) return false
        val ok = runCatching {
            ctx.assets.open("seed.zip").use { raw ->
                ZipInputStream(raw.buffered(1 shl 16)).use { z ->
                    val now = System.currentTimeMillis()
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.isDirectory || e.name.contains("..") || e.name.startsWith("/") || e.name.contains('\\')) continue
                        val base = ctx.filesDir.canonicalFile
                        val f = File(base, e.name).canonicalFile
                        if (!f.path.startsWith(base.path + File.separator)) continue
                        f.parentFile?.mkdirs()
                        if (f.exists() && f.length() > 0) continue
                        // written under a temporary name, so a half-written file is never taken for a complete one
                        val tmp = File(f.path + ".tmp"); tmp.outputStream().use { o -> z.copyTo(o, 1 shl 16) }
                        if (tmp.renameTo(f)) f.setLastModified(now)
                    }
                }
            }
        }.isSuccess
        if (ok) marker.writeText("$VERSION")
        return ok
    }
}
