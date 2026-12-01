package com.mmetem55.vardimi.system

import android.content.Context
import java.io.File
import java.security.MessageDigest

/** Size and SHA-256 records for the data packs kept in app storage; a damaged pack is removed so the bundled copy takes over. */
object Integrity {
    private val PACKS = mapOf("shapes.bin" to "shapes", "transit.json" to "transit", "segments.bin" to "segments")
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("integrity", Context.MODE_PRIVATE)

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256"); val b = ByteArray(1 shl 16)
        f.inputStream().use { i -> while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Remember the state of a pack that was just installed completely. */
    fun record(ctx: Context, file: File) { if (file.exists()) prefs(ctx).edit().putString(file.name, "${file.length()}:${sha256(file)}").apply() }

    private fun structureOk(f: File): Boolean = runCatching {
        when (f.name) {
            "shapes.bin" -> f.length() > 1_000_000 && f.inputStream().use { i -> ByteArray(4).also { i.read(it) }.decodeToString() == "VSH1" }
            "transit.json" -> f.length() > 10_000 && f.inputStream().use { i -> i.skip(f.length() - 2); i.read().toChar().let { it == '}' || it == '\n' } }
            else -> f.length() > 1_000
        }
    }.getOrDefault(false)

    /** Checks the packs; [deep] also re-hashes them. Returns the names of the packs that were damaged and removed. */
    fun verify(ctx: Context, deep: Boolean): List<String> {
        val bad = ArrayList<String>(); val p = prefs(ctx)
        for ((fname, key) in PACKS) {
            val f = File(ctx.filesDir, fname); if (!f.exists()) continue
            val rec = p.getString(fname, null)
            var ok = structureOk(f)
            if (ok && rec != null) {
                val size = rec.substringBefore(':').toLongOrNull()
                if (size != f.length()) ok = false
                else if (deep && rec.substringAfter(':') != sha256(f)) ok = false
            }
            if (!ok) {
                android.util.Log.w("VardiIntegrity", "$fname is damaged, removing")
                f.delete(); p.edit().remove(fname).apply()
                ctx.getSharedPreferences("updates", Context.MODE_PRIVATE).edit().remove("${key}_mod").remove("${key}_at").remove("${key}_base").apply()
                bad += key
            } else if (rec == null) record(ctx, f)
        }
        p.edit().putLong("verified_at", System.currentTimeMillis()).putString("verified", if (bad.isEmpty()) "ok" else bad.joinToString(",")).apply()
        return bad
    }
    // ---- database: line list and stop list ----
    private val DB = listOf("hat.json", "durak.json")
    private fun dbDir(ctx: Context) = File(ctx.filesDir, "static")

    /** Records one database file that was just written completely. */
    fun recordDb(file: File) {
        val app = com.mmetem55.vardimi.system.Lang.app
        if (file.exists() && file.name in DB) prefs(app).edit().putString("db/" + file.name, "${file.length()}:${sha256(file)}").apply()
    }
    fun recordDb(ctx: Context) = DB.forEach { recordDb(File(dbDir(ctx), it)) }

    private fun dbStructureOk(f: File): Boolean = runCatching {
        f.length() > 1_000 && java.io.RandomAccessFile(f, "r").use { r ->
            val head = r.read().toChar(); r.seek(maxOf(0L, f.length() - 8)); val tail = ByteArray(8).also { r.read(it) }.decodeToString().trim()
            head == '[' && tail.endsWith("]")
        }
    }.getOrDefault(false)

    /** Checks the database files; [deep] also re-hashes them. A damaged file is deleted so it is downloaded again. Returns the damaged names. */
    fun verifyDb(ctx: Context, deep: Boolean): List<String> {
        val bad = ArrayList<String>(); val p = prefs(ctx)
        for (name in DB) {
            val f = File(dbDir(ctx), name); if (!f.exists()) continue
            val rec = p.getString("db/$name", null)
            var ok = dbStructureOk(f)
            if (ok && rec != null) {
                if (rec.substringBefore(':').toLongOrNull() != f.length()) ok = false
                else if (deep && rec.substringAfter(':') != sha256(f)) ok = false
            }
            if (!ok) { android.util.Log.w("VardiIntegrity", "$name is damaged, removing"); f.delete(); p.edit().remove("db/$name").apply(); ctx.getSharedPreferences("updates", Context.MODE_PRIVATE).edit().remove("static_at").apply(); bad += name }
            else if (rec == null) recordDb(f)
        }
        p.edit().putLong("db_verified_at", System.currentTimeMillis()).putString("db_verified", if (bad.isEmpty()) "ok" else bad.joinToString(",")).apply()
        return bad
    }
    fun dbVerifiedAt(ctx: Context) = prefs(ctx).getLong("db_verified_at", 0L)
    fun dbResult(ctx: Context) = prefs(ctx).getString("db_verified", "") ?: ""

    fun verifiedAt(ctx: Context) = prefs(ctx).getLong("verified_at", 0L)
    fun lastResult(ctx: Context) = prefs(ctx).getString("verified", "") ?: ""
}
