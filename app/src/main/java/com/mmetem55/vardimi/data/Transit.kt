package com.mmetem55.vardimi.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Istanbul minibus lines and timetables from the İBB open-data GTFS set (bundled as assets/transit.json. */
object Transit {
    class Stop(val id: String, val name: String, val lat: Double, val lon: Double)
    /** [mask] bit 0 = Monday … bit 6 = Sunday; [windows] = {startMin, endMin, headwayMin (0 = single trip)} */
    class Svc(val mask: Int, val windows: List<IntArray>)
    class Dir(val head: String, val stops: List<String>, val off: IntArray, val svc: List<Svc>, val poly: String)
    class Route(val id: String, val name: String, val group: String, val no: String, val dirs: List<Dir>, val mode: String = "b", val agency: String = "") {
        /** ferries are known by their long name ("BEŞİKTAŞ - KABATAŞ - …"), minibuses by the line name */
        val title: String get() = when (mode) { "f" -> group.ifBlank { name }; "r" -> group.split('-').joinToString(" - ") { Tr.nice(it.trim()) }; else -> name }
        val subtitle: String get() = when (mode) { "f" -> agency; "r" -> if (name == "B1") "Marmaray" else ""; else -> group }
        /** short badge text: the line number when known, else initials */
        val badge: String get() = if (mode == "r") name else if (mode == "f") name.take(5).uppercase() else no.ifBlank { name.split(Regex("[^\\p{L}0-9]+")).filter { it.isNotBlank() }.take(3).joinToString("") { it.take(1) }.uppercase() }
    }

    /** Colour of the TCDD suburban lines on the map and in badges. */
    const val RAIL_COLOR = 0xFF00695C.toInt()

    val ready = MutableStateFlow(false)
    var routes: List<Route> = emptyList(); private set
    var stops: Map<String, Stop> = emptyMap(); private set
    /** stop id -> (route, direction index, index within the direction) */
    var index: Map<String, List<Triple<Route, Int, Int>>> = emptyMap(); private set
    private val loadLock = kotlinx.coroutines.sync.Mutex()

    suspend fun load(ctx: Context) = withContext(Dispatchers.IO) {
        if (ready.value) return@withContext
        loadLock.lock() // a second caller waits for the data instead of continuing without it
        if (!ready.value) runCatching {
            val f = java.io.File(ctx.filesDir, "transit.json")
            fun read(i: java.io.InputStream) = i.bufferedReader(Charsets.UTF_8).use { it.readText() }
            // a copy built by an older version has no rail lines: the bundled data is used until it is rebuilt
            val own = if (f.exists()) read(f.inputStream()).takeIf { it.contains("\"m\":\"r\"") } else null
            val o = JSONObject(own ?: read(ctx.assets.open("transit.json")))
            val so = o.getJSONObject("stops"); val sm = HashMap<String, Stop>(so.length() * 2)
            for (k in so.keys()) { val a = so.getJSONArray(k); sm[k] = Stop(k, a.getString(0), a.getDouble(1), a.getDouble(2)) }
            val ra = o.getJSONArray("routes")
            val rs = ArrayList<Route>(ra.length()); val idx = HashMap<String, MutableList<Triple<Route, Int, Int>>>()
            for (i in 0 until ra.length()) {
                val r = ra.getJSONObject(i); val da = r.getJSONArray("d"); val dirs = ArrayList<Dir>()
                for (j in 0 until da.length()) {
                    val d = da.getJSONObject(j)
                    val sa = d.getJSONArray("s"); val oa = d.getJSONArray("o"); val sv = d.getJSONArray("sv")
                    dirs += Dir(d.getString("h"), List(sa.length()) { sa.getString(it) }, IntArray(oa.length()) { oa.getInt(it) },
                        List(sv.length()) { k -> val e = sv.getJSONArray(k); val w = e.getJSONArray(1); Svc(e.getInt(0), List(w.length()) { q -> w.getJSONArray(q).let { t -> intArrayOf(t.getInt(0), t.getInt(1), t.getInt(2)) } }) }, d.optString("p"))
                }
                val route = Route(r.getString("id"), r.getString("n").trim(), r.optString("g").trim(), r.optString("no"), dirs, r.optString("m", "b"), r.optString("a"))
                rs += route
                dirs.forEachIndexed { di, d -> d.stops.forEachIndexed { si, sid -> idx.getOrPut(sid) { ArrayList() } += Triple(route, di, si) } }
            }
            routes = rs.sortedBy { Tr.fold(it.name) }; stops = sm; index = idx; modeStops.clear(); labels.clear(); named = null
            ready.value = true
        }.let {}
        loadLock.unlock()
    }

    suspend fun reload(ctx: Context) { ready.value = false; load(ctx) }

    private val modeStops = HashMap<String, List<Stop>>()
    /** Stops served by routes of one mode ("b" minibus/dolmuş, "f" ferry). */
    fun stopsOf(mode: String): List<Stop> = modeStops.getOrPut(mode) { index.filter { (_, v) -> v.any { it.first.mode == mode } }.keys.mapNotNull { stops[it] } }

    class Plan(val route: Route, val dirIdx: Int, val from: Int, val to: Int, val walk: Int, val ride: Int)
    private fun dm(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double { val x = Math.toRadians(bLon - aLon) * Math.cos(Math.toRadians((aLat + bLat) / 2)); val y = Math.toRadians(bLat - aLat); return Math.sqrt(x * x + y * y) * 6371000.0 }
    /** Direct connections: board a stop near the origin, ride, get off near the destination. Best (least walking + riding) first. */
    fun plan(oLat: Double, oLon: Double, dLat: Double, dLon: Double, mode: String, radius: Double = 450.0): List<Plan> {
        val out = ArrayList<Plan>()
        for (r in routes(mode)) r.dirs.forEachIndexed { di, d ->
            var bi = -1; var bd = radius
            for (i in d.stops.indices) { val s = stops[d.stops[i]] ?: continue; val m = dm(oLat, oLon, s.lat, s.lon); if (m < bd) { bd = m; bi = i } }
            if (bi < 0) return@forEachIndexed
            var bj = -1; var bd2 = radius
            for (j in bi + 1 until d.stops.size) { val s = stops[d.stops[j]] ?: continue; val m = dm(dLat, dLon, s.lat, s.lon); if (m < bd2) { bd2 = m; bj = j } }
            if (bj < 0) return@forEachIndexed
            out += Plan(r, di, bi, bj, (bd + bd2).toInt(), Math.max(1, d.off.getOrElse(bj) { 0 } - d.off.getOrElse(bi) { 0 }))
        }
        return out.sortedBy { it.ride + it.walk / 80 }.distinctBy { it.route.id to it.from }.take(25)
    }
    /** Next departure times (minutes) from the boarding stop at/after [after]; falls back to the first of the day. */
    fun nextAt(d: Dir, idx: Int, day: String, after: Int, n: Int = 3): List<Int> {
        val all = departures(d, day).map { it + d.off.getOrElse(idx) { 0 } }
        return all.filter { it >= after }.take(n).ifEmpty { all.take(1) }
    }

    /** Today's day type in Istanbul: "I" weekday, "C" Saturday, "P" Sunday. */
    fun dayType(): String = Repo.dayType()
    private fun bit(day: String) = when (day) { "C" -> 5; "P" -> 6; else -> 0 } // weekday: Monday's service pattern

    /** Departure minutes (from midnight) at the first stop, sorted. Windows repeat every headway; single trips stay as they are. */
    fun departures(d: Dir, day: String): List<Int> {
        val b = bit(day); val out = java.util.TreeSet<Int>()
        for (s in d.svc) if ((s.mask shr b) and 1 == 1) for (w in s.windows) {
            if (w[2] <= 0) out += w[0] else { var t = w[0]; while (t <= w[1]) { out += t; t += w[2] } }
        }
        return out.toList()
    }
    /** Headway (minutes) of the window that contains [minute], or the nearest later one; null when there is none. */
    fun headway(d: Dir, day: String, minute: Int): Int? {
        val b = bit(day)
        return d.svc.filter { (it.mask shr b) and 1 == 1 }.flatMap { it.windows.toList() }.filter { it[2] > 0 && it[1] >= minute }.minByOrNull { it[0] }?.get(2)
    }

    /** The day's windows merged and sorted: {start, end, headway}. */
    fun windows(d: Dir, day: String): List<IntArray> { val b = bit(day); return d.svc.filter { (it.mask shr b) and 1 == 1 }.flatMap { it.windows }.distinctBy { "${it[0]}-${it[1]}-${it[2]}" }.sortedBy { it[0] } }

    fun fmt(min: Int) = "%02d:%02d".format((min / 60) % 24, min % 60)

    /** Google polyline (precision 5) -> lat/lon pairs. */
    fun decode(s: String): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>(); var i = 0; var la = 0; var lo = 0
        fun next(): Int { var r = 0; var sh = 0; while (i < s.length) { val b = s[i++].code - 63; r = r or ((b and 0x1F) shl sh); sh += 5; if (b < 0x20) break }; return if (r and 1 != 0) (r shr 1).inv() else r shr 1 }
        while (i < s.length) { la += next(); lo += next(); out += la / 1e5 to lo / 1e5 }
        return out
    }
    fun route(id: String) = routes.firstOrNull { it.id == id }
    fun routes(mode: String) = routes.filter { it.mode == mode }

    /** About 570 minibus stops are only named "Minibüs Durağı" in the open data; they get the nearest named place as a hint. */
    fun isGeneric(name: String) = Tr.fold(name).trim().let { it.isEmpty() || it == "minibus duragi" || it == "durak" || it == "duragi" }
    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Stops with a real name, listed once: checking every name again for every unnamed stop took tens of seconds. */
    @Volatile private var named: List<Stop>? = null

    fun label(s: Stop): String = labels.getOrPut(s.id) {
        if (!isGeneric(s.name)) return@getOrPut Tr.nice(s.name)
        var best: String? = null; var bd = 220.0
        fun d(la: Double, lo: Double): Double { val x = Math.toRadians(lo - s.lon) * Math.cos(Math.toRadians(s.lat)); val y = Math.toRadians(la - s.lat); return Math.sqrt(x * x + y * y) * 6371000.0 }
        val others = named ?: stops.values.filter { !isGeneric(it.name) }.also { named = it }
        // the box (about 220 m) rules out nearly every stop before the distance is computed
        for (o in others) if (Math.abs(o.lat - s.lat) < 0.002 && Math.abs(o.lon - s.lon) < 0.0027) { val m = d(o.lat, o.lon); if (m < bd) { bd = m; best = Tr.nice(o.name) } }
        Repo.stops.value?.let { db -> runCatching { for (i in com.mmetem55.vardimi.Native.nearest(s.lat, s.lon, 3)) { val m = d(db.lat[i], db.lon[i]); if (m < bd) { bd = m; best = Tr.nice(db.names[i]) } } }.let {} }
        best?.let { "${Tr.nice(s.name.ifBlank { "Minibüs Durağı" })} · $it" } ?: Tr.nice(s.name.ifBlank { "Minibüs Durağı" })
    }
}
