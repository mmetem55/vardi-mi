package com.mmetem55.vardimi.data

import android.content.Context
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Real road geometry of every İETT route variant. */
object Shapes {
    class Variant(val code: String, val hat: String, val dir: String, val no: Int, val name: String, val length: Int, internal val off: Int, internal val len: Int) {
        val isMain get() = no == 0
    }
    val ready = MutableStateFlow(false)
    /** Everything a reader needs, published with one write so a reload can never mix old offsets with a new buffer. */
    private class Snap(val byCode: Map<String, Variant>, val byHat: Map<String, MutableList<Variant>>)
    @Volatile private var snap = Snap(emptyMap(), emptyMap())
    private val cache = object : LinkedHashMap<String, Pair<DoubleArray, DoubleArray>>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<DoubleArray, DoubleArray>>?) = size > 48
    }
    private val rx = Regex("^(.+)_([GD])_D(\\d+)$")

    fun init(ctx: Context, scope: CoroutineScope) { scope.launch(Dispatchers.IO) { load(ctx) } }

    /** Reads shapes.bin from app storage when an updated copy exists, else the one bundled in the APK. */
    suspend fun load(ctx: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val f = java.io.File(ctx.filesDir, "shapes.bin")
            val b = if (f.exists()) f.readBytes() else ctx.assets.open("shapes.bin").use { it.readBytes() }
            // Keep shapes.bin strictly in native Rust memory; local JVM ByteArray is GC'd after load.
            com.mmetem55.vardimi.Native.shapesInit(b)
            val codeMap = HashMap<String, Variant>(); val hatMap = HashMap<String, MutableList<Variant>>()
            var p = 8; val n = i32(b, 4)
            repeat(n) {
                val cl = b[p].toInt() and 0xFF; p++
                val code = String(b, p, cl, Charsets.UTF_8); p += cl
                val nl = (b[p].toInt() and 0xFF) or ((b[p + 1].toInt() and 0xFF) shl 8); p += 2
                val name = String(b, p, nl, Charsets.UTF_8); p += nl
                val length = i32(b, p); val dl = i32(b, p + 4); p += 8
                val m = rx.find(code)
                if (m != null) {
                    val v = Variant(code, m.groupValues[1], m.groupValues[2], m.groupValues[3].toInt(), name, length, p, dl)
                    codeMap[code] = v; hatMap.getOrPut(v.hat) { ArrayList() } += v
                }
                p += dl
            }
            snap = Snap(codeMap, hatMap); synchronized(cache) { cache.clear() }
            ready.value = true
        }
    }

    private fun i32(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    /** All variants of a line direction: main route first, then the extra ones by number. */
    fun variants(hat: String, dir: String): List<Variant> = (snap.byHat[hat] ?: emptyList()).filter { it.dir == dir }.sortedBy { it.no }
    fun variant(code: String?): Variant? = code?.let { snap.byCode[it] }
    /** The variant to draw: the requested one, else the main one, else the longest. */
    fun pick(hat: String, dir: String, code: String? = null): Variant? =
        variant(code)?.takeIf { it.hat == hat && it.dir == dir } ?: variants(hat, dir).let { l -> l.firstOrNull { it.isMain } ?: l.maxByOrNull { it.length } }

    /** Decoded (lat[], lon[]) via Rust core with bounded LRU cache. */
    fun points(v: Variant): Pair<DoubleArray, DoubleArray> = runCatching {
        synchronized(cache) { cache[v.code]?.let { return@runCatching it } }
        val inter = com.mmetem55.vardimi.Native.decodeShapeAt(v.off, v.len) ?: return@runCatching DoubleArray(0) to DoubleArray(0)
        val n = inter.size / 2
        val la = DoubleArray(n)
        val lo = DoubleArray(n)
        for (i in 0 until n) { la[i] = inter[i * 2]; lo[i] = inter[i * 2 + 1] }
        val decoded = la to lo
        synchronized(cache) { cache[v.code] = decoded }
        decoded
    }.getOrElse { DoubleArray(0) to DoubleArray(0) }
}
