package com.mmetem55.vardimi.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import com.mmetem55.vardimi.system.Integrity
import com.mmetem55.vardimi.system.S
import com.mmetem55.vardimi.ui.map.src
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the bundled data packs (route geometry, minibus timetables, traffic road segments) current without a new APK. */
object Updater {
    private const val CKAN = "https://data.ibb.gov.tr/api/3/action/package_show?id="
    private const val DAY = 24L * 3600_000
    // modification stamps of the data that is bundled in the APK
    private val BUNDLED = mapOf("shapes" to "2026-03-18T10:40:04.965979", "transit" to "2025-03-12T06:00:07.538249|2026-11-04T11:40:01.552618|f3")

    /** Two low-priority threads (database and data packs run side by side) that never compete with the UI for CPU. */
    private val bg = java.util.concurrent.Executors.newFixedThreadPool(2) { r -> Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() } }.asCoroutineDispatcher()
    /** The database (line list, stop list, routes) and the data packs (geometry, timetables, city data) update separately. */
    val dbRunning = MutableStateFlow(false)
    val dbStep = MutableStateFlow("")
    val running = MutableStateFlow(false)
    val step = MutableStateFlow("")
    /** 0..1 of the whole run, for the notification and the settings page. */
    val dbProgress = MutableStateFlow(0f)
    val progress = MutableStateFlow(0f)
    /** Inside one step: [part] 0..1 of the step [index] of [count]. */
    private class Span(val flow: MutableStateFlow<Float>, var index: Int = 0, var count: Int = 1) {
        fun set(part: Float) { flow.value = ((index + part.coerceIn(0f, 1f)) / count).coerceIn(0f, 1f) }
    }
    private val dbSpan = Span(dbProgress)
    private val packSpan = Span(progress)
    private val dbLock = Mutex()
    private val packLock = Mutex()
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("updates", Context.MODE_PRIVATE)
    fun lastCheck(ctx: Context) = prefs(ctx).getLong("check", 0L)
    fun updatedAt(ctx: Context, key: String) = prefs(ctx).getLong("${key}_at", 0L)

    /** Opportunistic start-up check: only on Wi-Fi / unmetered, at most weekly. */
    suspend fun maybeRun(ctx: Context) {
        if (Net.isSaver || System.currentTimeMillis() - lastCheck(ctx) <= 7 * DAY) return
        // in the service it survives leaving the app; if Android refuses a background start, run it here
        if (runCatching { com.mmetem55.vardimi.system.UpdateService.start(ctx.applicationContext, "auto") }.isFailure) runAll(ctx, false)
    }

    /** Weekly or on a data change: the database first, then the data packs. Returns true when nothing failed, so a job can ask to be retried. */
    suspend fun runAll(ctx: Context, force: Boolean): Boolean {
        val db = runDatabase(ctx, force)
        val packs = runPacks(ctx, force)
        val ok = db && packs
        if (ok) prefs(ctx).edit().putLong("check", System.currentTimeMillis()).apply()
        return ok
    }

    private suspend fun runSteps(ctx: Context, state: MutableStateFlow<String>, span: Span, steps: List<Pair<String, suspend () -> Unit>>): Boolean {
        var failed = false
        span.count = steps.size
        for ((i, step) in steps.withIndex()) {
            val (k, f) = step
            state.value = k; span.index = i; span.set(0f)
            val t0 = System.currentTimeMillis()
            try { f(); android.util.Log.i("VardiUpdate", "$k done in ${(System.currentTimeMillis() - t0) / 1000} s") } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { failed = true; android.util.Log.w("VardiUpdate", "$k failed: $e") }
        }
        span.index = steps.size; span.set(0f)
        return !failed
    }

    /** Database: line list, stop list and route files. Checked against size and SHA-256 records before and after. */
    suspend fun runDatabase(ctx: Context, force: Boolean): Boolean = withContext(bg) {
        if (!dbLock.tryLock()) return@withContext true
        dbRunning.value = true; dbProgress.value = 0f
        try {
            if (Net.isSaver && !force) return@withContext true
            val bad = Integrity.verifyDb(ctx, deep = force || System.currentTimeMillis() - Integrity.dbVerifiedAt(ctx) > 7 * DAY)
            val f = force || bad.isNotEmpty()
            val ok = runSteps(ctx, dbStep, dbSpan, listOf(
                "static" to { updateStamped(ctx, "static", 7, f) { Repo.refreshStatic() } },
                "routes" to { val report = { done: Int, total: Int -> dbSpan.set(if (total == 0) 1f else done / total.toFloat()) }; val n = Repo.refreshRoutes(bad.isNotEmpty(), report); Repo.fillRoutes(report); Repo.refreshPlans(); if (n > 0 || force) prefs(ctx).edit().putLong("routes_at", System.currentTimeMillis()).apply() }))
            Integrity.recordDb(ctx)
            ok
        } finally { dbStep.value = ""; dbRunning.value = false; dbLock.unlock() }
    }

    /** Data packs: route geometry, minibus timetables, traffic road segments, city data. */
    suspend fun runPacks(ctx: Context, force: Boolean): Boolean = withContext(bg) {
        if (!packLock.tryLock()) return@withContext true
        running.value = true; progress.value = 0f
        try {
            if (Net.isSaver && !force) return@withContext true
            Integrity.verify(ctx, deep = force || System.currentTimeMillis() - Integrity.verifiedAt(ctx) > 7 * DAY)
            runSteps(ctx, step, packSpan, listOf(
                "city" to { updateStamped(ctx, "city", 7, force) { Extra.refreshAll() } },
                "transit" to { updateMinibus(ctx, force) }, "segments" to { updateSegments(ctx, force) }, "shapes" to { updateShapes(ctx, force) }))
        } finally { step.value = ""; running.value = false; packLock.unlock() }
    }

    private class Pkg(val modified: String, val urls: Map<String, String>, val sizes: Map<String, Long>)
    private fun pkg(id: String): Pkg? = runCatching {
        val r = JSONObject(Http.get(CKAN + id)).getJSONObject("result"); val ra = r.getJSONArray("resources")
        Pkg(r.optString("metadata_modified"), (0 until ra.length()).associate { i -> ra.getJSONObject(i).getString("url").substringAfterLast('/') to ra.getJSONObject(i).getString("url") },
            (0 until ra.length()).associate { i -> ra.getJSONObject(i).getString("url") to ra.getJSONObject(i).optLong("size", 0L) })
    }.getOrNull()

    private suspend fun updateStamped(ctx: Context, key: String, days: Int, force: Boolean, block: suspend () -> Unit) {
        val p = prefs(ctx)
        // first run: the bundled copy counts as fresh, nothing is downloaded now
        val at = p.getLong("${key}_at", 0L)
        if (at == 0L) { p.edit().putLong("${key}_at", System.currentTimeMillis()).apply(); if (!force) return }
        else if (!force && System.currentTimeMillis() - at < days * DAY) return
        block(); p.edit().putLong("${key}_at", System.currentTimeMillis()).apply()
    }

    // ---------------------------------------------------------------- traffic road segments (no dataset stamp: refresh every 60 days)
    private suspend fun updateSegments(ctx: Context, force: Boolean) {
        val p = prefs(ctx)
        if (!force && System.currentTimeMillis() - p.getLong("segments_base", System.currentTimeMillis().also { p.edit().putLong("segments_base", it).apply() }) < 60 * DAY) return
        if (Traffic.refreshGeometry()) { Integrity.record(ctx, File(ctx.filesDir, "segments.bin")); p.edit().putLong("segments_at", System.currentTimeMillis()).putLong("segments_base", System.currentTimeMillis()).apply() }
    }

    // ---------------------------------------------------------------- route geometry (İETT Hat Güzergahları, streamed, ~245 MB on the wire)
    private suspend fun updateShapes(ctx: Context, force: Boolean) {
        val p = prefs(ctx); val pk = pkg("iett-hat-guzergahlari") ?: return
        val known = p.getString("shapes_mod", BUNDLED["shapes"])
        if (!force && pk.modified == known) return
        val url = pk.urls.entries.firstOrNull { it.key.endsWith(".geojson") }?.value ?: return
        val tmp = File(ctx.filesDir, "dl/shapes.geojson"); val out = File(ctx.filesDir, "shapes.bin")
        // the download survives an interruption (Range resume); the converted file replaces the old one only when it is complete
        if (!Http.fetchFile(url, tmp, pk.sizes[url] ?: 0L, 120_000) { got, total -> packSpan.set(0.9f * got / total) }) throw IOException("shapes download incomplete")
        try {
            val n = convertShapes(tmp, File(ctx.filesDir, "shapes.tmp"))
            if (n > 1000 && File(ctx.filesDir, "shapes.tmp").renameTo(out)) { Integrity.record(ctx, out); p.edit().putString("shapes_mod", pk.modified).putLong("shapes_at", System.currentTimeMillis()).apply(); Shapes.load(ctx) }
            else throw IOException("shapes conversion produced $n routes")
        } finally { tmp.delete(); File(ctx.filesDir, "shapes.tmp").delete() }
    }

    /** Douglas-Peucker on (lat,lon) pairs, tolerance in metres; returns which points to keep (iterative, no recursion). */
    private fun simplify(p: DoubleArray, n: Int, tol: Double): BooleanArray {
        val keep = BooleanArray(n); if (n == 0) return keep
        keep[0] = true; keep[n - 1] = true
        val kx = Math.cos(Math.toRadians(p[0])) * 111_000.0; val ky = 111_000.0
        val stack = IntArray(2 * 64 + 2 * n.coerceAtMost(1 shl 20)); var sp = 0
        stack[sp++] = 0; stack[sp++] = n - 1
        while (sp > 0) {
            val b = stack[--sp]; val a = stack[--sp]
            if (b <= a + 1) continue
            val ax = p[2 * a + 1] * kx; val ay = p[2 * a] * ky; val bx = p[2 * b + 1] * kx; val by = p[2 * b] * ky
            val dx = bx - ax; val dy = by - ay; val len2 = dx * dx + dy * dy
            var far = -1; var fd = tol * tol
            for (i in a + 1 until b) {
                val px = p[2 * i + 1] * kx - ax; val py = p[2 * i] * ky - ay
                val t = if (len2 == 0.0) 0.0 else ((px * dx + py * dy) / len2).coerceIn(0.0, 1.0)
                val ex = px - t * dx; val ey = py - t * dy; val d = ex * ex + ey * ey
                if (d > fd) { fd = d; far = i }
            }
            if (far >= 0) { keep[far] = true; if (sp + 4 > stack.size) continue; stack[sp++] = a; stack[sp++] = far; stack[sp++] = far; stack[sp++] = b }
        }
        return keep
    }

    private fun varint(v: Long, o: ByteArrayOutputStream) { var n = (v shl 1) xor (v shr 63); while (n > 0x7F) { o.write(((n and 0x7F) or 0x80).toInt()); n = n ushr 7 }; o.write(n.toInt()) }
    private fun le(n: Int, w: Int): ByteArray = ByteBuffer.allocate(w).order(ByteOrder.LITTLE_ENDIAN).also { if (w == 2) it.putShort(n.toShort()) else it.putInt(n) }.array()

    /** GeoJSON -> shapes.bin (format in tools/build_shapes.py). Points closer than ~3.5 m to the previous kept point are dropped. */
    private fun convertShapes(src: File, dst: File): Int {
        val body = File(dst.path + ".body"); var count = 0
        BufferedOutputStream(FileOutputStream(body), 1 shl 16).use { out ->
            JsonReader(InputStreamReader(FileInputStream(src), Charsets.UTF_8).buffered(1 shl 16)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "features") { r.skipValue(); continue }
                    r.beginArray()
                    while (r.hasNext()) {
                        var code = ""; var name = ""; var len = 0; var pts = DoubleArray(0); var np = 0
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "properties" -> { r.beginObject(); while (r.hasNext()) when (r.nextName()) { "GUZERGAH_KODU" -> code = r.nextString(); "GUZERGAH_ADI" -> name = r.nextString(); "UZUNLUK" -> len = r.nextString().replace(',', '.').toDoubleOrNull()?.toInt() ?: 0; else -> r.skipValue() }; r.endObject() }
                            "geometry" -> if (r.peek() == JsonToken.NULL) r.nextNull() else {
                                r.beginObject()
                                while (r.hasNext()) when (r.nextName()) {
                                    "coordinates" -> { r.beginArray(); pts = DoubleArray(512)
                                        while (r.hasNext()) { r.beginArray(); val lo = r.nextDouble(); val la = r.nextDouble(); while (r.hasNext()) r.skipValue(); r.endArray()
                                            if (np + 2 > pts.size) pts = pts.copyOf(pts.size * 2); pts[np++] = la; pts[np++] = lo }
                                        r.endArray() }
                                    else -> r.skipValue()
                                }
                                r.endObject()
                            }
                            else -> r.skipValue()
                        }
                        r.endObject()
                        if (code.isBlank() || np < 4) continue
                        val data = ByteArrayOutputStream(); val kept = ByteArrayOutputStream(); var n = 0
                        var la0 = 0L; var lo0 = 0L
                        val keep = simplify(pts, np / 2, 3.0)
                        for (k in 0 until np / 2) if (keep[k]) {
                            val ila = Math.round(pts[2 * k] * 1e6); val ilo = Math.round(pts[2 * k + 1] * 1e6)
                            varint(ila - la0, kept); varint(ilo - lo0, kept); la0 = ila; lo0 = ilo; n++
                        }
                        data.write(le(n, 4)); data.write(kept.toByteArray())
                        val cb = code.toByteArray(); val nb = name.replace(Regex("\\s+"), " ").trim().toByteArray()
                        out.write(cb.size); out.write(cb); out.write(le(nb.size, 2)); out.write(nb); out.write(le(len, 4)); out.write(le(data.size(), 4)); out.write(data.toByteArray())
                        count++
                    }
                    r.endArray()
                }
                r.endObject()
            }
        }
        if (count > 0) FileOutputStream(dst).use { o -> o.write("VSH1".toByteArray()); o.write(le(count, 4)); body.inputStream().use { it.copyTo(o, 1 shl 16) } }
        body.delete()
        return count
    }

    // ---------------------------------------------------------------- minibus timetables (GTFS + line numbers), rebuilt on the device
    private suspend fun updateMinibus(ctx: Context, force: Boolean) {
        val p = prefs(ctx); val g = pkg("public-transport-gtfs-data") ?: return; val l = pkg("minibus-hatlari-verisi") ?: return
        val stamp = g.modified + "|" + l.modified + "|f3"
        if (!force && stamp == p.getString("transit_mod", BUNDLED["transit"])) return
        val dir = File(ctx.filesDir, "dl/gtfs").apply { mkdirs() }
        var done = false
        try {
            val files = listOf("routes", "trips", "calendar", "frequencies", "stop_times", "stops", "shapes")
            for ((fi, n) in files.withIndex()) { packSpan.set(0.8f * fi / files.size); val u = g.urls["$n.csv"] ?: return; if (!Http.fetchFile(u, File(dir, "$n.csv"), g.sizes[u] ?: 0L)) throw IOException("$n.csv incomplete") }
            val lu = l.urls.entries.firstOrNull { it.key.endsWith(".geojson") }?.value ?: return
            if (!Http.fetchFile(lu, File(dir, "lines.geojson"), l.sizes[lu] ?: 0L)) throw IOException("lines.geojson incomplete")
            val json = buildMinibus(dir) ?: throw IOException("minibus data rejected")
            val tmp = File(ctx.filesDir, "minibus.tmp"); tmp.writeText(json)
            val out = File(ctx.filesDir, "transit.json")
            if (!tmp.renameTo(out)) throw IOException("rename failed")
            Integrity.record(ctx, out)
            p.edit().putString("transit_mod", stamp).putLong("transit_at", System.currentTimeMillis()).apply()
            Transit.reload(ctx); done = true
        } finally { if (done) dir.deleteRecursively() }
    }

    private fun csvRows(f: File, each: (Map<String, Int>, List<String>) -> Unit) {
        BufferedReader(InputStreamReader(FileInputStream(f), charset("windows-1254")), 1 shl 16).use { br ->
            val head = splitCsv(br.readLine()?.removePrefix("﻿") ?: return).withIndex().associate { it.value to it.index }
            while (true) { val line = br.readLine() ?: break; if (line.isBlank()) continue; var r = splitCsv(line); if (r.size < head.size) r = r + List(head.size - r.size) { "" }; each(head, r) }
        }
    }
    private fun splitCsv(line: String): List<String> {
        val out = ArrayList<String>(); val sb = StringBuilder(); var q = false; var i = 0
        while (i < line.length) { val c = line[i]
            when { c == '"' -> if (q && i + 1 < line.length && line[i + 1] == '"') { sb.append('"'); i++ } else q = !q; c == ',' && !q -> { out += sb.toString(); sb.setLength(0) }; else -> sb.append(c) }
            i++ }
        out += sb.toString(); return out
    }
    private fun mins(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3, 5).toInt()
    private fun fold(s: String) = s.uppercase().map { when (it) { 'İ', 'I' -> 'I'; 'Ş' -> 'S'; 'Ç' -> 'C'; 'Ğ' -> 'G'; 'Ü' -> 'U'; 'Ö' -> 'O'; else -> it } }.filter { it.isLetterOrDigit() }.joinToString("")

    private fun poly(pts: List<Pair<Double, Double>>): String {
        val o = StringBuilder(); var la = 0L; var lo = 0L
        for ((y, x) in pts) { val ia = Math.round(y * 1e5); val io = Math.round(x * 1e5)
            for (d in longArrayOf(ia - la, io - lo)) { var v = if (d < 0) (d shl 1).inv() else d shl 1; while (v >= 0x20) { o.append(((0x20 or (v and 0x1F).toInt()) + 63).toChar()); v = v shr 5 }; o.append((v.toInt() + 63).toChar()) }
            la = ia; lo = io }
        return o.toString()
    }

    private fun buildMinibus(dir: File): String? {
        val AG = mapOf("37" to ("b" to "Minibüs"), "19" to ("b" to "Taksi Dolmuş"), "6" to ("f" to "Şehir Hatları"), "20" to ("f" to "İDO"), "48" to ("f" to "Turyol"), "33" to ("f" to "Dentur Avrasya"), "4" to ("r" to "TCDD"))
        // the TCDD lines are listed under internal names: show the line codes passengers see
        val RAIL = mapOf("Marmaray" to "B1", "Marmaray1" to "B1", "Marmaray2" to "B2")
        val routes = HashMap<String, Pair<String, String>>(); val agencyOf = HashMap<String, String>() // id -> short,long
        csvRows(File(dir, "routes.csv")) { h, r -> val a = r[h["agency_id"]!!]; if (a in AG) { routes[r[h["route_id"]!!]] = r[h["route_short_name"]!!].let { RAIL[it] ?: it } to r[h["route_long_name"]!!]; agencyOf[r[h["route_id"]!!]] = a } }
        if (routes.size < 100) return null
        class Trip(val id: String, val route: String, val service: String, val head: String, val dir: String, val shape: String)
        val trips = ArrayList<Trip>()
        csvRows(File(dir, "trips.csv")) { h, r -> if (r[h["route_id"]!!] in routes) trips += Trip(r[h["trip_id"]!!], r[h["route_id"]!!], r[h["service_id"]!!], r[h["trip_headsign"]!!], r[h["direction_id"]!!], r[h["shape_id"]!!]) }
        val tid = trips.map { it.id }.toHashSet()
        val cal = HashMap<String, Int>(); val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
        csvRows(File(dir, "calendar.csv")) { h, r -> cal[r[h["service_id"]!!]] = days.withIndex().sumOf { (i, d) -> if (r[h[d]!!] == "1") 1 shl i else 0 } }
        val freq = HashMap<String, MutableList<IntArray>>()
        csvRows(File(dir, "frequencies.csv")) { h, r -> val t = r[h["trip_id"]!!]; if (t in tid) freq.getOrPut(t) { ArrayList() } += intArrayOf(mins(r[h["start_time"]!!]), mins(r[h["end_time"]!!]), Math.max(1, Math.round(r[h["headway_secs"]!!].toInt() / 60f))) }
        val st = HashMap<String, MutableList<Triple<Int, String, Int>>>()
        csvRows(File(dir, "stop_times.csv")) { h, r -> val t = r[h["trip_id"]!!]; if (t in tid) st.getOrPut(t) { ArrayList() } += Triple(r[h["stop_sequence"]!!].toInt(), r[h["stop_id"]!!], mins(r[h["arrival_time"]!!])) }
        val nos = HashMap<String, String>()
        JsonReader(InputStreamReader(FileInputStream(File(dir, "lines.geojson")), Charsets.UTF_8).buffered(1 shl 16)).use { r ->
            r.beginObject()
            while (r.hasNext()) { if (r.nextName() != "features") { r.skipValue(); continue }
                r.beginArray()
                while (r.hasNext()) { var a = ""; var gz = ""; var no = ""
                    r.beginObject()
                    while (r.hasNext()) when (r.nextName()) { "properties" -> { r.beginObject(); while (r.hasNext()) when (r.nextName()) { "HAT_ADI" -> a = r.nextString(); "GUZERGAH" -> gz = r.nextString(); "HATNO" -> no = r.nextString(); else -> r.skipValue() }; r.endObject() }; else -> r.skipValue() }
                    r.endObject(); nos[fold(a)] = no; nos.putIfAbsent(fold(gz), no) }
                r.endArray() }
            r.endObject()
        }
        val out = JSONArray(); val usedStops = HashSet<String>(); val wantShapes = HashSet<String>()
        data class D(val route: String, val dir: String, val head: String, val seq: List<String>, val off: IntArray, val sv: Map<Int, MutableList<IntArray>>, val shape: String)
        val dirs = ArrayList<D>()
        for ((rid, _) in routes) for (dv in listOf("0", "1")) {
            val ts = trips.filter { it.route == rid && it.dir == dv && st.containsKey(it.id) }; if (ts.isEmpty()) continue
            val seqOf = { t: Trip -> st[t.id]!!.sortedBy { it.first }.map { it.second } }
            val counts = ts.map(seqOf).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            for ((best, cnt) in counts.take(3)) {
                if (cnt < Math.max(1.0, counts[0].value * 0.15)) continue
                val rep = ts.first { seqOf(it) == best }; val rows = st[rep.id]!!.sortedBy { it.first }; val t0 = rows[0].third
                val sv = HashMap<Int, MutableList<IntArray>>()
                for (t in ts) { if (seqOf(t) != best) continue; val m = cal[t.service] ?: 0; if (m == 0) continue
                    sv.getOrPut(m) { ArrayList() } += (freq[t.id] ?: listOf(intArrayOf(st[t.id]!!.minBy { it.first }.third, st[t.id]!!.minBy { it.first }.third, 0))) }
                if (sv.isEmpty()) continue
                usedStops += best; wantShapes += rep.shape
                dirs += D(rid, dv, rep.head, best, IntArray(rows.size) { rows[it].third - t0 }, sv, rep.shape)
            }
        }
        val stopsOut = JSONObject(); val shapePts = HashMap<String, ArrayList<Triple<Int, Double, Double>>>()
        csvRows(File(dir, "stops.csv")) { h, r -> val id = r[h["stop_id"]!!]; if (id in usedStops) stopsOut.put(id, JSONArray().put(r[h["stop_name"]!!]).put(Math.round(r[h["stop_lat"]!!].toDouble() * 1e5) / 1e5).put(Math.round(r[h["stop_lon"]!!].toDouble() * 1e5) / 1e5)) }
        csvRows(File(dir, "shapes.csv")) { h, r -> val s = r[h["shape_id"]!!]; if (s in wantShapes) shapePts.getOrPut(s) { ArrayList() } += Triple(r[h["shape_pt_sequence"]!!].toInt(), r[h["shape_pt_lat"]!!].toDouble(), r[h["shape_pt_lon"]!!].toDouble()) }
        for ((rid, names) in routes) {
            val ds = dirs.filter { it.route == rid }; if (ds.isEmpty()) continue
            val da = JSONArray()
            for (d in ds) {
                val pts = shapePts[d.shape]?.sortedBy { it.first }?.map { it.second to it.third } ?: emptyList()
                val kept = ArrayList<Pair<Double, Double>>(); for ((i, q) in pts.withIndex()) { val l = kept.lastOrNull(); if (l == null || i == pts.size - 1 || ((q.first - l.first) * 111000).let { it * it } + ((q.second - l.second) * 83000).let { it * it } > 16.0) kept += q }
                da.put(JSONObject().put("h", d.head).put("s", JSONArray(d.seq)).put("o", JSONArray(d.off.toList())).put("p", if (kept.size > 1) poly(kept) else "")
                    .put("sv", JSONArray().also { a -> d.sv.forEach { (m, w) -> a.put(JSONArray().put(m).put(JSONArray().also { wa -> w.forEach { x -> wa.put(JSONArray(x.toList())) } })) } }))
            }
            out.put(JSONObject().put("id", rid).put("m", AG[agencyOf[rid]]!!.first).put("a", AG[agencyOf[rid]]!!.second).put("n", names.first).put("g", names.second).put("no", nos[fold(names.first)] ?: nos[fold(names.second)] ?: "").put("d", da))
        }
        return JSONObject().put("v", 1).put("stops", stopsOut).put("routes", out).toString()
    }
}
