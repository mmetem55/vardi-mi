package com.mmetem55.vardimi.data

import android.content.Context
import com.mmetem55.vardimi.Native
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Walkable streets and rail tracks of İstanbul (OpenStreetMap, tools/build_ways.py), used to draw a journey along real
 * ways. Cell inflation happens on the device and graph construction, snapping, and A* routing run natively in Rust
 * ([Native.wayRoute]); no position leaves the phone.
 */
object WayGraph {
    const val ROADS = 0
    const val RAILS = 1
    private const val LAT0 = 40.0
    private const val LON0 = 27.0
    private const val DLAT = 0.02
    private const val DLON = 0.025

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
        repeat(n) {
            val layer = buf.get().toInt()
            val cy = buf.short.toInt()
            val cx = buf.short.toInt()
            index[key(layer, cy, cx)] = intArrayOf(buf.int, buf.int)
        }
        File(b, index)
    }.getOrNull().also { file = it }

    private fun metres(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val x = (lo2 - lo1) * 111_320.0 * cos(Math.toRadians(la1))
        val y = (la2 - la1) * 110_540.0
        return sqrt(x * x + y * y)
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
        val s = minOf(from.first, to.first) - margin
        val n = maxOf(from.first, to.first) + margin
        val w = minOf(from.second, to.second) - margin
        val e = maxOf(from.second, to.second) + margin

        val cellsOut = ByteArrayOutputStream(16 * 1024)
        val lens = ArrayList<Int>(16)
        val chunk = ByteArray(1 shl 14)
        val inflater = Inflater()
        try {
            for (cy in ((s - LAT0) / DLAT).toInt()..((n - LAT0) / DLAT).toInt()) {
                for (cx in ((w - LON0) / DLON).toInt()..((e - LON0) / DLON).toInt()) {
                    val at = f.index[key(layer, cy, cx)] ?: continue
                    val before = cellsOut.size()
                    inflater.reset()
                    inflater.setInput(f.bytes, at[0], at[1])
                    while (!inflater.finished()) {
                        val read = inflater.inflate(chunk)
                        if (read == 0) break
                        cellsOut.write(chunk, 0, read)
                    }
                    val cellLen = cellsOut.size() - before
                    if (cellLen > 0) lens.add(cellLen)
                }
            }
        } finally {
            inflater.end()
        }
        if (lens.isEmpty()) return null
        val lensArr = IntArray(lens.size) { lens[it] }
        val coords = Native.wayRoute(cellsOut.toByteArray(), lensArr, layer, from.first, from.second, to.first, to.second)
            ?: return null
        val pts = coords.size / 2
        if (pts < 2) return null
        return List(pts) { i -> coords[i * 2] to coords[i * 2 + 1] }
    }
}
