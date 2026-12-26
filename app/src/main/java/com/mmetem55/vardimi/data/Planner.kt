package com.mmetem55.vardimi.data

import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import android.content.Context
import com.mmetem55.vardimi.Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Builds the transit network for the native journey planner (rust/src/router.rs) from every loaded source: bus and metrobüs routes,
 * rail lines, minibus and ferry routes. Stops of different modes are joined by walking transfers inside the planner.
 */
object Planner {
    enum class Mode { Bus, Metrobus, Rail, Minibus, Ferry }

    /** [key] opens the line page: hat code, minibus route id or rail line id. */
    class Pattern(val mode: Mode, val badge: String, val title: String, val key: String, val head: String)

    sealed interface Leg
    class Walk(val from: String?, val to: String?, val meters: Int, val minutes: Int) : Leg
    class Ride(val pattern: Pattern, val from: String, val to: String, val stops: Int, val minutes: Int, val wait: Int, val path: List<Pair<Double, Double>>) : Leg
    class Itinerary(val minutes: Int, val legs: List<Leg>) {
        val transfers: Int get() = (legs.count { it is Ride } - 1).coerceAtLeast(0)
        val first: Ride? get() = legs.firstOrNull { it is Ride } as Ride?
    }

    private val lock = Mutex()
    private var stamp = ""
    private var names: Array<String> = emptyArray()
    private var lat = DoubleArray(0); private var lon = DoubleArray(0)
    private var pats: List<Pattern> = emptyList()
    private var po = IntArray(0); private var ps = IntArray(0)

