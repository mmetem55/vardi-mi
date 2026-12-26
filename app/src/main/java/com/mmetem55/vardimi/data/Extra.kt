package com.mmetem55.vardimi.data

import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Other public İBB / İETT / Metro İstanbul data: car parks (İSPARK), rail lines + stations, bus garages. All cached on disk. */
object Extra {
    private val POINT_RX = Regex("POINT \\(([-0-9.]+) ([-0-9.]+)\\)")
    private val LINE_CODE_RX = Regex("\\b(M\\d{1,2}[AB]?|TF\\d|T\\d|F\\d)\\b")
    private val MULTI_NL_RX = Regex("\n{2,}")
    data class Park(val id: Int, val name: String, val lat: Double, val lon: Double, val capacity: Int, val empty: Int, val hours: String, val type: String, val freeMin: Int, val district: String, val open: Boolean)
    data class Garage(val name: String, val code: String, val lat: Double, val lon: Double)
    data class RailLine(val id: Int, val name: String, val desc: String, val rgb: Int, val first: String, val last: String)
    data class RailStation(val id: Int, val name: String, val lineId: Int, val line: String, val order: Int, val lat: Double, val lon: Double, val lift: Int, val escalator: Int, val wc: Boolean, val baby: Boolean, val masjid: Boolean)
    data class RailStatus(val lineId: Int, val line: String, val text: String, val updated: String)

    private const val ISPARK = "https://api.ibb.gov.tr/ispark/Park"
    private const val METRO = "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2"
    private const val HDG = "https://api.ibb.gov.tr/iett/UlasimAnaVeri/HatDurakGuzergah.asmx"
    private lateinit var disk: DiskCache
    fun init(dir: File) { disk = DiskCache(File(dir, "extra")) }

    private suspend fun cached(name: String, maxAge: Long, force: Boolean, preferStored: Boolean = false, fetch: () -> String): String? = withContext(Dispatchers.IO) {
        // [preferStored]: search and journey planning take whatever copy is on the device instead of waiting for the network
        if (preferStored) disk.readAny(name)?.let { return@withContext it }
        if (!force) disk.read(name, maxAge)?.let { return@withContext it }
        runCatching { fetch().takeIf { it.length > 5 && (!name.endsWith(".json") || Http.looksJson(it)) }?.also { disk.write(name, it) } }.getOrNull() ?: disk.readAny(name)
    }

    /** Live occupancy: İSPARK updates every few minutes, so 4 min cache. */
    suspend fun parks(force: Boolean = false, preferStored: Boolean = false): List<Park>? {
        val j = cached("ispark.json", Net.ttl(4 * 60_000L), force, preferStored) { Http.get(ISPARK) } ?: return null
        return runCatching {
            val a = JSONArray(j)
            List(a.length()) { i -> a.getJSONObject(i).let { o ->
                Park(o.optInt("parkID"), o.optString("parkName"), o.optString("lat").toDoubleOrNull() ?: 0.0, o.optString("lng").toDoubleOrNull() ?: 0.0, o.optInt("capacity"), o.optInt("emptyCapacity"),
                    o.optString("workHours"), o.optString("parkType"), o.optInt("freeTime"), o.optString("district"), o.optInt("isOpen") == 1)
            } }.filter { it.lat != 0.0 }
        }.getOrNull()
    }

    /** Forces a fresh copy of the rail and garage data. */
    suspend fun refreshAll() { garages(true); railLines(true); railStations(true) }

