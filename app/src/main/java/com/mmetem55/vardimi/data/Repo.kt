package com.mmetem55.vardimi.data

import android.content.Context
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.system.S
import com.mmetem55.vardimi.ui.components.dist
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray

/** One place that talks to the İBB/İETT services, caches on disk and respects the live-position quota. No server involved. */
object Repo {
    private const val BASE = "https://api.ibb.gov.tr/iett"
    private const val HDG = "$BASE/UlasimAnaVeri/HatDurakGuzergah.asmx"
    private const val IBB = "$BASE/ibb/ibb.asmx"
    private const val PLAN = "$BASE/UlasimAnaVeri/PlanlananSeferSaati.asmx"
    private const val FILO = "$BASE/FiloDurum/SeferGerceklesme.asmx"
    private const val DUY = "$BASE/UlasimDinamikVeri/Duyurular.asmx"
    private const val IBB360 = "$BASE/ibb/ibb360.asmx"
    private const val ARAC = "$BASE/AracAnaVeri/AracOzellik.asmx"
    private const val WEEK = 7L * 24 * 3600 * 1000
    val IST: TimeZone = TimeZone.getTimeZone("Europe/Istanbul")

    private lateinit var disk: DiskCache
    private lateinit var routeDisk: DiskCache
    lateinit var limiter: RateLimiter; private set
    private lateinit var favPrefs: android.content.SharedPreferences
    private lateinit var appCtx: Context
    // ---------- user data: favourites, recents, settings ----------
    @Volatile private var inited = false
    val favLines = MutableStateFlow<Set<String>>(emptySet())
    val favStops = MutableStateFlow<Set<String>>(emptySet())
    fun toggleFavLine(c: String) { favLines.value = favLines.value.toggle(c); favPrefs.edit().putStringSet("lines", favLines.value).apply(); backupChanged() }
    fun toggleFavStop(c: Int) { favStops.value = favStops.value.toggle(c.toString()); favPrefs.edit().putStringSet("stops", favStops.value).apply(); backupChanged() }
    val recents = MutableStateFlow<List<String>>(emptyList()) // "L:code" / "S:code", newest first
    fun addRecent(k: String) { recents.value = (listOf(k) + recents.value.filter { it != k }).take(8); favPrefs.edit().putString("recents", recents.value.joinToString("|")).apply() }
    fun clearRecents() { recents.value = emptyList(); favPrefs.edit().remove("recents").apply() }
    /** Favourites of the other transport modes: "RL:<railLine>", "RS:<railStation>", "ML:<minibus route>", "MS:<minibus stop>". */
    val favMisc = MutableStateFlow<Set<String>>(emptySet())
    fun toggleFav(key: String) { favMisc.value = favMisc.value.toggle(key); favPrefs.edit().putStringSet("misc", favMisc.value).apply(); backupChanged() }
    val notifyOn = MutableStateFlow(true)
    fun setNotify(v: Boolean) { notifyOn.value = v; favPrefs.edit().putBoolean("notify", v).apply(); backupChanged() }
    /** Tells Android's backup service the user data changed (it then includes fav.xml in the next backup). */
    fun backupChanged() { runCatching { android.app.backup.BackupManager.dataChanged(appCtx.packageName) }.let {} }
    /** Re-reads favourites and settings from the preference files (after Android restored them). */
    fun reloadUserData() {
        favLines.value = favPrefs.getStringSet("lines", emptySet())!!.toSet(); favStops.value = favPrefs.getStringSet("stops", emptySet())!!.toSet()
        bottomUp.value = favPrefs.getBoolean("bottomUp", true); notifyOn.value = favPrefs.getBoolean("notify", true)
        recents.value = favPrefs.getString("recents", "")!!.split('|').filter { it.length > 2 }
        favMisc.value = favPrefs.getStringSet("misc", emptySet())!!.toSet()
        UiPrefs.reload()
        UsageTracker.reload()
    }
    /** After a restore / data loss: make sure the line and stop databases are present again (route files only on an unmetered network). */
    fun resync() { scope.launch { if (hats.value.isEmpty() || stops.value == null) loadStatic(true); loadStopLines(); if (!Net.isSaver) prefetchRoutes() } }
    val bottomUp = MutableStateFlow(true)
    fun setBottomUp(v: Boolean) { bottomUp.value = v; favPrefs.edit().putBoolean("bottomUp", v).apply() }
    private fun Set<String>.toggle(x: String) = if (x in this) this - x else this + x
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, t -> if (::appCtx.isInitialized) com.mmetem55.vardimi.system.CrashLog.write(appCtx, t, "repo") })

    val hats = MutableStateFlow<List<Hat>>(emptyList())
    val stops = MutableStateFlow<StopDb?>(null)
    val status = MutableStateFlow("") // loading / error text for the static database
    val routeProgress = MutableStateFlow(0 to 0) // downloaded routes / total
    val stopLinesVersion = MutableStateFlow(0) // bumps when the stop->lines index changed
    val quota = MutableStateFlow(0) // live-position calls used in the last hour

    private val routes = ConcurrentHashMap<String, Route>()
    private val stopLines = ConcurrentHashMap<Int, MutableSet<String>>()
    private val hatByCode = ConcurrentHashMap<String, Hat>()

    // ---------- lookups ----------
    fun hat(code: String) = hatByCode[code]
    fun linesAt(stopCode: Int): List<String> = stopLines[stopCode]?.sortedWith(compareBy({ it.length }, { it })) ?: emptyList()
    fun cachedRoute(hat: String) = routes[hat]

    /** Direct (no transfer) connection: board at [from] stop index, alight at [to], on [hat]/[dir]. Times use the line's schedule pace. */
    data class Trip(val hat: String, val dir: String, val from: RouteStop, val to: RouteStop, val stops: Int, val meters: Int, val minutes: Int, val walkMeters: Int)

    // ---------- metrobüs ----------
    data class MbStop(val code: Int, val name: String, val ilce: String, val yon: String, val lat: Double, val lon: Double, val lines: List<String>)
    private val MB = Regex("^34[A-Z]{0,2}$")
    private val TABLE_RX = Regex("<Table>(.*?)</Table>", RegexOption.DOT_MATCHES_ALL)
    private val TS_RX = Regex("(\\d{4})-(\\d{2})-(\\d{2})[ T](\\d{2}):(\\d{2}):(\\d{2})")
    /** The metrobüs family: 34, 34A, 34AS, 34B, 34BZ, 34C, 34G, 34T, 34U, 34Z. */
    fun isMetrobus(code: String): Boolean = MB.matches(code)
    fun metrobusLines(): List<String> = hats.value.map { it.code }.filter { MB.matches(it) }.sortedWith(compareBy({ it.length }, { it }))
    /** Metrobüs stops per direction ("G" / "D"), in travel order. */
    /** Result: stops per direction + the destination label of each direction (last stop of the backbone line 34G). */
    class MbDirs(val stops: Map<String, List<MbStop>>, val labels: Map<String, String>)
    @Volatile private var mbCache: MbDirs? = null
    suspend fun metrobusByDir(): MbDirs = mbCache ?: withContext(Dispatchers.IO) {
        val all = metrobusLines()
        coroutineScope { all.map { l -> async { route(l) } }.forEach { it.await() } } // fetch missing routes in parallel
        val lines = (listOf("34G") + all.filter { it != "34G" }).filter { it in all }
        val order = HashMap<String, ArrayList<Int>>(); val info = HashMap<Int, MbStop>(); val on = HashMap<Int, MutableList<String>>()
        // only stops on the 34G corridor count: spur and garage stops of other lines are old or unused
        val corridor = route("34G")?.dirs?.values?.flatten().orEmpty()
        fun near(st: RouteStop) = corridor.isEmpty() || corridor.any { c -> val x = Math.toRadians(c.lon - st.lon) * Math.cos(Math.toRadians(st.lat)); val y = Math.toRadians(c.lat - st.lat); Math.sqrt(x * x + y * y) * 6371000.0 < 250 }
        for (l in lines) {
            val r = route(l) ?: continue
            for ((dir, list) in r.dirs) {
                val ord = order.getOrPut(dir) { ArrayList() }
                val pending = ArrayList<RouteStop>(); var pos = -1
                fun add(st: RouteStop, at: Int) {
                    info[st.code] = MbStop(st.code, st.name, st.ilce, stops.value?.let { d -> d.indexOf(st.code).takeIf { it >= 0 }?.let { d.yon[it] } } ?: "", st.lat, st.lon, emptyList())
                    ord.add(at, st.code)
                }
                for (st in list) {
                    if (!near(st)) continue
                    on.getOrPut(st.code) { ArrayList() }.let { if (l !in it) it += l }
                    if (st.code in info) {
                        pos = ord.indexOf(st.code)
                        if (pending.isNotEmpty()) { pending.forEach { p -> add(p, pos); pos++ }; pending.clear() }   // stops before the first known one go in front of it
                    } else if (pos >= 0) { add(st, pos + 1); pos++ } else pending += st
                }
                pending.forEach { add(it, ord.size) }
            }
        }
        val labels = HashMap<String, String>()
        route("34G")?.dirs?.forEach { (d, l) -> l.lastOrNull()?.let { labels[d] = it.name } }
        MbDirs(order.mapValues { (_, ord) -> ord.map { info[it]!!.copy(lines = on[it].orEmpty()) } }, labels).also { if (it.stops.isNotEmpty()) mbCache = it }
    }

    /** Read-only view of the routes loaded so far. */
    fun loadedRoutes(): Map<String, Route> = routes

    /** Loads every cached route file into memory (needed once per process by the planner). */
    suspend fun loadAllRoutes() = withContext(Dispatchers.IO) {
        // read in parallel: this is most of the wait before the first journey search
        val missing = hats.value.filter { routes[it.code] == null }
        coroutineScope { missing.chunked(maxOf(1, missing.size / 6)).forEach { part -> launch { for (h in part) routeDisk.readAny(fname(h.code))?.let { deserialize(h.code, it) }?.let { routes[h.code] = it } } } }
    }

    /** Lines that run from near the origin to near the destination in the right order, best first. Pure CPU over cached routes. */
    fun trips(oLat: Double, oLon: Double, dLat: Double, dLon: Double, radius: Double = 500.0): List<Trip> {
        fun dist(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
            val x = Math.toRadians(bLon - aLon) * Math.cos(Math.toRadians((aLat + bLat) / 2)); val y = Math.toRadians(bLat - aLat)
            return Math.sqrt(x * x + y * y) * 6371000.0
        }
        val out = ArrayList<Trip>()
        for ((code, r) in routes) {
            val h = hatByCode[code] ?: continue
            for ((dir, list) in r.dirs) {
                var bi = -1; var bd = radius
                var bj = -1; var bd2 = radius; var bjScore = Double.MAX_VALUE
                for (i in list.indices) { val d = dist(oLat, oLon, list[i].lat, list[i].lon); if (d < bd) { bd = d; bi = i } }
                if (bi < 0) continue
                for (j in bi + 1 until list.size) { val d = dist(dLat, dLon, list[j].lat, list[j].lon); if (d < radius && d < bjScore) { bjScore = d; bj = j; bd2 = d } }
                if (bj < 0) continue
                var m = 0.0; for (k in bi until bj) m += dist(list[k].lat, list[k].lon, list[k + 1].lat, list[k + 1].lon)
                out += Trip(code, dir, list[bi], list[bj], bj - bi, m.toInt(), Math.max(2, (m / 1000.0 * h.minPerKm).toInt()), (bd + bd2).toInt())
            }
        }
        return out.sortedBy { it.minutes + it.walkMeters / 80 }.take(30)
    }

    // ---------- related lines ----------
    /** Extra lines of the same code: 142F → 142F-1, 142F-2 …; for a dashed code (KA-1) its base and siblings. */
    fun relatedLines(code: String): List<Hat> {
        val base = code.substringBefore('-')
        return hats.value.filter { it.code != code && (it.code == base || it.code.startsWith("$base-")) }
    }

    // ---------- start-up and caches ----------
    fun init(ctx: Context) {
        if (inited) return; inited = true
        if (::disk.isInitialized) return
        disk = DiskCache(ctx.filesDir.resolve("static"))
        routeDisk = DiskCache(ctx.filesDir.resolve("routes"))
        limiter = RateLimiter(ctx.getSharedPreferences("limits", Context.MODE_PRIVATE))
        favPrefs = ctx.getSharedPreferences("fav", Context.MODE_PRIVATE)
        appCtx = ctx.applicationContext
        UiPrefs.init(ctx); SecureStore.init(ctx); Net.init(ctx); UsageTracker.init(ctx)
        notifyOn.value = favPrefs.getBoolean("notify", true)
        bottomUp.value = favPrefs.getBoolean("bottomUp", true)
        favLines.value = favPrefs.getStringSet("lines", emptySet())!!.toSet(); favStops.value = favPrefs.getStringSet("stops", emptySet())!!.toSet()
        recents.value = favPrefs.getString("recents", "")!!.split('|').filter { it.length > 2 }
        favMisc.value = favPrefs.getStringSet("misc", emptySet())!!.toSet()
        quota.value = limiter.used()
        Traffic.init(ctx.filesDir, ctx.assets); Extra.init(ctx.cacheDir); City.init(ctx.cacheDir); Shapes.init(ctx, scope)
        scope.launch { kotlinx.coroutines.delay(500); PlaceIndex.warm(appCtx) } // ready before the map is first opened
        scope.launch { Traffic.ensureGeometry(); Traffic.refreshIndex(); Traffic.speeds() }
        scope.launch { Seed.install(ctx); runCatching { com.mmetem55.vardimi.system.Integrity.verifyDb(ctx, false) }.let {}; loadStatic(); loadStopLines(); if (!Net.isSaver) prefetchRoutes(); runCatching { metrobusByDir() }.let {} }
        // saver turned off later (Wi-Fi connected): finish the heavy downloads then
        scope.launch { Net.saver.collect { sv -> if (!sv && hats.value.isNotEmpty()) { prefetchRoutes(); Traffic.ensureGeometry() } } }
    }

    /** Lists, routes and the stop index are never deleted before their replacement is complete: only derived caches are dropped. */
    private val CORE = setOf("hat.json", "durak.json", "stoplines.txt")
    private fun dropDerived() { mbCache = null; disk.list().filter { it !in CORE }.forEach { disk.delete(it) } }
    fun refreshAll() { scope.launch { dropDerived(); loadStatic(true); prefetchRoutes() } }
    fun clearCaches() { dropDerived() }

    // ---------- static database ----------
    @Volatile private var durakHash = 0
    private suspend fun loadStatic(force: Boolean = false) {
        status.value = "Hat listesi…"
        val hatJson = fetchCached("hat.json", force, 300) { Http.soap(HDG, "GetHat_json", mapOf("HatKodu" to "")) }
        if (hatJson != null) try {
            val a = JSONArray(hatJson)
            val list = ArrayList<Hat>(a.length())
            // reserve-fleet records such as "YDK" are not lines: no length, no stops, they only keep the route count short
            for (i in 0 until a.length()) a.getJSONObject(i).takeUnless { it.optString("TARIFE") == "TAHSİS" && it.optDouble("HAT_UZUNLUGU", 0.0) <= 0.0 }?.let {
                list += Hat(it.optString("SHATKODU"), it.optString("SHATADI").trim(), it.optString("TARIFE"), it.optDouble("HAT_UZUNLUGU", 0.0), it.optDouble("SEFER_SURESI", 0.0))
            }
            list.sortWith(compareBy({ it.code.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE }, { it.code }))
            list.forEach { hatByCode[it.code] = it }
            hats.value = list
        } catch (e: org.json.JSONException) { disk.delete("hat.json"); if (!force) { loadStatic(true); return } } // poisoned cache: drop it and fetch again once
        status.value = "Durak listesi…"
        val durakJson = fetchCached("durak.json", force, 3000) { Http.soap(HDG, "GetDurak_json", mapOf("DurakKodu" to ""), 90_000) }
        if (durakJson != null && !(stops.value != null && durakJson.hashCode() == durakHash)) {
            durakHash = durakJson.hashCode()
            val db = try { withContext(Dispatchers.Default) { parseStops(durakJson) } } catch (e: org.json.JSONException) { disk.delete("durak.json"); durakHash = 0; if (!force) loadStatic(true); null }
            if (db != null) { Native.initStops(db.lat, db.lon); stops.value = db }
        }
        countRoutes()
        status.value = if (hats.value.isEmpty() || stops.value == null) com.mmetem55.vardimi.system.S(com.mmetem55.vardimi.R.string.data_fail) else ""
    }

    /** How many of the listed lines have a route file on the device. */
    private fun countRoutes() {
        val list = hats.value; if (list.isEmpty()) return
        val onDisk = routeDisk.list().toHashSet()
        routeProgress.value = list.count { fname(it.code) in onDisk } to list.size
    }

    private suspend fun fetchCached(name: String, force: Boolean, minItems: Int = 1, load: () -> String): String? {
        if (!force) disk.read(name, WEEK)?.let { return it }
        // a SOAP fault, maintenance page or truncated body must never replace a good file
        return try { load().takeIf { it.length > 10 && Http.looksJson(it, minItems) }?.also { disk.write(name, it); com.mmetem55.vardimi.system.Integrity.recordDb(disk.file(name)) } ?: disk.readAny(name) }
        catch (e: Exception) { disk.readAny(name) } // offline: stale beats nothing
    }

    private fun parseStops(json: String): StopDb {
        val a = JSONArray(json); val n = a.length()
        val codes = IntArray(n); val names = Array(n) { "" }; val lat = DoubleArray(n); val lon = DoubleArray(n)
        val ilce = Array(n) { "" }; val yon = Array(n) { "" }; val akilli = BooleanArray(n); val fiziki = Array(n) { "" }
        val tip = Array(n) { "" }; val eng = Array(n) { "" }
        var m = 0
        val seen = HashSet<Int>()
        for (i in 0 until n) {
            val o = a.getJSONObject(i)
            val code = o.optInt("SDURAKKODU", -1)
            val pt = o.optString("KOORDINAT") // "POINT (lon lat)"
            val p = pt.substringAfter('(', "").substringBefore(')').trim().split(' ')
            val lo = p.getOrNull(0)?.toDoubleOrNull(); val la = p.getOrNull(1)?.toDoubleOrNull()
            if (code < 0 || lo == null || la == null || !seen.add(code)) continue
            codes[m] = code; names[m] = o.optString("SDURAKADI").trim(); lat[m] = la; lon[m] = lo
            ilce[m] = o.optString("ILCEADI"); yon[m] = o.optString("SYON").trim(); akilli[m] = o.optString("AKILLI") == "VAR"
            fiziki[m] = o.optString("FIZIKI"); tip[m] = o.optString("DURAK_TIPI"); eng[m] = o.optString("ENGELLIKULLANIM"); m++
        }
        Tr.learn(names.copyOfRange(0, m))
        for (i in 0 until m) { ilce[i] = Tr.fix(ilce[i]); yon[i] = Tr.fix(yon[i]) }
        return StopDb(codes.copyOf(m), names.copyOfRange(0, m), lat.copyOf(m), lon.copyOf(m), ilce.copyOfRange(0, m), yon.copyOfRange(0, m), akilli.copyOf(m), fiziki.copyOfRange(0, m), tip.copyOfRange(0, m), eng.copyOfRange(0, m))
    }

    // ---------- routes (ibb.asmx DurakDetay_GYY) ----------
    private const val NO_STOPS = "no-stops"

    private fun fname(hat: String) = URLEncoder.encode(hat, "UTF-8") + ".txt"

    private fun parseRouteXml(hat: String, xml: String): Route? {
        val dirs = LinkedHashMap<String, MutableList<Pair<Int, RouteStop>>>()
        fun tag(s: String, t: String) = Regex("<$t>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(s)?.groupValues?.get(1)?.let { Http.unesc(it) } ?: ""
        for (m in TABLE_RX.findAll(xml)) {
            val r = m.groupValues[1]
            val x = tag(r, "XKOORDINATI").toDoubleOrNull() ?: continue; val y = tag(r, "YKOORDINATI").toDoubleOrNull() ?: continue
            val code = tag(r, "DURAKKODU").toIntOrNull() ?: continue
            dirs.getOrPut(tag(r, "YON")) { ArrayList() } += (tag(r, "SIRANO").toIntOrNull() ?: 0) to RouteStop(code, tag(r, "DURAKADI").trim(), y, x, tag(r, "ILCEADI"))
        }
        if (dirs.isEmpty()) return null
        return Route(hat, dirs.mapValues { e -> e.value.sortedBy { it.first }.map { it.second } })
    }

    private fun serialize(r: Route) = buildString {
        r.dirs.forEach { (d, l) -> l.forEach { append(d).append('\t').append(it.code).append('\t').append(it.name).append('\t').append(it.lat).append('\t').append(it.lon).append('\t').append(it.ilce).append('\n') } }
    }

    private fun deserialize(hat: String, txt: String): Route? {
        val dirs = LinkedHashMap<String, MutableList<RouteStop>>()
        for (line in txt.lineSequence()) {
            val p = line.split('\t'); if (p.size < 6) continue
            dirs.getOrPut(p[0]) { ArrayList() } += RouteStop(p[1].toInt(), p[2], p[3].toDouble(), p[4].toDouble(), p[5])
        }
        return if (dirs.isEmpty()) null else Route(hat, dirs)
    }

    private fun register(r: Route) {
        routes[r.hat] = r
        r.dirs.values.forEach { l -> l.forEach { stopLines.getOrPut(it.code) { ConcurrentHashMap.newKeySet() }.add(r.hat) } }
    }

    /** stop → lines index: one small file; rebuilt from the route files only if missing. */
    private fun loadStopLines() {
        val f = disk.readAny("stoplines.txt")
        val files = routeDisk.list().size
        val header = f?.lineSequence()?.firstOrNull()?.removePrefix("#")?.toIntOrNull()
        if (f != null && header == files) { // index matches the route files on disk
            for (line in f.lineSequence().drop(1)) { val p = line.split('\t'); if (p.size == 2) p[0].toIntOrNull()?.let { c -> stopLines[c] = ConcurrentHashMap.newKeySet<String>().also { it.addAll(p[1].split(',')) } } }
        }
        if (stopLines.isEmpty()) { // file missing, stale or empty: rebuild from the route files
            for (h in hats.value) routeDisk.readAny(fname(h.code))?.let { deserialize(h.code, it) }?.let { r -> r.dirs.values.forEach { l -> l.forEach { stopLines.getOrPut(it.code) { ConcurrentHashMap.newKeySet() }.add(r.hat) } } }
            stopLinesReady = true; saveStopLines()
        }
        stopLinesReady = true
        stopLinesVersion.value++
    }
    // Never persist before the index is loaded: a concurrent prefetch used to overwrite the seeded file with an empty one.
    @Volatile private var stopLinesReady = false
    private fun saveStopLines() { if (!stopLinesReady || stopLines.isEmpty()) return; disk.write("stoplines.txt", "#" + routeDisk.list().size + "\n" + stopLines.entries.joinToString("\n") { it.key.toString() + "\t" + it.value.joinToString(",") }) }

    /** Route for a line: memory → disk → network. */
    suspend fun route(hat: String): Route? {
        routes[hat]?.let { return it }
        return withContext(Dispatchers.IO) {
            routeDisk.readAny(fname(hat))?.let { deserialize(hat, it) }?.let { r -> routes[hat] = r; return@withContext r }
            // a line the service has no stops for is remembered, so it is neither asked on every view nor counted as missing
            if (routeDisk.read(fname(hat), 7L * 24 * 3600_000) == NO_STOPS) return@withContext null
            val xml = runCatching { Http.soap(IBB, "DurakDetay_GYY", mapOf("hat_kodu" to hat)) }.getOrNull() ?: return@withContext null
            val r = runCatching { parseRouteXml(hat, xml) }.getOrNull()
            if (r == null) {
                if (xml.contains("<NewDataSet") && !xml.contains("<Table>")) { routeDisk.write(fname(hat), NO_STOPS); countRoutes() }
                return@withContext null
            }
            routeDisk.write(fname(hat), serialize(r)); register(r); stopLinesVersion.value++; r
        }
    }

    /** Re-downloads route files older than 30 days, 200 per run (all with [force]); returns how many were refreshed. */
    suspend fun refreshRoutes(force: Boolean, report: (Int, Int) -> Unit = { _, _ -> }): Int = withContext(Dispatchers.IO) {
        val stale = hats.value.filter { force || routeDisk.age(fname(it.code)) > 30L * 24 * 3600_000 }.let { if (force) it else it.take(200) }
        if (stale.isEmpty()) 0 else refetch(stale.map { it.code }, report)
    }

    /** Fetches the given routes again (3 at a time) and replaces them on disk and in memory. */
    private suspend fun refetch(codes: List<String>, report: (Int, Int) -> Unit = { _, _ -> }): Int {
        val sem = Semaphore(3); var n = 0
        val tried = java.util.concurrent.atomic.AtomicInteger()
        coroutineScope {
            codes.map { c -> launch { sem.withPermit {
                runCatching { val r = parseRouteXml(c, Http.soap(IBB, "DurakDetay_GYY", mapOf("hat_kodu" to c))) ?: throw IllegalStateException(); routeDisk.write(fname(c), serialize(r)); routes[c] = r; register(r); n++ }.let {}
                report(tried.incrementAndGet(), codes.size)
                delay(100)
            } } }
        }
        saveStopLines(); stopLinesVersion.value++; mbCache = null; countRoutes()
        return n
    }
    /** Re-downloads the line and stop lists. */
    suspend fun refreshStatic() {
        val old = hats.value.associateBy { it.code }
        loadStatic(true)
        // only new or changed lines get their route fetched again
        val changed = hats.value.filter { h -> old[h.code]?.let { it.name != h.name || it.km != h.km || it.minutes != h.minutes } ?: true }.take(150)
        if (changed.isNotEmpty()) refetch(changed.map { it.code })
    }

    /** Polite background download of every line's route (3 parallel, small pause) so stop→lines works offline. */
    private val prefetchLock = kotlinx.coroutines.sync.Mutex()
    /** Downloads the routes that are missing on disk. */
    /** Waits for a download already under way, so an update in the service does not end while routes are still missing. */
    suspend fun fillRoutes(report: (Int, Int) -> Unit = { _, _ -> }) = coroutineScope {
        val watch = launch { routeProgress.collect { report(it.first, it.second) } }
        prefetchLock.lock(); try { prefetchRoutes0() } finally { prefetchLock.unlock(); watch.cancel() }
    }
    private suspend fun prefetchRoutes() {
        if (!prefetchLock.tryLock()) return
        try { prefetchRoutes0() } finally { prefetchLock.unlock() }
    }
    private suspend fun prefetchRoutes0() {
        val onDisk = routeDisk.list().toSet()
        val todo = hats.value.filter { fname(it.code) !in onDisk }
        val total = hats.value.size
        routeProgress.value = (total - todo.size) to total
        if (todo.isEmpty()) return
        val sem = Semaphore(3)
        var done = total - todo.size
        coroutineScope {
            todo.map { h ->
                launch {
                    sem.withPermit {
                        if (route(h.code) != null) { done++; routeProgress.value = done to total }
                        delay(120)
                        if (done % 40 == 0) { stopLinesVersion.value++; if (done % 200 == 0) saveStopLines() }
                    }
                }
            }
        }
        stopLinesVersion.value++; saveStopLines(); countRoutes()
    }

    // ---------- timetable ----------
    /** Date of the timetable copy bundled in the APK (assets/plans.zip). */
    private const val BUNDLED_PLANS = 1796688000000L // 2026-12-08
    private val planSaved = ConcurrentHashMap<String, Long>()
    /** Date of the stored copy when the timetable of [hat] did not come from the service just now, else null. */
    fun timetableSavedAt(hat: String): Long? = planSaved[hat]

    /** Service → stored copy → copy bundled in the app: departure times stay visible while İETT is down. */
    suspend fun timetable(hat: String): List<Departure> = withContext(Dispatchers.IO) {
        val name = "plan_" + fname(hat)
        planSaved.remove(hat)
        val json = disk.read(name, 24L * 3600 * 1000)
            ?: fetchPlan(hat)
            ?: disk.readAny(name)?.also { planSaved[hat] = disk.file(name).lastModified() }
            ?: bundledPlan(hat)?.also { planSaved[hat] = BUNDLED_PLANS }
            ?: return@withContext emptyList()
        runCatching { parsePlan(json) }.getOrElse { disk.delete(name); emptyList() }
    }

    private fun fetchPlan(hat: String): String? {
        // Primary: iett.istanbul scheduled departure table (0.12s, fresher than static GTFS, independent of Layer7 SOAP).
        fetchPlanWeb(hat)?.let { json ->
            disk.write("plan_" + fname(hat), json)
            return json
        }
        // Fallback: official SOAP service (skipped instantly when circuit breaker is open).
        return runCatching {
            Http.soap(PLAN, "GetPlanlananSeferSaati_json", mapOf("HatKodu" to hat), 12_000, retries = 1)
                .takeIf { Http.looksJson(it) }?.also { disk.write("plan_" + fname(hat), it) }
        }.getOrNull()
    }

    private fun fetchPlanWeb(hat: String): String? = runCatching {
        val code = hat.trim().uppercase(java.util.Locale.ROOT)
        val html = Http.postForm(
            "https://iett.istanbul/tr/RouteStation/GetScheduledDepartureTimes",
            mapOf("rstart" to "", "rend" to "", "timeschule" to "", "freq" to "", "lngid" to "1", "hCode" to code),
            timeoutMs = 10_000,
            headers = mapOf("X-Requested-With" to "XMLHttpRequest")
        )
        parsePlanWebHtml(code, html).takeIf { Http.looksJson(it) }
    }.getOrNull()

    private fun parsePlanWebHtml(hat: String, html: String): String {
        val tableRe = Regex("""<table[^>]*class="[^"]*line-table[^"]*"[^>]*>(.*?)</table>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val trRe = Regex("""<tr[^>]*>(.*?)</tr>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tdRe = Regex("""<td[^>]*>(.*?)</td>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tagRe = Regex("""<[^>]+>""")
        val timeRe = Regex("""\b(\d{1,2})[:.](\d{2})\b""")
        val dayTypes = arrayOf("I", "C", "P")
        val out = org.json.JSONArray()
        tableRe.findAll(html).take(2).forEachIndexed { tableIdx, tableMatch ->
            val yon = if (tableIdx == 0) "G" else "D"
            val guz = "${hat}_${yon}_D0"
            trRe.findAll(tableMatch.groupValues[1]).forEach { trMatch ->
                val tds = tdRe.findAll(trMatch.groupValues[1]).toList()
                if (tds.size < 3) return@forEach
                for (i in 0 until 3) {
                    val cell = Http.unescHtml(tagRe.replace(tds[i].groupValues[1], "")).trim()
                    val tm = timeRe.find(cell) ?: continue
                    val hh = tm.groupValues[1].padStart(2, '0')
                    val mm = tm.groupValues[2]
                    val extra = cell.replace(tm.value, "").trim()
                    out.put(org.json.JSONObject().apply {
                        put("SGUZERAH", guz)
                        put("SYON", yon)
                        put("SGUNTIPI", dayTypes[i])
                        put("DT", "$hh:$mm")
                        put("GUZERGAH_ISARETI", extra)
                        put("SSERVISTIPI", "")
                    })
                }
            }
        }
        return if (out.length() > 0) out.toString() else ""
    }

    private fun bundledPlan(hat: String): String? = runCatching {
        val want = hat.replace('/', '_') + ".json"
        appCtx.assets.open("plans.zip").use { raw -> java.util.zip.ZipInputStream(raw.buffered(1 shl 16)).use { z ->
            while (true) { val e = z.nextEntry ?: return null; if (e.name == want) return z.readBytes().decodeToString() }
            @Suppress("UNREACHABLE_CODE") null
        } }
    }.getOrNull()

    private fun parsePlan(json: String): List<Departure> {
        val a = JSONArray(json)
        return List(a.length()) { a.getJSONObject(it).let { o -> Departure(o.optString("SGUZERAH"), o.optString("SYON"), o.optString("SGUNTIPI"), o.optString("DT"), o.optString("GUZERGAH_ISARETI").trim().takeIf { it != "null" }.orEmpty(), o.optString("SSERVISTIPI").trim()) } }
    }

    /** Keeps the timetables of the user's own lines current, so they are fresh when the service is down. */
    suspend fun refreshPlans() = withContext(Dispatchers.IO) {
        val mine = favLines.value + recents.value.filter { it.startsWith("L:") }.map { it.removePrefix("L:") }
        for (h in mine) { if (disk.age("plan_" + fname(h)) > WEEK) fetchPlan(h); delay(150) }
    }

    /** Next planned departures of one line direction at a stop. [origin]: the line starts here, so the times are exact. */
    data class Board(val hat: String, val dest: String, val origin: Boolean, val times: List<Int>)

    /** Minutes from now until [minute], also across midnight. */
    fun minutesUntil(minute: Int, now: Int = nowMinutes()) = Math.floorMod(minute - now, 1440)

    suspend fun departureBoard(hat: String, stopCode: Int, count: Int = 3): List<Board> {
        val r = route(hat) ?: return emptyList()
        val perKm = hat(hat)?.minPerKm ?: 3.6
        val now = nowMinutes(); val day = dayType()
        var plan: List<Departure>? = null
        return r.dirs.mapNotNull { (dir, list) ->
            val at = list.indexOfFirst { it.code == stopCode }; if (at < 0 || at == list.size - 1) return@mapNotNull null
            var m = 0.0; for (i in 0 until at) m += metres(list[i].lat, list[i].lon, list[i + 1].lat, list[i + 1].lon)
            val offset = Math.round(m / 1000.0 * perKm).toInt()
            val rows = (plan ?: timetable(hat).also { plan = it }).filter { it.yon == dir && it.gunTipi == day }
            // lines such as 34 have no main-route rows at all: every variant is used then
            val times = rows.filter { it.guzergah.endsWith("_D0") }.ifEmpty { rows }.mapNotNull { d ->
                val p = d.time.split(':'); val h = p.getOrNull(0)?.toIntOrNull(); val min = p.getOrNull(1)?.toIntOrNull()
                if (h == null || min == null) null else (h * 60 + min + offset) % 1440
            }.distinct().filter { minutesUntil(it, now) <= 180 }.sortedBy { minutesUntil(it, now) }.take(count)
            if (times.isEmpty()) null else Board(hat, list.last().name, at == 0, times)
        }
    }

    /** True when a direction of the line begins at this stop. */
    suspend fun startsAt(hat: String, stopCode: Int): Boolean = route(hat)?.dirs?.values?.any { it.firstOrNull()?.code == stopCode } == true

    /** I = iş günü, C = cumartesi, P = pazar */
    fun dayType(): String = when (Calendar.getInstance(IST).get(Calendar.DAY_OF_WEEK)) { Calendar.SATURDAY -> "C"; Calendar.SUNDAY -> "P"; else -> "I" }
    fun nowMinutes(): Int = Calendar.getInstance(IST).let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

    // ---------- announcements (no stated limit → cache 5 min) ----------
    private var annAt = 0L; private var annCache: List<Announcement> = emptyList()
    suspend fun announcements(force: Boolean = false): List<Announcement> = withContext(Dispatchers.IO) {
        if (!force && System.currentTimeMillis() - annAt < Net.ttl(300_000)) return@withContext annCache
        fun parse(json: String) = JSONArray(json).let { a -> List(a.length()) { a.getJSONObject(it).let { o -> Announcement(o.optString("HATKODU"), o.optString("HAT").trim(), o.optString("GUNCELLEME_SAATI").removePrefix("Kayit Saati:").trim(), o.optString("MESAJ").trim(), o.optString("TIP").trim()) } } }
        // Primary: official İETT SOAP announcements (original behavior).
        runCatching {
            val json = Http.soap(DUY, "GetDuyurular_json")
            annCache = parse(json); disk.write("duyuru.json", json)
            annAt = System.currentTimeMillis()
        }.onFailure {
            // Fallback 1 (live): iett.istanbul announcements + full /Announcement/Detail/{id} body text.
            val web = runCatching { fetchAnnouncementsWeb() }.getOrDefault(emptyList())
            if (web.isNotEmpty()) {
                annCache = web
                annAt = System.currentTimeMillis()
            } else if (annCache.isEmpty()) {
                // Fallback 2 (offline): cached SOAP announcements from disk (if < 12h old).
                runCatching { disk.readAny("duyuru.json")?.takeIf { disk.age("duyuru.json") < 12L * 3600_000 }?.let { annCache = parse(it) } }.let {}
            }
        }
        annCache
    }

    /** Cleans missing spaces around commas and Turkish conjunctions (e.g. "36D,144A" / "ve144H"). */
    private fun fixWebSpacing(s: String): String = s
        .replace(Regex(""",(?=[^\s0-9.,])"""), ", ")
        .replace(Regex(""",(?=[0-9])"""), ", ")
        .replace(Regex("""\b(ve)(?=[0-9])""", RegexOption.IGNORE_CASE), "$1 ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    /** On-demand full text of an iett.istanbul announcement detail page (/Announcement/Detail/{id}). */
    suspend fun announcementDetailWeb(detailId: String): String = withContext(Dispatchers.IO) {
        fetchAnnouncementDetailWeb("/Announcement/Detail/$detailId")
    }

    private fun fetchAnnouncementDetailWeb(detailPath: String): String = runCatching {
        val url = if (detailPath.startsWith("http")) detailPath else "https://iett.istanbul$detailPath"
        val html = Http.getText(
            url,
            timeoutMs = 6_000,
            headers = mapOf("Accept" to "text/html, */*; q=0.8")
        )
        val noNoise = html
            .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), " ")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), " ")
        val scoped = Regex("""<div[^>]*class="[^"]*(?:detail-content|announcement-detail|news-detail|content-body|detail-text|article-body)[^"]*"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(noNoise)?.groupValues?.get(1)
            ?: Regex("""<article[^>]*>(.*?)</article>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(noNoise)?.groupValues?.get(1)
            ?: Regex("""<main[^>]*>(.*?)</main>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(noNoise)?.groupValues?.get(1)
            ?: noNoise
        val tagRe = Regex("""<[^>]+>""")
        val skipNoise = listOf("çerez", "cookie", "sosyal medya", "iett genel müdürlüğü", "tüm hakları saklıdır", "gizlilik", "aydınlatma metni")
        val paras = Regex("""<p[^>]*>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(scoped)
            .map { fixWebSpacing(Http.unescHtml(tagRe.replace(it.groupValues[1], " "))) }
            .filter { p -> p.length >= 20 && skipNoise.none { n -> p.lowercase(java.util.Locale.forLanguageTag("tr")).contains(n) } }
            .distinct()
            .take(5)
            .toList()
        paras.joinToString("\n").take(600)
    }.getOrDefault("")

    private fun fetchAnnouncementsWeb(): List<Announcement> {
        val html = Http.getText(
            "https://iett.istanbul/tr/Announcement/GetAnnouncementForHomepage?langid=1",
            timeoutMs = 8_000,
            headers = mapOf("Accept" to "text/html, */*; q=0.8", "X-Requested-With" to "XMLHttpRequest")
        )
        val itemRe = Regex("""<a[^>]*class="[^"]*announcementitem[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val itemReAlt = Regex("""<a[^>]*href="([^"]+)"[^>]*class="[^"]*announcementitem[^"]*"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val spanRe = Regex("""<span[^>]*>(.*?)</span>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val smallRe = Regex("""<small[^>]*>(.*?)</small>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tagRe = Regex("""<[^>]+>""")
        val lineCodeRe = Regex("""\b([0-9]{1,3}[A-Z]{0,3}|[A-Z]{1,3}[0-9]{1,3}[A-Z]?)\b""")
        val known = hats.value.map { it.code }.toHashSet()
        val matches = (itemRe.findAll(html) + itemReAlt.findAll(html))
            .distinctBy { it.groupValues[1] }
            .take(10)
            .toList()
        val out = ArrayList<Announcement>()
        for (m in matches) {
            val href = Http.unescHtml(m.groupValues[1]).trim()
            val inner = m.groupValues[2]
            // Decode HTML numeric/named entities BEFORE extracting line codes (avoids matching &#246; -> "246").
            val title = spanRe.find(inner)?.groupValues?.get(1)?.let { fixWebSpacing(Http.unescHtml(tagRe.replace(it, ""))) }.orEmpty()
            if (title.isBlank()) continue
            val relTime = smallRe.find(inner)?.groupValues?.get(1)?.let { fixWebSpacing(Http.unescHtml(tagRe.replace(it, ""))) }.orEmpty()
            val detailId = Regex("""/Announcement/Detail/(\d+)""").find(href)?.groupValues?.get(1)
            val body = if (href.contains("/Announcement/Detail/")) fetchAnnouncementDetailWeb(href) else ""
            val msg = when {
                body.isNotBlank() && !body.startsWith(title) -> "$title\n$body"
                body.isNotBlank() -> body
                else -> title
            }
            val meta = if (!detailId.isNullOrBlank()) "$relTime · #$detailId" else relTime
            val codes = lineCodeRe.findAll(title.take(40))
                .map { it.value }
                .filter { known.isEmpty() || it in known }
                .distinct()
                .toList()
            if (codes.isEmpty()) {
                out += Announcement("", "İETT", meta, msg)
            } else {
                for (c in codes) out += Announcement(c, c, meta, msg)
            }
        }
        return out
    }

    // ---------- live positions (quota-limited: 100 / hour) ----------
    // Everything is manual: a call only happens when the user opens/refreshes something AND the cached copy is older than maxAge.
    private val lineCache = ConcurrentHashMap<String, Pair<Long, List<Vehicle>>>()
    private var fleetCache: Pair<Long, List<Vehicle>>? = null
    const val LINE_TTL = 45_000L // opening a screen re-uses data younger than this
    const val REFRESH_MIN = 15_000L // refresh button never spends a call for data younger than this
    const val FLEET_TTL = 60_000L

    fun liveCached(hat: String): LiveResult? = lineCache[hat]?.let { LiveResult(it.second, System.currentTimeMillis() - it.first, false) }

    suspend fun live(hat: String, maxAgeMs: Long = LINE_TTL): LiveResult = withContext(Dispatchers.IO) {
        val c = lineCache[hat]
        val now = System.currentTimeMillis()
        if (c != null && now - c.first < maxAgeMs) return@withContext LiveResult(c.second, now - c.first, false)
        if (!limiter.tryAcquire()) return@withContext LiveResult(c?.second ?: emptyList(), c?.let { now - it.first } ?: -1, true)
        quota.value = limiter.used()
        fun call() = parseVehicles(Http.soap(FILO, "GetHatOtoKonum_json", mapOf("HatKodu" to hat), 12_000, retries = 0), hat)
        try {
            val v = try { call() } catch (e: Http.Status) {
                // a short server error: one more try, counted against the quota like any other call
                if (e.code < 500 || e.isPolicyFault || !limiter.tryAcquire()) throw e
                delay(900); quota.value = limiter.used(); call()
            }
            lineCache[hat] = System.currentTimeMillis() to v
            LiveResult(v, 0, false)
        } catch (e: Exception) { LiveResult(c?.second ?: emptyList(), c?.let { now - it.first } ?: -1, false, reason(e)) }
    }

    suspend fun fleet(maxAgeMs: Long = FLEET_TTL): LiveResult = withContext(Dispatchers.IO) {
        val c = fleetCache; val now = System.currentTimeMillis()
        if (c != null && now - c.first < maxAgeMs) return@withContext LiveResult(c.second, now - c.first, false)
        if (!limiter.tryAcquire()) return@withContext LiveResult(c?.second ?: emptyList(), c?.let { now - it.first } ?: -1, true)
        quota.value = limiter.used()
        try {
            val v = parseVehicles(Http.soap(FILO, "GetFiloAracKonum_json", timeoutMs = 60_000, retries = 0), null)
            fleetCache = System.currentTimeMillis() to v
            LiveResult(v, 0, false)
        } catch (e: Exception) { LiveResult(c?.second ?: emptyList(), c?.let { now - it.first } ?: -1, false, reason(e)) }
    }

    /** Short cause of a failed call, shown after "live data unavailable". */
    private fun reason(e: Exception): String = when (e) {
        is Http.Status -> if (e.isPolicyFault) "İBB geçidi hatası (Policy Falsified)"
            else if (e.code == 503 && e.detail.isNotBlank()) "İBB servisi geçici kapalı"
            else "HTTP ${e.code}"
        is java.net.SocketTimeoutException -> S(com.mmetem55.vardimi.R.string.err_timeout)
        is org.json.JSONException -> S(com.mmetem55.vardimi.R.string.err_bad_reply)
        else -> S(com.mmetem55.vardimi.R.string.err_offline)
    }

    // ---------- iett.istanbul real-time line status fallback (0.13s JSON) ----------
    private val lineStatusCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()
    /** Structured list of active line codes passing a stop via iett.istanbul (0.13s JSON, independent of Layer7 SOAP). */
    suspend fun routesAtStopWeb(stopCode: Int, maxAgeMs: Long = 300_000L): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val raw = runCatching {
            Http.getText(
                "https://iett.istanbul/tr/RouteStationAgent/GetRouteByStation?dcode=$stopCode&langid=1&debug=1",
                timeoutMs = 8_000,
                headers = mapOf("X-Requested-With" to "XMLHttpRequest")
            )
        }.getOrNull() ?: return@withContext emptyList()
        runCatching {
            val arr = org.json.JSONObject(raw).optJSONArray("filtreli") ?: return@withContext emptyList()
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                o.optString("HatKodu").trim() to o.optString("HatAdi").trim()
            }.filter { it.first.isNotEmpty() }.distinctBy { it.first }
        }.getOrDefault(emptyList())
    }

    /** Real-time delay/status messages from iett.istanbul (independent of the Layer7 SOAP gateway). */
    suspend fun lineStatus(hat: String, maxAgeMs: Long = 120_000L): List<String> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        lineStatusCache[hat]?.let { (at, list) -> if (now - at < maxAgeMs) return@withContext list }
        runCatching {
            val enc = java.net.URLEncoder.encode(hat.trim().uppercase(java.util.Locale.ROOT), "UTF-8")
            val raw = Http.getText(
                "https://iett.istanbul/tr/RouteStation/GetLineStatus?rcode=$enc",
                timeoutMs = 8_000,
                headers = mapOf("X-Requested-With" to "XMLHttpRequest")
            )
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it).trim() }.filter { it.isNotEmpty() }
                .also { lineStatusCache[hat] = now to it }
        }.getOrElse { lineStatusCache[hat]?.second ?: emptyList() }
    }

    fun quotaRefresh() { quota.value = limiter.used() }

    private fun pick(o: Map<String, Any?>, vararg keys: String): String? {
        for (k in keys) o.entries.firstOrNull { it.key.contains(k) }?.value?.let { if (it.toString() != "null" && it.toString().isNotBlank()) return it.toString() }
        return null
    }

    // door -> last sample; speed and heading are derived from consecutive samples (the API sends neither)
    private class Track(val lat: Double, val lon: Double, val ts: Long, val speed: Double, val heading: Double)
    private val tracks = ConcurrentHashMap<String, Track>()

    private fun metres(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val x = Math.toRadians(lo2 - lo1) * Math.cos(Math.toRadians((la1 + la2) / 2)); val y = Math.toRadians(la2 - la1)
        return Math.sqrt(x * x + y * y) * 6371000.0
    }

    private fun parseTs(t: String): Long {
        val c = Calendar.getInstance(IST)
        val m = TS_RX.find(t)
        if (m != null) { val g = m.groupValues.drop(1).map { it.toInt() }; c.set(g[0], g[1] - 1, g[2], g[3], g[4], g[5]); c.set(Calendar.MILLISECOND, 0); return c.timeInMillis }
        val p = t.takeLast(8).split(':'); if (p.size < 3) return System.currentTimeMillis()
        c.set(Calendar.HOUR_OF_DAY, p[0].toIntOrNull() ?: 0); c.set(Calendar.MINUTE, p[1].toIntOrNull() ?: 0); c.set(Calendar.SECOND, p[2].toIntOrNull() ?: 0); c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis - System.currentTimeMillis() > 5 * 60_000) c.add(Calendar.DAY_OF_YEAR, -1)
        return c.timeInMillis
    }

    private fun parseVehicles(json: String, hat: String?): List<Vehicle> {
        if (json.isBlank()) return emptyList()
        val native = runCatching { Native.parseVehicles(json, hat.orEmpty(), System.currentTimeMillis()) }.getOrNull()
        if (native != null) {
            if (native.isEmpty()) return emptyList()
            val recs = native.split('')
            val out = ArrayList<Vehicle>(recs.size)
            for (r in recs) {
                val f = r.split('')
                if (f.size < 14) continue
                val lat = f[1].toDoubleOrNull() ?: continue
                val lon = f[2].toDoubleOrNull() ?: continue
                out += Vehicle(
                    f[0], lat, lon, f[3].toDoubleOrNull() ?: -1.0, f[4],
                    f[5].ifEmpty { null }, f[6].ifEmpty { null }, f[7].toIntOrNull(),
                    f[8].ifEmpty { null }, f[9].ifEmpty { null }, f[10].ifEmpty { null },
                    f[11].toDoubleOrNull() ?: 0.0, f[12].toLongOrNull() ?: System.currentTimeMillis(),
                    f[13].ifEmpty { null },
                )
            }
            return out
        }
        val a = JSONArray(json); val out = ArrayList<Vehicle>(a.length())
        val now = System.currentTimeMillis()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i); val m = HashMap<String, Any?>()
            o.keys().forEach { k -> m[k.lowercase()] = o.opt(k) }
            val lon = pick(m, "boylam", "xkoor", "lon")?.toDoubleOrNull() ?: continue
            val lat = pick(m, "enlem", "ykoor", "lat")?.toDoubleOrNull() ?: continue
            val timeStr = pick(m, "son_konum", "saat", "zaman") ?: ""
            val ts = parseTs(timeStr)
            if (hat == null && now - ts > 15 * 60_000) continue // whole-fleet snapshot contains parked/offline buses
            val door = pick(m, "kapino", "kapi") ?: "?"
            val guz = pick(m, "guzergah")
            val yonRaw = pick(m, "yon")
            val yon = yonRaw?.takeIf { it.length == 1 } ?: guz?.split('_')?.getOrNull(1)?.takeIf { it.length == 1 }
            val prev = tracks[door]
            var speed = prev?.speed ?: -1.0; var heading = prev?.heading ?: 0.0
            if (prev != null && ts > prev.ts) {
                val dt = (ts - prev.ts) / 1000.0; val d = metres(prev.lat, prev.lon, lat, lon)
                if (dt in 4.0..300.0) {
                    val inst = (d / dt * 3.6).coerceAtMost(90.0)
                    speed = if (prev.speed < 0) inst else prev.speed * 0.4 + inst * 0.6
                    if (d > 12) heading = (Math.toDegrees(Math.atan2(Math.toRadians(lon - prev.lon) * Math.cos(Math.toRadians(lat)), Math.toRadians(lat - prev.lat))) + 360) % 360
                }
                tracks[door] = Track(lat, lon, ts, speed, heading)
            } else if (prev == null) tracks[door] = Track(lat, lon, ts, -1.0, 0.0)
            val hh = Calendar.getInstance(IST).apply { timeInMillis = ts }
            out += Vehicle(
                door, lat, lon, speed, "%02d:%02d".format(hh.get(Calendar.HOUR_OF_DAY), hh.get(Calendar.MINUTE)),
                pick(m, "hatkodu", "hat_kodu") ?: hat, yon, pick(m, "yakindurak", "enyakin")?.filter { it.isDigit() }?.toIntOrNull(),
                pick(m, "plaka"), pick(m, "operator"), yonRaw?.takeIf { it.length > 1 }, heading, ts, guz,
            )
        }
        return out
    }

    private fun stale(t: String, nowMin: Int): Boolean {
        val p = t.takeLast(8).split(':'); val h = p.getOrNull(0)?.toIntOrNull() ?: return false; val mm = p.getOrNull(1)?.toIntOrNull() ?: return false
        val d = ((nowMin - (h * 60 + mm)) % 1440 + 1440) % 1440
        return d > 15
    }

    // ---------- ETA ----------
    /** Minutes for each live vehicle of [hat] to reach [stopCode], along the official stop sequence (native C++). */
    suspend fun etas(hat: String, stopCode: Int, vs: List<Vehicle>): List<Eta> {
        val route = route(hat) ?: return emptyList()
        val perKm = hat(hat)?.minPerKm ?: 3.6
        val sp = Traffic.speeds()
        val res = ArrayList<Eta>(); val out = DoubleArray(4)
        for (v in vs) {
            var best: Eta? = null
            val dirs = v.yon?.let { y -> route.dirs.keys.filter { it == y } }?.takeIf { it.isNotEmpty() } ?: route.dirs.keys.toList()
            for (d in dirs) {
                val list = route.dirs[d] ?: continue
                val ti = list.indexOfFirst { it.code == stopCode }; if (ti < 0) continue
                val hint = v.nearestStop?.let { c -> list.indexOfFirst { it.code == c } } ?: -1
                if (Native.etaTraffic(route.lat[d]!!, route.lon[d]!!, ti, v.lat, v.lon, hint, sp, perKm, out) != 0) continue
                val traffic = out[3] > 0.4
                val tMin = if (traffic) out[2] else out[1]
                val e = Eta(v, Math.ceil(tMin).toInt().coerceAtLeast(0), Math.round(out[1]).toInt(), if (traffic) Math.round(out[2] - out[1]).toInt() else 0, out[0].toInt(), traffic)
                if (best == null || e.meters < best.meters) best = e
            }
            best?.let { res += it }
        }
        return res.sortedBy { it.minutes }
    }

    /** Leg+fraction of [v] along [dir] of [route] (see Native.locateOnRoute), or null if the direction does not exist. */
    fun place(route: Route, dir: String, v: Vehicle): Double? {
        val la = route.lat[dir] ?: return null; val lo = route.lon[dir] ?: return null
        val hint = v.nearestStop?.let { c -> route.dirs[dir]?.indexOfFirst { it.code == c } } ?: -1
        return Native.locateOnRoute(la, lo, v.lat, v.lon, hint).takeIf { it >= 0 }
    }

    // ---------- additional İETT services (accidents, rough roads, line status, usage, archive, fuel) ----------
    private var accCache: Pair<Long, List<BusAccident>>? = null
    private var roughCache: Pair<Long, List<RoughRoad>>? = null
    private var topCache: Pair<Long, List<TopLineUsage>>? = null
    private var fuelCache: Pair<Long, FuelTotal>? = null
    private val lineInfoCache = ConcurrentHashMap<String, Pair<Long, LineServiceInfo>>()

    private val DOTNET_DATE_RX = Regex("""/Date\((-?\d+)([+-]\d{4})?\)/""")
    private const val NINETY_DAYS_MS = 90L * 24 * 3600 * 1000L

    /** Parse ASP.NET /Date(ms)/, epoch seconds/ms, or ISO date strings into readable Turkish text and epoch ms. */
    fun parseDotNetDateMs(raw: String?): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty() || s.equals("null", ignoreCase = true)) return null
        DOTNET_DATE_RX.find(s)?.let { m ->
            val v = m.groupValues[1].toLongOrNull() ?: return null
            return if (kotlin.math.abs(v) < 10_000_000_000L) v * 1000L else v
        }
        s.toLongOrNull()?.let { v ->
            return if (kotlin.math.abs(v) < 10_000_000_000L) v * 1000L else v
        }
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "dd.MM.yyyy HH:mm:ss",
            "dd.MM.yyyy HH:mm",
            "dd.MM.yyyy",
        )
        val clean = s.substringBefore('.').substringBefore('Z').substringBefore('+')
        for (p in patterns) {
            val d = runCatching {
                SimpleDateFormat(p, Locale.US).apply { timeZone = IST; isLenient = false }.parse(clean)
            }.getOrNull()
            if (d != null) return d.time
        }
        return null
    }

    fun formatIettDate(raw: String?, withTime: Boolean = true): String {
        val ms = parseDotNetDateMs(raw) ?: return raw?.trim()?.takeUnless { it.equals("null", true) || it.startsWith("/Date") }.orEmpty()
        val pat = if (withTime) "dd.MM.yyyy HH:mm" else "dd MMMM yyyy"
        return SimpleDateFormat(pat, Locale.forLanguageTag("tr-TR")).apply { timeZone = IST }.format(java.util.Date(ms))
    }

    fun isRecentEnough(raw: String?, maxAgeMs: Long = NINETY_DAYS_MS): Boolean {
        val ms = parseDotNetDateMs(raw) ?: return true
        return System.currentTimeMillis() - ms <= maxAgeMs
    }

    private fun fmtDate(daysOffset: Int, pattern: String): String = Calendar.getInstance(IST).apply {
        add(Calendar.DAY_OF_MONTH, daysOffset)
    }.let { SimpleDateFormat(pattern, Locale.US).apply { timeZone = IST }.format(it.time) }

    /** GetKazaLokasyon_json (Tarih: yyyy-MM-dd). Defaults to today (IST). */
    suspend fun accidents(dateYmd: String = fmtDate(0, "yyyy-MM-dd"), force: Boolean = false): List<BusAccident> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) accCache?.let { (at, list) -> if (now - at < 15 * 60_000L) return@withContext list }
        runCatching {
            val raw = (if (!force) disk.read("iett_acc_$dateYmd", 15 * 60_000L) else null) ?: Http.soap(FILO, "GetKazaLokasyon_json", mapOf("Tarih" to dateYmd), timeoutMs = 15_000, retries = 0).also { if (it.isNotBlank()) disk.write("iett_acc_$dateYmd", it) }
            val arr = JSONArray(raw)
            List<BusAccident?>(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val rawTime = if (o.isNull("DTOLAYBASLANGICZAMANI")) "" else o.optString("DTOLAYBASLANGICZAMANI")
                val la = if (o.isNull("NENLEM")) 0.0 else (o.optString("NENLEM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NENLEM", 0.0))
                val lo = if (o.isNull("NBOYLAM")) 0.0 else (o.optString("NBOYLAM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NBOYLAM", 0.0))
                val tur = if (o.isNull("Tur")) "" else o.optString("Tur").trim().takeUnless { it.equals("null", true) }.orEmpty()
                if (rawTime.isBlank() && tur.isBlank() && !(la in 40.75..41.65 && lo in 27.95..29.95)) return@List null
                val fmtTime = if (isRecentEnough(rawTime)) formatIettDate(rawTime, withTime = true) else ""
                if (rawTime.isNotBlank() && fmtTime.isBlank()) return@List null
                BusAccident(
                    time = fmtTime,
                    lat = la,
                    lon = lo,
                    type = tur.ifBlank { "Otobüs Kazası" }
                )
            }.filterNotNull().also { accCache = now to it }
        }.getOrElse { accCache?.second ?: emptyList() }
    }

    /** GetBozukSatih_json: driver-reported rough road messages. */
    suspend fun roughRoads(force: Boolean = false): List<RoughRoad> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) roughCache?.let { (at, list) -> if (now - at < 30 * 60_000L) return@withContext list }
        runCatching {
            val raw = (if (!force) disk.read("iett_rough", 30 * 60_000L) else null) ?: Http.soap(FILO, "GetBozukSatih_json", emptyMap(), timeoutMs = 15_000, retries = 0).also { if (it.isNotBlank()) disk.write("iett_rough", it) }
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                RoughRoad(
                    id = o.optInt("NMESAJID"),
                    door = o.optString("SKAPINUMARA").ifBlank { o.optString("SKAPINUMARASI") }.trim(),
                    message = o.optString("SMESAJMETNI").trim().takeUnless { it.equals("null", true) }.orEmpty(),
                    time = if (isRecentEnough(o.optString("DTKAYITZAMANI"))) formatIettDate(o.optString("DTKAYITZAMANI"), withTime = true) else "",
                    lat = o.optString("NENLEM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NENLEM", 0.0),
                    lon = o.optString("NBOYLAM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NBOYLAM", 0.0),
                )
            }.filter { it.message.isNotBlank() && it.time.isNotBlank() }.also { roughCache = now to it }
        }.getOrElse { roughCache?.second ?: emptyList() }
    }

    /** HatServisi_GYY (XML): active/inactive service status for a line. */
    suspend fun lineServiceInfo(hat: String, force: Boolean = false): LineServiceInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) lineInfoCache[hat]?.let { (at, info) -> if (now - at < 6 * 3600_000L) return@withContext info }
        runCatching {
            val xml = disk.read("hat_srv_${fname(hat)}", 6 * 3600_000L) ?: Http.soap(IBB, "HatServisi_GYY", mapOf("hat_kodu" to hat), timeoutMs = 12_000, retries = 0).also { if (it.isNotBlank()) disk.write("hat_srv_${fname(hat)}", it) }
            fun tag(name: String) = Regex("<" + name + ">(.*?)</" + name + ">", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.let { Http.unescHtml(it).trim() }.orEmpty()
            val code = tag("HAT_KODU")
            if (code.isBlank()) return@withContext null
            LineServiceInfo(code, tag("HAT_ADI"), tag("TAM_HAT_ADI"), tag("HAT_DURUMU"))
                .also { lineInfoCache[hat] = now to it }
        }.getOrElse { lineInfoCache[hat]?.second }
    }

    /** GetIettYolculukHat_json (Tarih: yyyy-MM-dd): top 50 busiest lines for a date. */
    suspend fun topLines(dateYmd: String = fmtDate(-1, "yyyy-MM-dd"), force: Boolean = false): List<TopLineUsage> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) topCache?.let { (at, list) -> if (now - at < 6 * 3600_000L) return@withContext list }
        runCatching {
            val raw = (if (!force) disk.read("iett_top_$dateYmd", 6 * 3600_000L) else null) ?: Http.soap(IBB360, "GetIettYolculukHat_json", mapOf("Tarih" to dateYmd), timeoutMs = 20_000, retries = 0).also { if (it.isNotBlank()) disk.write("iett_top_$dateYmd", it) }
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val hatCode = if (o.isNull("Hat")) "" else o.optString("Hat").trim()
                TopLineUsage(
                    date = formatIettDate(if (o.isNull("Gun")) "" else o.optString("Gun"), withTime = false),
                    hat = if (hatCode.equals("null", ignoreCase = true)) "" else hatCode,
                    trips = o.optInt("Yolculuk", o.optString("Yolculuk").toIntOrNull() ?: 0)
                )
            }.filter { it.hat.isNotBlank() && it.trips > 0 }
                .sortedByDescending { it.trips }
                .also { topCache = now to it }
        }.getOrElse { topCache?.second ?: emptyList() }
    }

    /** GetIettArsivGorev_json (Tarih: yyyyMMdd without dashes): historical duty archive. */
    suspend fun archiveTrips(dateCompact: String = fmtDate(-1, "yyyyMMdd")): List<ArchiveTrip> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = Http.soap(IBB360, "GetIettArsivGorev_json", mapOf("Tarih" to dateCompact), timeoutMs = 25_000, retries = 0)
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ArchiveTrip(
                    id = o.optString("NARSIVGOREVID"),
                    day = o.optString("NKAYITGUNU"),
                    hat = o.optString("SHATKODU"),
                    routeCode = o.optString("SGUZERGAHKODU"),
                    door = o.optString("SKAPINUMARA"),
                    start = o.optString("DTBASLAMAZAMANI"),
                    end = o.optString("DTBITISZAMANI"),
                    status = o.optString("SGOREVDURUM")
                )
            }
        }.getOrDefault(emptyList())
    }

    /** GetAkarYakitToplamLitre_json (Yil, Ay — 2019+): monthly total fleet fuel in liters. */
    suspend fun fuelTotal(year: Int? = null, month: Int? = null, force: Boolean = false): FuelTotal? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && year == null && month == null) fuelCache?.let { (at, f) -> if (now - at < 24 * 3600_000L) return@withContext f }
        val cal = Calendar.getInstance(IST).apply { add(Calendar.MONTH, -1) }
        val y = (year ?: cal.get(Calendar.YEAR)).coerceAtLeast(2019)
        val m = (month ?: (cal.get(Calendar.MONTH) + 1)).coerceIn(1, 12)
        runCatching {
            val raw = (if (!force) disk.read("iett_fuel_${y}_$m", 24 * 3600_000L) else null) ?: Http.soap(ARAC, "GetAkarYakitToplamLitre_json", mapOf("Yil" to y.toString(), "Ay" to m.toString()), timeoutMs = 15_000, retries = 0).also { if (it.isNotBlank()) disk.write("iett_fuel_${y}_$m", it) }
            val arr = JSONArray(raw)
            if (arr.length() == 0) return@withContext null
            val o = arr.getJSONObject(0)
            val liters = o.optString("ToplamAkarYakit").replace(',', '.').toDoubleOrNull()
                ?: o.optDouble("ToplamAkarYakit", 0.0)
            FuelTotal(o.optInt("Yil", y), o.optInt("Ay", m), liters)
                .also { if (year == null && month == null) fuelCache = now to it }
        }.getOrElse { fuelCache?.second }
    }
}