    private fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val x = Math.toRadians(bLon - aLon) * Math.cos(Math.toRadians((aLat + bLat) / 2)); val y = Math.toRadians(bLat - aLat)
        return Math.sqrt(x * x + y * y) * 6371.0
    }

    /** Makes sure the network is built from the data that is available now; cheap when nothing changed. */
    suspend fun ensure(ctx: Context): Boolean = lock.withLock { withContext(Dispatchers.Default) {
        val db = Repo.stops.value ?: return@withContext false
        val t0 = android.os.SystemClock.elapsedRealtime()
        val (rail, lineList) = coroutineScope {
            launch { Repo.loadAllRoutes() }
            launch { runCatching { Transit.load(ctx) }.let {} }
            async { runCatching { Extra.railStations(preferStored = true).orEmpty() to Extra.railLines(preferStored = true).orEmpty() }.getOrDefault(emptyList<Extra.RailStation>() to emptyList()) }.await()
        }
        val railLines = lineList.associateBy { it.id }
        val routes = Repo.loadedRoutes()
        val st = "${routes.size}/${db.size}/${Transit.routes.size}/${rail.size}"
        if (st == stamp) return@withContext true

        val nLat = ArrayList<Double>(db.size + 4000); val nLon = ArrayList<Double>(db.size + 4000); val nName = ArrayList<String>(db.size + 4000)
        for (i in 0 until db.size) { nLat += db.lat[i]; nLon += db.lon[i]; nName += db.names[i] }
        val pOff = ArrayList<Int>(); pOff += 0
        val pStops = ArrayList<Int>(); val pTime = ArrayList<Float>(); val pWait = ArrayList<Float>(); val pMode = ArrayList<Int>(); val pLine = ArrayList<Int>()
        val info = ArrayList<Pattern>(); val groups = HashMap<String, Int>()
        fun add(nodes: List<Int>, times: List<Float>, wait: Float, mode: Mode, group: String, p: Pattern) {
            if (nodes.size < 2) return
            pStops += nodes; pTime += times; pWait += wait; pMode += mode.ordinal; pLine += groups.getOrPut(group) { groups.size }
            pOff += pStops.size; info += p
        }

        // bus and metrobüs: ride time from the line's scheduled minutes per km
        val mb = Repo.metrobusLines().toSet()
        for ((code, r) in routes) {
            val hat = Repo.hat(code) ?: continue
            val mode = if (code in mb) Mode.Metrobus else Mode.Bus
            for ((dir, list) in r.dirs) {
                val nodes = ArrayList<Int>(list.size); val times = ArrayList<Float>(list.size)
                var prev: RouteStop? = null; var t = 0f
                for (s in list) {
                    val idx = db.indexOf(s.code); if (idx < 0) continue
                    prev?.let { t += (km(it.lat, it.lon, s.lat, s.lon) * 1.2 * hat.minPerKm).toFloat() + 0.2f }
                    nodes += idx; times += t; prev = s
                }
                val head = list.lastOrNull()?.name?.let { Tr.nice(it) } ?: ""
                add(nodes, times, if (mode == Mode.Metrobus) 2.5f else 7f, mode, "b$code", Pattern(mode, code, Tr.nice(hat.name.substringBefore(" - ").ifBlank { hat.name }), code, head))
            }
        }

        // minibus and ferry: real offsets and headways from the GTFS data
        val tIdx = HashMap<String, Int>()
        for (route in Transit.routes) {
            val mode = when (route.mode) { "f" -> Mode.Ferry; "r" -> Mode.Rail; else -> Mode.Minibus }
            for (d in route.dirs) {
                val nodes = ArrayList<Int>(); val times = ArrayList<Float>()
                d.stops.forEachIndexed { i, sid ->
                    val s = Transit.stops[sid] ?: return@forEachIndexed
                    val n = tIdx.getOrPut(sid) { nLat += s.lat; nLon += s.lon; nName += Tr.nice(s.name); nLat.size - 1 }
                    nodes += n; times += (d.off.getOrNull(i) ?: i * 2).toFloat()
                }
                val heads = d.svc.flatMap { it.windows }.map { it[2] }.filter { it > 0 }.sorted()
                val wait = if (heads.isEmpty()) 20f else (heads[heads.size / 2] / 2f).coerceIn(2f, 25f)
                add(nodes, times, wait, mode, "t${route.id}", Pattern(mode, route.badge, Tr.nice(route.title), "t:" + route.id, Tr.nice(d.head)))
            }
        }

        // rail: stations of one line in order, both directions
        for ((lineId, list) in rail.groupBy { it.lineId }) {
            val ord = list.sortedBy { it.order }
            val nodes = ord.map { s -> nLat += s.lat; nLon += s.lon; nName += s.name; nLat.size - 1 }
            val fwd = ArrayList<Float>(); var t = 0f
            ord.forEachIndexed { i, s -> if (i > 0) t += (km(ord[i - 1].lat, ord[i - 1].lon, s.lat, s.lon) * 2.3).toFloat() + 0.5f; fwd += t }
            val line = railLines[lineId]; val badge = ord.first().line; val title = line?.name?.takeIf { it.isNotBlank() } ?: badge
            add(nodes, fwd, 3.5f, Mode.Rail, "r$lineId", Pattern(Mode.Rail, badge, title, lineId.toString(), ord.last().name))
            add(nodes.reversed(), fwd.reversed().map { fwd.last() - it }, 3.5f, Mode.Rail, "r$lineId", Pattern(Mode.Rail, badge, title, lineId.toString(), ord.first().name))
        }

        Native.routerBuild(nLat.toDoubleArray(), nLon.toDoubleArray(), pOff.toIntArray(), pStops.toIntArray(), pTime.toFloatArray(), pWait.toFloatArray(), pMode.toIntArray(), pLine.toIntArray())
        names = nName.toTypedArray(); lat = nLat.toDoubleArray(); lon = nLon.toDoubleArray(); pats = info; po = pOff.toIntArray(); ps = pStops.toIntArray()
        stamp = st
        android.util.Log.i("VardiPlan", "network ready in ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        true
    } }

    /** Best journeys first; empty when no connection exists or the network is not ready. */
    fun plan(
        oName: String,
        oLat: Double,
        oLon: Double,
        dName: String,
        dLat: Double,
        dLon: Double,
        max: Int = 50,
        excludedModes: Set<Mode> = emptySet(),
    ): List<Itinerary> {
        if (pats.isEmpty()) return emptyList()
        val mask = excludedModes.fold(0) { acc, m -> acc or (1 shl m.ordinal) }
        val r = Native.routerQueryFiltered(oLat, oLon, dLat, dLon, max, mask)
        val out = ArrayList<Itinerary>(); var i = 1
        repeat(r[0]) {
            val total = r[i++]; val n = r[i++]; val legs = ArrayList<Leg>()
            repeat(n) {
                val kind = r[i]; val a = r[i + 1]; val b = r[i + 2]; val c = r[i + 3]; val min = (r[i + 4] / 10.0).let { Math.round(it).toInt() }; val wait = Math.round(r[i + 5] / 10.0).toInt(); i += 6
                if (kind == 0) legs += Walk(if (a == -1) oName else names[a], if (b == -2) dName else names[b], c, maxOf(1, min))
                else {
                    val base = po[a]
                    legs += Ride(pats[a], names[ps[base + b]], names[ps[base + c]], c - b, maxOf(1, min), wait, (b..c).map { lat[ps[base + it]] to lon[ps[base + it]] })
                }
            }
            out += Itinerary(Math.round(total / 10.0).toInt(), legs)
        }
        return out
    }
}
