package com.mmetem55.vardimi.data

import android.content.Context
import android.util.Log
import com.mmetem55.vardimi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream

/**
 * Every named place of İstanbul (streets, neighbourhoods, schools, hospitals, shops …) from OpenStreetMap, shipped with
 * the app and searched on the device. Built by tools/build_place_index.py.
 *
 * Matching folds Turkish letters while it compares, so no second, folded copy of 150 000 names is kept in memory.
 */
object PlaceIndex {
    /** Positions in the type list of the build tool and of the string array "place_types". */
    const val STREET = 1
    /** Types offered as their own category in the place search. */
    val CATEGORIES = listOf(2, 5, 4, 3, 13, 12, 14, 8, 9, 6, 7, 11, 15)
    /** Types worth pointing out around the user. */
    private val AROUND = setOf(2, 3, 4, 5, 6, 7, 8, 12, 13, 14)

    /** All names lie in one character array; a String is made only for a place that is actually shown. */
    private class Data(val text: CharArray, val start: IntArray, val lat: IntArray, val lon: IntArray, val type: ByteArray, val area: ShortArray, val areas: Array<String>, val types: Array<String>) {
        val size get() = lat.size
        fun name(i: Int) = String(text, start[i], start[i + 1] - start[i])
    }

    @Volatile private var data: Data? = null

    @Synchronized
    private fun load(ctx: Context): Data? = data ?: runCatching {
        val t = System.currentTimeMillis()
        java.io.DataInputStream(GZIPInputStream(ctx.assets.open("places_osm.bin"), 1 shl 16).buffered(1 shl 16)).use { r ->
            fun bytes(n: Int) = ByteArray(n).also { r.readFully(it) }
            require(String(bytes(4)) == "VPL2")
            val na = r.readInt(); val n = r.readInt()
            val areas = String(bytes(r.readInt()), Charsets.UTF_8).split('\n').toTypedArray()
            require(areas.size == na)
            fun ints() = IntArray(n).also { java.nio.ByteBuffer.wrap(bytes(n * 4)).asIntBuffer().get(it) }
            val lat = ints(); val lon = ints()
            val type = bytes(n)
            val area = ShortArray(n).also { java.nio.ByteBuffer.wrap(bytes(n * 2)).asShortBuffer().get(it) }
            val lengths = bytes(n)
            val start = IntArray(n + 1)
            for (i in 0 until n) start[i + 1] = start[i] + (lengths[i].toInt() and 0xFF)
            val rawNames = bytes(r.readInt())
            val utf8Off = IntArray(n + 1)
            var bp = 0
            val text = String(rawNames, Charsets.UTF_8).toCharArray()
            require(text.size == start[n])
            // Compute exact UTF-8 byte offsets per entry for compact Rust storage
            for (i in 0 until n) {
                utf8Off[i] = bp
                var cc = start[i]
                val ce = start[i + 1]
                while (cc < ce) {
                    val ch = text[cc++].code
                    bp += when {
                        ch < 0x80 -> 1
                        ch < 0x800 -> 2
                        ch in 0xD800..0xDBFF -> { if (cc < ce) cc++; 4 }
                        else -> 3
                    }
                }
            }
            utf8Off[n] = bp
            if (bp == rawNames.size) {
                runCatching { com.mmetem55.vardimi.Native.placesInit(lat, lon, type, utf8Off, rawNames) }
            }
            Data(text, start, lat, lon, type, area, areas, ctx.resources.getStringArray(R.array.place_types))
        }.also { Log.i("VardiPlaces", "${it.size} places in ${System.currentTimeMillis() - t} ms") }
    }.onFailure { Log.w("VardiPlaces", it) }.getOrNull().also { data = it }

    /** Reads the index in the background so the first search does not wait for it. */
    suspend fun warm(ctx: Context) { withContext(Dispatchers.IO) { load(ctx) } }

    private fun fold(c: Char): Char = when {
        c in 'a'..'z' || c in '0'..'9' -> c
        c == 'I' || c == 'İ' || c == 'ı' -> 'i'
        c in 'A'..'Z' -> (c.code + 32).toChar()
        c == 'Ş' || c == 'ş' -> 's'
        c == 'Ğ' || c == 'ğ' -> 'g'
        c == 'Ü' || c == 'ü' -> 'u'
        c == 'Ö' || c == 'ö' -> 'o'
        c == 'Ç' || c == 'ç' -> 'c'
        else -> c.lowercaseChar()
    }

    /** Position of [q] (already folded) in the characters [from] until [to] of [s], or -1. */
    private fun find(s: CharArray, from: Int, to: Int, q: String): Int {
        val qLen = q.length
        if (qLen == 0) return 0
        val first = q[0]
        val end = to - qLen
        for (i in from..end) {
            if (fold(s[i]) != first) continue
            var k = 1
            while (k < qLen && fold(s[i + k]) == q[k]) k++
            if (k == qLen) return i - from
        }
        return -1
    }

    private fun Data.find(i: Int, q: String) = find(text, start[i], start[i + 1], q)

    private fun holds(s: String, q: String): Boolean {
        val qLen = q.length
        if (qLen == 0) return true
        val first = q[0]
        val end = s.length - qLen
        for (i in 0..end) {
            if (fold(s[i]) != first) continue
            var k = 1
            while (k < qLen && fold(s[i + k]) == q[k]) k++
            if (k == qLen) return true
        }
        return false
    }

    private fun Data.place(i: Int) = Places.Place(name(i), lat[i] / 1e5, lon[i] / 1e5, "${types[type[i].toInt()]} · ${areas[area[i].toInt()]}", "osm:${type[i]}")