    suspend fun garages(force: Boolean = false, preferStored: Boolean = false): List<Garage>? {
        val j = cached("garaj.json", 7 * 24 * 3600_000L, force, preferStored) { Http.soap(HDG, "GetGaraj_json") } ?: return null
        return runCatching {
            val a = JSONArray(j)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val m = POINT_RX.find(o.optString("KOORDINAT")) ?: return@mapNotNull null
                Garage(o.optString("GARAJ_ADI").trim().ifBlank { o.optString("GARAJ_KODU") }, o.optString("GARAJ_KODU"), m.groupValues[2].toDouble(), m.groupValues[1].toDouble())
            }
        }.getOrNull()
    }

    private fun data(j: String): JSONArray = JSONObject(j).optJSONArray("Data") ?: JSONArray()

    suspend fun railLines(force: Boolean = false, preferStored: Boolean = false): List<RailLine>? {
        val j = cached("rail_lines.json", 7 * 24 * 3600_000L, force, preferStored) { Http.get("$METRO/GetLines") } ?: return null
        return runCatching {
            val a = data(j)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
                val c = o.optJSONObject("Color")
                val rgb = (0xFF shl 24) or ((c?.optString("Color_R")?.toIntOrNull() ?: 90) shl 16) or ((c?.optString("Color_G")?.toIntOrNull() ?: 90) shl 8) or (c?.optString("Color_B")?.toIntOrNull() ?: 90)
                RailLine(o.optInt("Id"), o.optString("Name"), o.optString("LongDescription").ifBlank { o.optString("ShortDescription") }, rgb, o.optString("FirstTime"), o.optString("LastTime"))
            } }
        }.getOrNull()
    }

    data class RailDirection(val id: Int, val name: String, val value: Int)
    data class RailTimes(val directionId: Int, val dirName: String, val times: List<String>)

    suspend fun railDirections(lineId: Int): List<RailDirection> {
        val j = cached("rail_dir_$lineId.json", 7 * 24 * 3600_000L, false) { Http.get("$METRO/GetDirectionById/$lineId") } ?: return emptyList()
        return runCatching { val a = data(j); (0 until a.length()).map { a.getJSONObject(it).let { o -> RailDirection(o.optInt("DirectionId"), o.optString("DirectionName"), o.optInt("DirectionValue")) } } }.getOrDefault(emptyList())
    }

    private val timesMem = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, RailTimes?>>()
    /** Next departures from a station in one direction (Metro İstanbul timetable service). 1 minute memory cache. */
    suspend fun railTimes(stationId: Int, dir: RailDirection, force: Boolean = false): RailTimes? = withContext(Dispatchers.IO) {
        val k = "$stationId/${dir.id}"
        if (!force) timesMem[k]?.takeIf { System.currentTimeMillis() - it.first < 60_000 }?.let { return@withContext it.second }
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = Repo.IST }.format(java.util.Date())
        val r = runCatching {
            val a = data(Http.postJson("$METRO/GetTimeTable", JSONObject().put("BoardingStationId", stationId).put("DirectionId", dir.id).put("DateTime", now).toString()))
            val t = a.optJSONObject(0)?.optJSONObject("TimeInfos")?.optJSONArray("Times")
            RailTimes(dir.id, dir.name, if (t == null) emptyList() else (0 until t.length()).map { t.getString(it) })
        }.getOrNull()
        timesMem[k] = System.currentTimeMillis() to r
        r
    }

    /**
     * Every departure of one day from a station in one direction, in minutes (after midnight: 1440+).
     * The service returns about one hour per request, so the day is asked hour by hour and kept for a day; the last copy is used offline.
     */
    suspend fun railDay(stationId: Int, directionId: Int, day: String, firstHour: Int, force: Boolean = false): List<Int>? = withContext(Dispatchers.IO) {
        val name = "rail_day_${stationId}_${directionId}_$day.json"
        fun parse(j: String?) = j?.let { runCatching { val a = JSONArray(it); List(a.length()) { i -> a.getInt(i) } }.getOrNull() }
        if (!force) parse(disk.read(name, Net.ttl(24 * 3600_000L)))?.let { return@withContext it }
        // the next date of the wanted day type
        val c = java.util.Calendar.getInstance(Repo.IST)
        fun type() = when (c.get(java.util.Calendar.DAY_OF_WEEK)) { java.util.Calendar.SATURDAY -> "C"; java.util.Calendar.SUNDAY -> "P"; else -> "I" }
        while (type() != day) c.add(java.util.Calendar.DAY_OF_MONTH, 1)
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = Repo.IST }.format(c.time)
        val fetched = runCatching {
            val gate = Semaphore(4)
            coroutineScope {
                (firstHour.coerceIn(0, 23)..23).map { h -> async { gate.withPermit {
                    val body = JSONObject().put("BoardingStationId", stationId).put("DirectionId", directionId).put("DateTime", "%sT%02d:00:00".format(java.util.Locale.US, date, h))
                    val t = data(Http.postJson("$METRO/GetTimeTable", body.toString())).optJSONObject(0)?.optJSONObject("TimeInfos")?.optJSONArray("Times")
                    if (t == null) emptyList() else (0 until t.length()).mapNotNull { i ->
                        val p = t.getString(i).split(':'); val hh = p.getOrNull(0)?.toIntOrNull(); val mm = p.getOrNull(1)?.toIntOrNull()
                        if (hh == null || mm == null) null else hh * 60 + mm + if (hh < 3) 1440 else 0
                    }
                } } }.awaitAll().flatten().distinct().sorted()
            }
        }.getOrNull()
        if (!fetched.isNullOrEmpty()) { disk.write(name, JSONArray(fetched).toString()); fetched } else parse(disk.readAny(name)) ?: fetched
    }

    suspend fun railStations(force: Boolean = false, preferStored: Boolean = false): List<RailStation>? {
        val j = cached("rail_stations.json", 7 * 24 * 3600_000L, force, preferStored) { Http.get("$METRO/GetStations") } ?: return null
        return runCatching {
            val a = data(j)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i); val d = o.optJSONObject("DetailInfo") ?: return@mapNotNull null
                val la = d.optString("Latitude").toDoubleOrNull() ?: return@mapNotNull null; val lo = d.optString("Longitude").toDoubleOrNull() ?: return@mapNotNull null
                RailStation(o.optInt("Id"), o.optString("Description").ifBlank { o.optString("Name") }, o.optInt("LineId"), o.optString("LineName"), o.optInt("Order"), la, lo,
                    d.optInt("Lift"), d.optInt("Escolator"), d.optBoolean("WC"), d.optBoolean("BabyRoom"), d.optBoolean("Masjid"))
            }
        }.getOrNull()
    }

    enum class EventKind { Accident, Breakdown, Work, Other }
    class TrafficEvent(val id: Long, val lat: Double, val lon: Double, val kind: EventKind, val text: String, val textEn: String, val time: String)

    // "Kazasker" is a neighbourhood, not an accident
    private val ACCIDENT = Regex("(^|[^a-zçğıöşü])kaza(?!sker)")

    /** Current announcements of the İBB Transportation Management Center: accidents, broken-down vehicles, road works, closures. */
    suspend fun trafficEvents(): List<TrafficEvent>? {
        val j = cached("olay.json", Net.ttl(2 * 60_000L), false) { Http.get("https://tkmservices.ibb.gov.tr/web/api/IntensityMap/v1/CurrentAnnouncement") } ?: return null
        return runCatching {
            val a = JSONArray(j)
            val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = Repo.IST }
            val shown = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US).apply { timeZone = Repo.IST }
            val now = System.currentTimeMillis()
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val la = o.optString("yKoordinat").toDoubleOrNull() ?: return@mapNotNull null
                val lo = o.optString("xKoordinat").toDoubleOrNull() ?: return@mapNotNull null
                // a stored copy may be old: finished events are left out
                val end = runCatching { iso.parse(o.optString("BitisTarihi"))?.time }.getOrNull()
                if (end != null && end < now) return@mapNotNull null
                val text = o.optString("Metin").trim()
                val words = text.lowercase(java.util.Locale.forLanguageTag("tr"))
                val kind = when {
                    ACCIDENT.containsMatchIn(words) -> EventKind.Accident
                    "arıza" in words -> EventKind.Breakdown
                    "çalışma" in words || "inşaat" in words -> EventKind.Work
                    else -> EventKind.Other
                }
                val start = runCatching { iso.parse(o.optString("GirisTarihi")) }.getOrNull()
                TrafficEvent(o.optLong("Id"), la, lo, kind, text, o.optString("MetinIng").trim(), start?.let { shown.format(it) }.orEmpty())
            }
        }.getOrNull()
    }

    data class RailNews(val title: String, val text: String, val date: String = "", val live: Boolean = false) {
        /** Line codes named in the title ("M7", "T3", "TF2"). */
        val lines: List<String> get() = LINE_CODE_RX.findAll(title).map { it.value }.distinct().toList()
    }

    /** Metro İstanbul's announcements (HTML turned into plain text). */
    suspend fun railAnnouncements(force: Boolean = false): List<RailNews> {
        val j = cached("rail_news.json", Net.ttl(5 * 60_000L), force) { Http.get("$METRO/GetAnnouncements/tr") } ?: return emptyList()
        return runCatching {
            val a = data(j)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i); val title = o.optString("Title").trim()
                val text = android.text.Html.fromHtml(o.optString("Content"), android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace(MULTI_NL_RX, "\n").trim()
                if (title.isEmpty()) null else RailNews(title, text, o.optString("StartDate").take(10))
            }.sortedByDescending { it.date }.take(12)
        }.getOrDefault(emptyList())
    }

    data class ParkDetail(val tariff: List<String>, val monthly: Int, val address: String, val updated: String)

    /** Price list and address of one car park. */
    suspend fun parkDetail(id: Int): ParkDetail? {
        val j = cached("ispark_$id.json", 6 * 3600_000L, false) { Http.get("$ISPARK" + "Detay?id=$id") } ?: return null
        return runCatching {
            val o = JSONArray(j).getJSONObject(0)
            ParkDetail(o.optString("tariff").split(';').map { it.trim() }.filter { it.isNotEmpty() && it != "null" }, o.optDouble("monthlyFee", 0.0).toInt(),
                o.optString("address").takeIf { it != "null" }.orEmpty(), o.optString("updateDate").takeIf { it != "null" }.orEmpty())
        }.getOrNull()
    }

    /** Active service disruptions only (a stale entry older than 3 days is ignored). */
    suspend fun railStatus(force: Boolean = false): List<RailStatus> {
        val j = cached("rail_status.json", 3 * 60_000L, force) { Http.get("$METRO/GetServiceStatuses") } ?: return emptyList()
        return runCatching {
            val a = data(j); val now = System.currentTimeMillis()
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                if (!o.optBoolean("IsActive")) return@mapNotNull null
                val t = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = Repo.IST }.parse(o.optString("UpdateDate").substringBefore('.'))!!.time }.getOrDefault(0L)
                if (now - t > 90 * 24 * 3600_000L) null else RailStatus(o.optInt("LineId"), o.optString("LineName"), o.optString("Description").trim(), o.optString("UpdateDate").take(16).replace('T', ' '))
            }
        }.getOrDefault(emptyList())
    }
}
