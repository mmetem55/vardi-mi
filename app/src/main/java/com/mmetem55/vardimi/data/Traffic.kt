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
    private var segCount = 0
    private var idToIdx = HashMap<Int, Int>()

    private var speeds: FloatArray? = null; private var cong: ByteArray? = null; private var major: ByteArray? = null; private var speedAt = 0L
    private var idxAt = 0L

    private lateinit var snap: File
    private var assets: android.content.res.AssetManager? = null
    fun init(dir: File, am: android.content.res.AssetManager? = null) { file = File(dir, "segments.bin"); snap = File(dir, "speeds.bin"); assets = am }
    fun hasData() = cong != null
    /** Changes whenever new live speeds arrived (or a saved snapshot was loaded). */
    fun stamp() = speedAt

    /** Last live speeds are kept on disk, so the overlay can appear instantly on the next launch while fresh data downloads. */
    private fun saveSnapshot(sp: FloatArray, cg: ByteArray, mj: ByteArray) {
        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(snap))).use { o ->
                o.writeInt(sp.size); sp.forEach { o.writeFloat(it) }; o.write(cg); o.write(mj)
            }
        }.let {}
    }
    private fun loadSnapshot() {
        runCatching {
            if (!snap.exists() || System.currentTimeMillis() - snap.lastModified() > 6 * 3600_000L) return
            DataInputStream(BufferedInputStream(FileInputStream(snap), 1 shl 16)).use { d ->
                val n = d.readInt(); if (n != segCount) return
                val sp = FloatArray(n) { d.readFloat() }; val cg = ByteArray(n); d.readFully(cg); val mb = ByteArray(n); d.readFully(mb)
                speeds = sp; cong = cg; major = mb; speedAt = snap.lastModified()
            }
        }.let {}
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
        if (!file.exists()) runCatching { assets?.open("segments.bin")?.use { i -> FileOutputStream(file).use { o -> i.copyTo(o) } } }.let {}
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
            val trimLat = la.copyOf(k); val trimLon = lo.copyOf(k)
            segCount = n
            idToIdx = HashMap<Int, Int>(n * 2).also { m -> id.forEachIndexed { i, s -> m[s] = i } }
            // Keep geometry strictly in Rust native memory; local arrays are GC'd after this call.
            Native.initSegments(id, off, trimLat, trimLon)
        }
        loadSnapshot()
        ready = true; status.value = ""
        android.util.Log.i("VardiTraffic", "segments loaded in ${(System.nanoTime() - t0) / 1_000_000} ms ($segCount segments)")
        return true
    }

    /** Live speeds per segment index (km/h, -1 unknown); refreshed at most every 60 s. No documented limit, so we stay gentle. */
    private val recent = object : LinkedHashMap<String, String>(4, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>) = size > 3 }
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
            val sp = FloatArray(segCount) { -1f }; val cg = ByteArray(segCount); val mj = ByteArray(segCount)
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
                            if (v > 0) sp[i] = v.toFloat(); cg[i] = cl.toByte(); mj[i] = if (t != "BM") 1 else 0 // FD/FE = fast roads, bridges, tunnels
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

    /** Uncached Rust traffic GeoJSON builder (used by PerfScreen benchmark). */
    fun benchGeoJson(south: Double, west: Double, north: Double, east: Double, zoom: Double): String {
        val cg = cong ?: return ""
        val mj = major ?: ByteArray(0)
        if (!ready) return ""
        return Native.trafficGeoJson(south, west, north, east, zoom, cg, mj)
    }

    /** GeoJSON of every road that has data in the viewport, built natively in Rust (zero JVM boxing/duplication). */
    suspend fun geoJson(south: Double, west: Double, north: Double, east: Double, zoom: Double): String = withContext(Dispatchers.Default) {
        val cg = cong
        if (!ready || cg == null) return@withContext "{\"type\":\"FeatureCollection\",\"features\":[]}"
        val tg = System.nanoTime()
        val mk = "$speedAt|${Math.round(south * 200)}|${Math.round(west * 200)}|${Math.round(north * 200)}|${Math.round(east * 200)}|${Math.round(zoom * 2)}"
        if (mk == memoKey) return@withContext memoJson
        synchronized(recent) { recent[mk] }?.let { return@withContext it }
        val mj = major ?: ByteArray(0)
        Native.trafficGeoJson(south, west, north, east, zoom, cg, mj).also {
            memoKey = mk; memoJson = it; synchronized(recent) { recent[mk] = it }
            android.util.Log.i("VardiTraffic", "geoJson (Rust) built ${(System.nanoTime() - tg) / 1_000_000} ms, ${it.length / 1024} KB")
        }
    }
}
