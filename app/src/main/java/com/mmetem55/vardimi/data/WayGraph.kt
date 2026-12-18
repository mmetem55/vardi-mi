package com.mmetem55.vardimi.data

import android.content.Context
import java.util.zip.Inflater
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Walkable streets and rail tracks of İstanbul (OpenStreetMap, tools/build_ways.py), used to draw a journey along real
 * ways. Routing runs on the device on the few cells around the two points; no position leaves the phone.
 */
object WayGraph {
    const val ROADS = 0
    const val RAILS = 1
    private const val LAT0 = 40.0; private const val LON0 = 27.0; private const val DLAT = 0.02; private const val DLON = 0.025

    private class File(val bytes: ByteArray, val index: HashMap<Long, IntArray>)
    @Volatile private var file: File? = null

    private fun key(layer: Int, cy: Int, cx: Int) = (layer.toLong() shl 40) or (cy.toLong() shl 20) or cx.toLong()

    @Synchronized
    private fun load(ctx: Context): File? = file ?: runCatching {
        val b = ctx.assets.open("ways.bin").use { it.readBytes() }
        val buf = java.nio.ByteBuffer.wrap(b)
        buf.position(4)
        val n = buf.int
        val index = HashMap<Long, IntArray>(n * 2)
        repeat(n) { val layer = buf.get().toInt(); val cy = buf.short.toInt(); val cx = buf.short.toInt(); index[key(layer, cy, cx)] = intArrayOf(buf.int, buf.int) }
        File(b, index)
    }.getOrNull().also { file = it }

    private class Graph {
        val lat = ArrayList<Int>(); val lon = ArrayList<Int>(); val edges = ArrayList<IntArray>()
        private val ids = HashMap<Long, Int>()
        private val links = ArrayList<ArrayList<Int>>()
        fun node(la: Int, lo: Int): Int = ids.getOrPut((la.toLong() shl 32) or lo.toLong()) { lat.add(la); lon.add(lo); links.add(ArrayList(3)); lat.size - 1 }
        fun join(a: Int, b: Int) { if (a != b) { links[a].add(b); links[b].add(a); edges.add(intArrayOf(a, b)) } }
        fun of(n: Int): List<Int> = links[n]
    }

    private fun read(f: File, at: IntArray, g: Graph) {
        val inflater = Inflater()
        inflater.setInput(f.bytes, at[0], at[1])
        val out = java.io.ByteArrayOutputStream(at[1] * 4)
        val chunk = ByteArray(1 shl 14)
        while (!inflater.finished()) { val n = inflater.inflate(chunk); if (n == 0) break; out.write(chunk, 0, n) }
        inflater.end()
        val b = out.toByteArray(); var p = 0
        fun next(): Int { var r = 0L; var s = 0; while (true) { val x = b[p++].toInt() and 0xFF; r = r or ((x and 0x7F).toLong() shl s); if (x < 0x80) break; s += 7 }; return ((r ushr 1) xor -(r and 1)).toInt() }
        repeat(next()) {
            val count = next(); var la = 0; var lo = 0; var prev = -1
            repeat(count) { la += next(); lo += next(); val n = g.node(la, lo); if (prev >= 0) g.join(prev, n); prev = n }
        }
    }

    /** A point on a segment near an end of the journey, with its distance from that end in metres. */
    private class Snap(val a: Int, val b: Int, val lat: Double, val lon: Double, val off: Double)

    private fun metres(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val x = (lo2 - lo1) * 111_320.0 * cos(Math.toRadians(la1)); val y = (la2 - la1) * 110_540.0
        return sqrt(x * x + y * y)
    }

    /** The closest segments around a point: several, because the nearest one may be a dead end or another line's track. */
    private fun snaps(g: Graph, lat: Double, lon: Double, reach: Double): List<Snap> {
        val kx = 111_320.0 * cos(Math.toRadians(lat)); val ky = 110_540.0
        val found = ArrayList<Snap>()
        for ((a, b) in g.edges) {
            val ax = (g.lon[a] / 1e5 - lon) * kx; val ay = (g.lat[a] / 1e5 - lat) * ky
            val dx = (g.lon[b] - g.lon[a]) / 1e5 * kx; val dy = (g.lat[b] - g.lat[a]) / 1e5 * ky
            val n = dx * dx + dy * dy
            val t = if (n == 0.0) 0.0 else (-(ax * dx + ay * dy) / n).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val off = sqrt(px * px + py * py)
            if (off <= reach) found.add(Snap(a, b, lat + py / ky, lon + px / kx, off))
        }
        found.sortBy { it.off }
        val nearest = found.firstOrNull()?.off ?: return emptyList()
        return found.takeWhile { it.off <= nearest + 90.0 }.take(24)
    }

