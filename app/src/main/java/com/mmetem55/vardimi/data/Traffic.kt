package com.mmetem55.vardimi.data

import android.util.JsonReader
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.system.S
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** İBB UYM traffic data (public, no key): segment geometry (static, cached once) + live segment speeds + city traffic index. */
object Traffic {
    private const val BASE = "https://tkmservices.ibb.gov.tr/web/api/TrafficData"

    val index = MutableStateFlow<Int?>(null) // 0..100 city-wide
    val sides = MutableStateFlow<Pair<Int, Int>?>(null) // European and Anatolian side, when the service reports them
    val status = MutableStateFlow("") // geometry download state
    @Volatile var ready = false; private set

    private lateinit var file: File
    private var ids = IntArray(0); private var offs = IntArray(1); private var vLat = FloatArray(0); private var vLon = FloatArray(0)
    private var idToIdx = HashMap<Int, Int>()
    private var segLen = FloatArray(0)

    private var speeds: FloatArray? = null; private var cong: ByteArray? = null; private var major: BooleanArray? = null; private var speedAt = 0L
    private var idxAt = 0L

    private lateinit var snap: File
    private var assets: android.content.res.AssetManager? = null
    fun init(dir: File, am: android.content.res.AssetManager? = null) { file = File(dir, "segments.bin"); snap = File(dir, "speeds.bin"); assets = am }
    fun hasData() = cong != null
    /** Changes whenever new live speeds arrived (or a saved snapshot was loaded). */
    fun stamp() = speedAt