    /** Squared distance in a local flat frame: only used to order entries. */
    private fun Data.far(i: Int, la: Int, lo: Int): Long { val y = (lat[i] - la).toLong(); val x = (lon[i] - lo) * 3L / 4; return x * x + y * y }

    private fun Data.nearestOf(indices: List<Int>, near: Pair<Double, Double>?, limit: Int): List<Int> {
        if (near == null) return indices.take(limit)
        val la = (near.first * 1e5).toInt(); val lo = (near.second * 1e5).toInt()
        return indices.sortedBy { far(it, la, lo) }.take(limit)
    }

    /**
     * Places whose name, neighbourhood, district or type holds every word of [query] (at least one word in the name).
     * Names that start with the query come first, neighbourhoods before the rest; within each group the closest to [near].
     */
    fun search(ctx: Context, query: String, near: Pair<Double, Double>? = null, limit: Int = 40): List<Places.Place> {
        val d = load(ctx) ?: return emptyList()
        val q = Places.fold(query.trim()); val words = q.split(' ').filter { it.isNotEmpty() }
        if (q.length < 2) return emptyList()
        if (words.size == 1) {
            val fast = runCatching {
                com.mmetem55.vardimi.Native.placesSearch(q, near != null, near?.first ?: 0.0, near?.second ?: 0.0, limit)
            }.getOrNull()
            if (fast != null && fast.isNotEmpty()) return fast.map { d.place(it) }
        }
        val groups = Array(4) { ArrayList<Int>() }
        for (i in 0 until d.size) {
            val at = d.find(i, q)
            val group = when {
                at == 0 -> if (d.type[i].toInt() == 0) 0 else 1
                at > 0 -> 2
                words.size > 1 && words.any { d.find(i, it) >= 0 } && words.all { d.find(i, it) >= 0 || holds(d.areas[d.area[i].toInt()], it) || holds(d.types[d.type[i].toInt()], it) } -> 3
                else -> continue
            }
            groups[group].add(i)
        }
        val out = ArrayList<Int>(limit)
        for (g in groups) { if (out.size >= limit) break; out += d.nearestOf(g, near, limit - out.size) }
        return out.map { d.place(it) }
    }

    /** Places of one type, the closest to [near] first (alphabetical without a location), optionally filtered by name. */
    fun ofType(ctx: Context, type: Int, query: String, near: Pair<Double, Double>?, limit: Int = 150): List<Places.Place> {
        val d = load(ctx) ?: return emptyList()
        val q = Places.fold(query.trim())
        val hits = ArrayList<Int>()
        for (i in 0 until d.size) if (d.type[i].toInt() == type && (q.isEmpty() || d.find(i, q) >= 0)) hits += i
        return d.nearestOf(hits, near, limit).map { d.place(it) }
    }

    /** Points of interest within about [metres] of a spot, closest first. */
    fun around(ctx: Context, lat: Double, lon: Double, limit: Int, metres: Int = 800): List<Places.Place> {
        val d = load(ctx) ?: return emptyList()
        val la = (lat * 1e5).toInt(); val lo = (lon * 1e5).toInt(); val reach = (metres * 0.9).toLong().let { it * it }
        val hits = ArrayList<Int>()
        for (i in 0 until d.size) if (d.type[i].toInt() in AROUND && d.far(i, la, lo) < reach) hits += i
        return d.nearestOf(hits, lat to lon, limit).map { d.place(it) }
    }

    /** Draw order of the map: the lower, the earlier it gets room. Streets and neighbourhoods are on the base map already. */
    private val RANK = intArrayOf(-1, -1, 9, 8, 4, 3, 6, 5, 11, 7, 12, 10, 1, 0, 2, 13, 14, 15, 0, 16, 17)

    /**
     * Places to draw in a map view. Zoomed out only landmarks and public services appear; every step closer adds more
     * kinds, as map apps do.
     */
    fun inView(ctx: Context, south: Double, west: Double, north: Double, east: Double, zoom: Double, limit: Int = 350): List<Places.Place> {
        val d = load(ctx) ?: return emptyList()
        val top = when { zoom < 13.8 -> return emptyList(); zoom < 15 -> 4; zoom < 16 -> 9; zoom < 17 -> 13; else -> 17 }
        val fast = runCatching {
            com.mmetem55.vardimi.Native.placesInView(south, west, north, east, top, limit)
        }.getOrNull()
        if (fast != null) return fast.map { d.place(it) }
        val s = (south * 1e5).toInt(); val n = (north * 1e5).toInt(); val w = (west * 1e5).toInt(); val e = (east * 1e5).toInt()
        val ranked = Array(top + 1) { ArrayList<Int>() }
        for (i in 0 until d.size) {
            if (d.lat[i] < s || d.lat[i] > n || d.lon[i] < w || d.lon[i] > e) continue
            val r = RANK[d.type[i].toInt()]
            if (r in 0..top && ranked[r].size < limit) ranked[r].add(i)
        }
        return ranked.asSequence().flatMap { it.asSequence() }.take(limit).map { d.place(it) }.toList()
    }

    fun rank(type: Int) = RANK.getOrElse(type) { 17 }.coerceAtLeast(0)

    /** The place or street a tap on the map most likely means, within about [metres]. */
    fun at(ctx: Context, lat: Double, lon: Double, metres: Int = 120): Places.Place? {
        val d = load(ctx) ?: return null
        val la = (lat * 1e5).toInt(); val lo = (lon * 1e5).toInt()
        var best = -1; var bd = (metres * 0.9).toLong().let { it * it }
        for (i in 0 until d.size) { val m = d.far(i, la, lo); if (m < bd) { bd = m; best = i } }
        return if (best >= 0) d.place(best) else null
    }
}
