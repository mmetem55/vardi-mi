package com.mmetem55.vardimi.data

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Other public İBB / İETT / Metro İstanbul data: car parks (İSPARK), rail lines + stations, bus garages. All cached on disk. */
object Extra {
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

    private suspend fun cached(name: String, maxAge: Long, force: Boolean, fetch: () -> String): String? = withContext(Dispatchers.IO) {
        if (!force) disk.read(name, maxAge)?.let { return@withContext it }
        runCatching { fetch().takeIf { it.length > 5 && (!name.endsWith(".json") || Http.looksJson(it)) }?.also { disk.write(name, it) } }.getOrNull() ?: disk.readAny(name)
    }

    /** Live occupancy: İSPARK updates every few minutes, so 4 min cache. */
    suspend fun parks(force: Boolean = false): List<Park>? {
        val j = cached("ispark.json", Net.ttl(4 * 60_000L), force) { Http.get(ISPARK) } ?: return null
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

    suspend fun garages(force: Boolean = false): List<Garage>? {
        val j = cached("garaj.json", 7 * 24 * 3600_000L, force) { Http.soap(HDG, "GetGaraj_json") } ?: return null
        return runCatching {
            val a = JSONArray(j)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val m = Regex("POINT \\(([-0-9.]+) ([-0-9.]+)\\)").find(o.optString("KOORDINAT")) ?: return@mapNotNull null
                Garage(o.optString("GARAJ_ADI").trim().ifBlank { o.optString("GARAJ_KODU") }, o.optString("GARAJ_KODU"), m.groupValues[2].toDouble(), m.groupValues[1].toDouble())
            }
        }.getOrNull()
    }

    private fun data(j: String): JSONArray = JSONObject(j).optJSONArray("Data") ?: JSONArray()

    suspend fun railLines(force: Boolean = false): List<RailLine>? {
        val j = cached("rail_lines.json", 7 * 24 * 3600_000L, force) { Http.get("$METRO/GetLines") } ?: return null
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

    suspend fun railStations(force: Boolean = false): List<RailStation>? {
        val j = cached("rail_stations.json", 7 * 24 * 3600_000L, force) { Http.get("$METRO/GetStations") } ?: return null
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

    /** Active service disruptions only (a stale entry older than 3 days is ignored). */
    suspend fun railStatus(force: Boolean = false): List<RailStatus> {
        val j = cached("rail_status.json", 3 * 60_000L, force) { Http.get("$METRO/GetServiceStatuses") } ?: return emptyList()
        return runCatching {
            val a = data(j); val now = System.currentTimeMillis()
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                if (!o.optBoolean("IsActive")) return@mapNotNull null
                val t = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = Repo.IST }.parse(o.optString("UpdateDate").substringBefore('.'))!!.time }.getOrDefault(0L)
                if (now - t > 3 * 24 * 3600_000L) null else RailStatus(o.optInt("LineId"), o.optString("LineName"), o.optString("Description").trim(), o.optString("UpdateDate").take(16).replace('T', ' '))
            }
        }.getOrDefault(emptyList())
    }
}