    /**
     * The way from one point to another along streets ([ROADS]) or tracks ([RAILS]), both end points included.
     * Null when the data has no sensible way, so the caller can fall back to a straight line.
     */
    fun route(ctx: Context, layer: Int, from: Pair<Double, Double>, to: Pair<Double, Double>): List<Pair<Double, Double>>? {
        val f = load(ctx) ?: return null
        val direct = metres(from.first, from.second, to.first, to.second)
        if (direct < 15.0) return listOf(from, to)
        if (direct > 12_000.0) return null
        val margin = if (layer == RAILS) 0.02 else 0.007
        val g = Graph()
        val s = minOf(from.first, to.first) - margin; val n = maxOf(from.first, to.first) + margin
        val w = minOf(from.second, to.second) - margin; val e = maxOf(from.second, to.second) + margin
        for (cy in ((s - LAT0) / DLAT).toInt()..((n - LAT0) / DLAT).toInt()) for (cx in ((w - LON0) / DLON).toInt()..((e - LON0) / DLON).toInt()) f.index[key(layer, cy, cx)]?.let { read(f, it, g) }
        val reach = if (layer == RAILS) 350.0 else 250.0
        val starts = snaps(g, from.first, from.second, reach); val ends = snaps(g, to.first, to.second, reach)
        if (starts.isEmpty() || ends.isEmpty()) return null

        val size = g.lat.size
        val cost = DoubleArray(size) { Double.MAX_VALUE }; val back = IntArray(size) { -1 }; val seed = arrayOfNulls<Snap>(size)
        val heap = NodeHeap(maxOf(64, size))
        fun la(i: Int) = g.lat[i] / 1e5
        fun lo(i: Int) = g.lon[i] / 1e5
        fun left(i: Int) = metres(la(i), lo(i), to.first, to.second)
        // leaving the network costs three times its length, so a closer way in is preferred
        for (sn in starts) {
            val ends2 = intArrayOf(sn.a, sn.b)
            for (v in ends2) {
                val c = sn.off * 3 + metres(sn.lat, sn.lon, la(v), lo(v))
                if (c < cost[v]) { cost[v] = c; seed[v] = sn; heap.push(c + left(v), v) }
            }
        }
        val exits = HashMap<Int, Snap>()
        for (sn in ends) for (v in intArrayOf(sn.a, sn.b)) if (exits[v].let { it == null || it.off > sn.off }) exits[v] = sn
        var best = -1; var bestCost = Double.MAX_VALUE
        while (heap.isNotEmpty()) {
            val estimate = heap.peekKey()
            val v = heap.popNode()
            if (estimate >= bestCost + 1) break
            if (estimate > cost[v] + left(v) + 0.01) continue // an older, longer entry
            exits[v]?.let { sn -> val total = cost[v] + metres(la(v), lo(v), sn.lat, sn.lon) + sn.off * 3; if (total < bestCost) { bestCost = total; best = v } }
            for (u in g.of(v)) {
                val c = cost[v] + metres(la(v), lo(v), la(u), lo(u))
                if (c < cost[u]) { cost[u] = c; back[u] = v; seed[u] = null; heap.push(c + left(u), u) }
            }
        }
        if (best < 0) return null
        val path = ArrayList<Pair<Double, Double>>()
        val exit = exits.getValue(best)
        path.add(to); path.add(exit.lat to exit.lon)
        var v = best
        while (true) { path.add(la(v) to lo(v)); if (back[v] < 0) break; v = back[v] }
        seed[v]?.let { path.add(it.lat to it.lon) }
        path.add(from)
        path.reverse()
        val length = path.zipWithNext { a, b -> metres(a.first, a.second, b.first, b.second) }.sum()
        return path.takeIf { length < direct * 4 + 600 }
    }
}


/** Primitive binary min-heap for A* to avoid Pair<Double, Int> boxing and GC pressure. */
private class NodeHeap(initialCap: Int) {
    private var keys = DoubleArray(initialCap)
    private var nodes = IntArray(initialCap)
    private var len = 0

    fun isNotEmpty(): Boolean = len > 0
    fun peekKey(): Double = keys[0]

    fun push(key: Double, node: Int) {
        if (len == keys.size) {
            keys = keys.copyOf(len * 2)
            nodes = nodes.copyOf(len * 2)
        }
        var i = len++
        while (i > 0) {
            val p = (i - 1) ushr 1
            if (keys[p] <= key) break
            keys[i] = keys[p]
            nodes[i] = nodes[p]
            i = p
        }
        keys[i] = key
        nodes[i] = node
    }

    fun popNode(): Int {
        val out = nodes[0]
        val last = --len
        if (last > 0) {
            val k = keys[last]
            val n = nodes[last]
            var i = 0
            val half = last ushr 1
            while (i < half) {
                var c = (i shl 1) + 1
                val r = c + 1
                if (r < last && keys[r] < keys[c]) c = r
                if (k <= keys[c]) break
                keys[i] = keys[c]
                nodes[i] = nodes[c]
                i = c
            }
            keys[i] = k
            nodes[i] = n
        }
        return out
    }
}