    /** Last live speeds are kept on disk, so the overlay can appear instantly on the next launch while fresh data downloads. */
    private fun saveSnapshot(sp: FloatArray, cg: ByteArray, mj: BooleanArray) {
        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(snap))).use { o ->
                o.writeInt(sp.size); sp.forEach { o.writeFloat(it) }; o.write(cg); o.write(ByteArray(mj.size) { if (mj[it]) 1 else 0 })
            }
        }
    }
    private fun loadSnapshot() {
        runCatching {
            if (!snap.exists() || System.currentTimeMillis() - snap.lastModified() > 6 * 3600_000L) return
            DataInputStream(BufferedInputStream(FileInputStream(snap), 1 shl 16)).use { d ->
                val n = d.readInt(); if (n != ids.size) return
                val sp = FloatArray(n) { d.readFloat() }; val cg = ByteArray(n); d.readFully(cg); val mb = ByteArray(n); d.readFully(mb)
                speeds = sp; cong = cg; major = BooleanArray(n) { mb[it].toInt() == 1 }; speedAt = snap.lastModified()
            }
        }
    }
    private var memoKey = ""; private var memoJson = ""

    private fun open(path: String, timeout: Int = 60_000): HttpURLConnection =
        (URL("$BASE/$path").openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout; readTimeout = timeout; setRequestProperty("User-Agent", Http.UA); setRequestProperty("Accept", "application/json")
        }

    /** Load segment geometry from disk, or download once (≈6 partitions, then compact binary cache). */
    suspend fun ensureGeometry(userRequested: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (ready) return@withContext true
        // the road geometry ships inside the app (1.5 MB), so traffic never waits for a 40 MB download
        if (!file.exists()) runCatching { assets?.open("segments.bin")?.use { i -> FileOutputStream(file).use { o -> i.copyTo(o) } } }
        if (file.exists() && runCatching { load() }.getOrDefault(false)) return@withContext true
        if (Net.isSaver && !userRequested) { status.value = S(R.string.traffic_wifi); return@withContext false }
        download()
    }

    /** Fetches all road segments from İBB (10 partitions) and replaces the stored geometry atomically; the old file stays if anything fails. */
    suspend fun refreshGeometry(): Boolean = withContext(Dispatchers.IO) { download() }

    private fun download(): Boolean {
        status.value = S(R.string.traffic_dl)
        val tmp = File(file.parentFile, "segments.tmp")
        return try {
            val seg = LinkedHashMap<Int, FloatArray>(); var failed = 0
            for (part in 0..9) {
                val c = open("v3/Segments/$part", 120_000)
                try {
                    if (c.responseCode != 200) { failed++; continue }
                    JsonReader(InputStreamReader(c.inputStream, Charsets.UTF_8).buffered(1 shl 16)).use { r ->
                        r.beginArray()
                        while (r.hasNext()) {
                            var id = -1; var g = ""
                            r.beginObject()
                            while (r.hasNext()) when (r.nextName()) { "S" -> id = r.nextInt(); "G" -> g = r.nextString(); else -> r.skipValue() }
                            r.endObject()
                            if (id >= 0 && !seg.containsKey(id)) parseGeom(g)?.let { seg[id] = it }
                        }
                        r.endArray()
                    }
                } finally { c.disconnect() }
                status.value = S(R.string.traffic_dl) + " ${seg.size}"
            }
            if (failed > 0 || seg.size < 1000) { status.value = S(R.string.traffic_fail); return false }
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { o ->
                o.writeInt(seg.size)
                seg.forEach { (id, f) -> o.writeInt(id); o.writeInt(f.size / 2); f.forEach { o.writeFloat(it) } }
            }
            tmp.renameTo(file)
            val ok = load()
            status.value = ""; ok
        } catch (e: Exception) { status.value = S(R.string.traffic_fail); tmp.delete(); false }
    }

    /** "[[41.02,28.59],[41.03,28.60]]" -> [lat0,lon0,lat1,lon1,…] */
    private fun parseGeom(g: String): FloatArray? {
        val out = ArrayList<Float>(64); var i = 0; val n = g.length
        while (i < n) {
            val c = g[i]
            if (c == '-' || c.isDigit()) {
                var j = i + 1; while (j < n && (g[j].isDigit() || g[j] == '.' || g[j] == '-' || g[j] == 'E' || g[j] == 'e')) j++
                g.substring(i, j).toFloatOrNull()?.let { out.add(it) }; i = j
            } else i++
        }
        return if (out.size >= 4) FloatArray(out.size - out.size % 2) { out[it] } else null
    }

    private fun load(): Boolean {
        val t0 = System.nanoTime()
        DataInputStream(BufferedInputStream(FileInputStream(file), 1 shl 16)).use { d ->
            val n = d.readInt(); val id = IntArray(n); val off = IntArray(n + 1)
            var la = FloatArray(1 shl 18); var lo = FloatArray(1 shl 18); var k = 0
            for (s in 0 until n) {
                id[s] = d.readInt(); val m = d.readInt(); off[s] = k
                if (k + m > la.size) { la = la.copyOf(maxOf(la.size * 2, k + m)); lo = lo.copyOf(la.size) }
                for (q in 0 until m) { la[k] = d.readFloat(); lo[k] = d.readFloat(); k++ }
            }
            off[n] = k
            ids = id; offs = off; vLat = la.copyOf(k); vLon = lo.copyOf(k)
        }
        idToIdx = HashMap<Int, Int>(ids.size * 2).also { m -> ids.forEachIndexed { i, s -> m[s] = i } }
        segLen = FloatArray(ids.size) { sIdx ->
            var m = 0.0
            for (v in offs[sIdx] + 1 until offs[sIdx + 1]) {
                val x = Math.toRadians((vLon[v] - vLon[v - 1]).toDouble()) * Math.cos(Math.toRadians(vLat[v].toDouble())); val y = Math.toRadians((vLat[v] - vLat[v - 1]).toDouble())
                m += Math.sqrt(x * x + y * y) * 6371000.0
            }
            m.toFloat()
        }
        Native.initSegments(ids, offs, vLat, vLon)
        loadSnapshot()
        ready = true; status.value = ""
        android.util.Log.i("VardiTraffic", "segments loaded in ${(System.nanoTime() - t0) / 1_000_000} ms (${ids.size} segments)")
        return true
    }

    /** Live speeds per segment index (km/h, -1 unknown); refreshed at most every 60 s. No documented limit, so we stay gentle. */
    private val recent = object : LinkedHashMap<String, String>(8, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 6 }
    private val speedLock = kotlinx.coroutines.sync.Mutex()
    suspend fun speeds(): FloatArray? = withContext(Dispatchers.IO) {
        if (!ready) return@withContext null
        if (System.currentTimeMillis() - speedAt < Net.ttl(60_000) && speeds != null) return@withContext speeds
        // parallel callers (several lines at once) share one download
        speedLock.lock()
        try {
            if (System.currentTimeMillis() - speedAt < Net.ttl(60_000) && speeds != null) return@withContext speeds
            fetchSpeeds()
        } finally { speedLock.unlock() }
    }

    private fun fetchSpeeds(): FloatArray? {
        return try {
            val sp = FloatArray(ids.size) { -1f }; val cg = ByteArray(ids.size); val mj = BooleanArray(ids.size)
            val c = open("v4/SegmentData")
            try {
                if (c.responseCode != 200) return speeds
                JsonReader(InputStreamReader(c.inputStream, Charsets.UTF_8).buffered(1 shl 16)).use { r ->
                    r.beginObject()
                    while (r.hasNext()) {
                        if (r.nextName() != "Data") { r.skipValue(); continue }
                        r.beginArray()
                        while (r.hasNext()) {
                            var s = -1; var v = 0; var cl = 0; var t = ""
                            r.beginObject()
                            while (r.hasNext()) when (r.nextName()) { "S" -> s = r.nextInt(); "V" -> v = r.nextInt(); "C" -> cl = r.nextInt(); "T" -> t = r.nextString(); else -> r.skipValue() }
                            r.endObject()
                            val i = idToIdx[s] ?: continue
                            if (v > 0) sp[i] = v.toFloat(); cg[i] = cl.toByte(); mj[i] = t != "BM" // FD/FE = fast roads, bridges, tunnels
                        }
                        r.endArray()
                    }
                    r.endObject()
                }
            } finally { c.disconnect() }
            speeds = sp; cong = cg; major = mj; speedAt = System.currentTimeMillis(); saveSnapshot(sp, cg, mj)
            android.util.Log.i("VardiTraffic", "speeds fetched+parsed")
            sp
        } catch (e: Exception) { speeds }
    }

    suspend fun refreshIndex() = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() - idxAt < Net.ttl(60_000) && index.value != null) return@withContext
        try {
            val c = open("v1/TrafficIndex_Sc1_Cont", 20_000)
            try { if (c.responseCode == 200) org.json.JSONObject(c.inputStream.bufferedReader().readText()).let { j ->
                index.value = j.optInt("TI", -1).takeIf { it >= 0 }
                val av = j.optInt("TI_Av", -1); val an = j.optInt("TI_An", -1)
                sides.value = if (av >= 0 && an >= 0) av to an else null
            }; idxAt = System.currentTimeMillis() } finally { c.disconnect() }
        } catch (_: Exception) {}
    }

    private val COLORS = arrayOf("#9E9E9E", "#2E9E5B", "#9CCC3C", "#FFB300", "#E53935", "#8E0000") // 0 unknown, 1 free … 5 jammed

    /** GeoJSON of every road that has data in the viewport, coloured by İBB's congestion class (green → red). */
    suspend fun geoJson(south: Double, west: Double, north: Double, east: Double, zoom: Double): String = withContext(Dispatchers.Default) {
        val cg = cong
        if (!ready || cg == null) return@withContext "{\"type\":\"FeatureCollection\",\"features\":[]}"
        val tg = System.nanoTime()
        val mk = "$speedAt|${Math.round(south * 200)}|${Math.round(west * 200)}|${Math.round(north * 200)}|${Math.round(east * 200)}|${Math.round(zoom * 2)}"
        if (mk == memoKey) return@withContext memoJson
        synchronized(recent) { recent[mk] }?.let { return@withContext it } // panning back to an area built a moment ago costs nothing
        // every road with data is drawn at every zoom; far zoom just keeps fewer vertices per road
        val stepZ = when { zoom < 10.5 -> 6; zoom < 12 -> 3; zoom < 13.5 -> 2; else -> 1 }
        val mj = major
        // fewer features when zoomed out: the biggest roads come first, the rest would be sub-pixel anyway
        val cap = when { zoom < 10.5 -> 5000; zoom < 12 -> 11000; zoom < 13.5 -> 18000; else -> 30000 }
        // The whole city has far more segments than the old 30 000 cap
        val idx = Native.segmentsInBox(south, west, north, east, 2_000_000).let { a ->
            val boxed = a.toTypedArray()
            boxed.sortByDescending { (if (mj?.get(it) == true) 2 else 0) + (if (cg[it] >= 3) 1 else 0) }
            boxed.toIntArray()
        }
        val sb = StringBuilder("{\"type\":\"FeatureCollection\",\"features\":[")
        var first = true; var n = 0
        for (s in idx) {
            val c = cg[s].toInt(); val big = mj?.get(s) == true
            if (c <= 0) continue
            if (++n > cap) break
            val a = offs[s]; val b = offs[s + 1]; val step = maxOf(1, minOf(stepZ, (b - a) / 2))
            if (!first) sb.append(','); first = false
            sb.append("{\"type\":\"Feature\",\"properties\":{\"color\":\"").append(COLORS[c.coerceIn(0, 5)]).append("\",\"k\":").append(if (big) 1 else 0).append("},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[")
            var k = a; var f = true
            while (k < b) { if (!f) sb.append(','); f = false; sb.append('[').append(vLon[k]).append(',').append(vLat[k]).append(']'); k += step }
            if ((b - 1 - a) % step != 0) sb.append(",[").append(vLon[b - 1]).append(',').append(vLat[b - 1]).append(']')
            sb.append("]}}")
        }
        sb.append("]}").toString().also { memoKey = mk; memoJson = it; synchronized(recent) { recent[mk] = it }; android.util.Log.i("VardiTraffic", "geoJson built ${(System.nanoTime() - tg) / 1_000_000} ms, ${it.length / 1024} KB, $n features") }
    }
}
