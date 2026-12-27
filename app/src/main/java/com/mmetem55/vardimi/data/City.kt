package com.mmetem55.vardimi.data

import com.mmetem55.vardimi.ui.components.dist
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** City data from public services: weather (Open-Meteo), air quality (İBB Hava Kalitesi), recent earthquakes (AFAD). Short in-memory caches. */
object City {
    private val POINT_RX = Regex("POINT \\(([-0-9.]+) ([-0-9.]+)\\)")
    data class Day(val date: String, val code: Int, val min: Double, val max: Double, val rain: Int)
    data class Weather(val temp: Double, val feels: Double, val code: Int, val wind: Double, val humidity: Int, val days: List<Day>)
    data class Air(val station: String, val district: String, val lat: Double, val lon: Double, val index: Int?, val pollutant: String?, val time: String?, val km: Double = 0.0)
    data class Quake(val id: String, val mag: Double, val place: String, val time: Long, val depth: Double, val lat: Double, val lon: Double)

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Any?>>()
    private var disk: DiskCache? = null
    fun init(cacheDir: java.io.File) { disk = DiskCache(java.io.File(cacheDir, "city")) }
    private fun diskGet(name: String, ttlMs: Long, force: Boolean, load: () -> String): String? {
        val d = disk
        if (!force && d != null) d.read(name, Net.ttl(ttlMs))?.takeIf { it.length > 2 }?.let { return it }
        val fresh = runCatching(load).getOrNull()?.takeIf { it.length > 2 }
        if (fresh != null) { d?.write(name, fresh); return fresh }
        return d?.readAny(name)
    }
    /** Cache key that changes with the place (about 1 km), so a moved user never sees another district. */
    private fun key(p: String, lat: Double, lon: Double) = "$p:${Math.round(lat * 100)}:${Math.round(lon * 100)}"
    private suspend fun <T> cached(key: String, ttlMs: Long, force: Boolean, load: () -> T?): T? = withContext(Dispatchers.IO) {
        @Suppress("UNCHECKED_CAST")
        if (!force) cache[key]?.takeIf { System.currentTimeMillis() - it.first < Net.ttl(ttlMs) }?.let { return@withContext it.second as T? }
        val r = runCatching(load).getOrNull()
        if (r != null) cache[key] = System.currentTimeMillis() to r
        @Suppress("UNCHECKED_CAST") (r ?: cache[key]?.second as T?)
    }

    suspend fun weather(lat: Double, lon: Double, force: Boolean = false): Weather? = cached(key("w", lat, lon), 10 * 60_000L, force) {
        val wKey = key("w", lat, lon).replace(":", "_")
        val raw = diskGet("$wKey.json", 10 * 60_000L, force) { Http.get("https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=Europe%%2FIstanbul&forecast_days=4".format(Locale.US, lat, lon)) } ?: return@cached null
        val j = JSONObject(raw)
        val c = j.getJSONObject("current"); val d = j.getJSONObject("daily")
        val t = d.getJSONArray("time"); val wc = d.getJSONArray("weather_code"); val mx = d.getJSONArray("temperature_2m_max"); val mn = d.getJSONArray("temperature_2m_min"); val pr = d.getJSONArray("precipitation_probability_max")
        Weather(c.getDouble("temperature_2m"), c.getDouble("apparent_temperature"), c.getInt("weather_code"), c.getDouble("wind_speed_10m"), c.getInt("relative_humidity_2m"),
            List(t.length()) { Day(t.getString(it), wc.getInt(it), mn.getDouble(it), mx.getDouble(it), pr.optInt(it)) })
    }

    private fun dist(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double { val x = Math.toRadians(bLon - aLon) * Math.cos(Math.toRadians((aLat + bLat) / 2)); val y = Math.toRadians(bLat - aLat); return Math.sqrt(x * x + y * y) * 6371.0 }

    /** The three stations nearest to ([lat],[lon]) with their latest reading of today. */
    suspend fun air(lat: Double, lon: Double, force: Boolean = false): List<Air>? = cached(key("aq", lat, lon), 15 * 60_000L, force) {
        val base = "https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler"
        val stRaw = diskGet("aq_stations.json", 24 * 3600_000L, force) { Http.get("$base/GetAQIStations") } ?: return@cached null
        val st = JSONArray(stRaw)
        val list = (0 until st.length()).mapNotNull { i -> val o = st.getJSONObject(i); POINT_RX.find(o.optString("Location"))?.let { Triple(o, it.groupValues[2].toDouble(), it.groupValues[1].toDouble()) } }
        val f = SimpleDateFormat("dd.MM.yyyy", Locale.US).apply { timeZone = Repo.IST }.format(Date())
        // nearest stations first; stations without a current reading drop behind those that have one
        list.sortedBy { dist(lat, lon, it.second, it.third) }.take(6).map { (o, la, lo) ->
            val rows = runCatching { JSONArray(Http.get("$base/GetAQIByStationId?StationId=${o.getString("Id")}&StartDate=$f%2000:00:00&EndDate=$f%2023:59:59")) }.getOrNull()
            var idx: Int? = null; var pol: String? = null; var time: String? = null
            if (rows != null) for (i in rows.length() - 1 downTo 0) { val a = rows.getJSONObject(i).optJSONObject("AQI"); if (a != null && !a.isNull("AQIIndex")) { idx = a.getDouble("AQIIndex").toInt(); pol = a.optString("ContaminantParameter"); time = rows.getJSONObject(i).optString("ReadTime").substring(11, 16); break } }
            Air(o.getString("Name"), o.optString("Adress").substringAfter("/").substringBefore("-").trim(), la, lo, idx, pol, time, dist(lat, lon, la, lo))
        }.sortedWith(compareBy({ it.index == null }, { it.km })).take(3)
    }


    /** All Istanbul air quality stations with their latest available reading (for the map layer). */
    suspend fun allAirStations(force: Boolean = false): List<Air>? = cached("aq_all", 15 * 60_000L, force) {
        val base = "https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler"
        val stRaw = diskGet("aq_stations.json", 24 * 3600_000L, force) { Http.get("$base/GetAQIStations") } ?: return@cached null
        val st = JSONArray(stRaw)
        val list = (0 until st.length()).mapNotNull { i ->
            val o = st.getJSONObject(i)
            POINT_RX.find(o.optString("Location"))?.let { Triple(o, it.groupValues[2].toDouble(), it.groupValues[1].toDouble()) }
        }
        val f = SimpleDateFormat("dd.MM.yyyy", Locale.US).apply { timeZone = Repo.IST }.format(Date())
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val sem = kotlinx.coroutines.sync.Semaphore(6)
            list.map { (o, la, lo) ->
                async {
                    sem.withPermit {
                        val rows = runCatching {
                            JSONArray(Http.get("$base/GetAQIByStationId?StationId=${o.getString("Id")}&StartDate=$f%2000:00:00&EndDate=$f%2023:59:59", 10_000))
                        }.getOrNull()
                        var idx: Int? = null; var pol: String? = null; var time: String? = null
                        if (rows != null) {
                            for (i in rows.length() - 1 downTo 0) {
                                val a = rows.getJSONObject(i).optJSONObject("AQI")
                                if (a != null && !a.isNull("AQIIndex")) {
                                    idx = a.getDouble("AQIIndex").toInt()
                                    pol = a.optString("ContaminantParameter")
                                    time = rows.getJSONObject(i).optString("ReadTime").takeIf { it.length >= 16 }?.substring(11, 16)
                                    break
                                }
                            }
                        }
                        Air(
                            o.getString("Name"),
                            o.optString("Adress").substringAfter("/").substringBefore("-").trim(),
                            la, lo, idx, pol, time,
                            dist(41.0136, 28.955, la, lo)
                        )
                    }
                }
            }.map { it.await() }
        }
    }

    /** Earthquakes of the last 7 days around Marmara (AFAD primary, with SSL-compatible public mirror fallback for Android 7–9). */
    suspend fun quakes(force: Boolean = false): List<Quake>? = cached("q", 5 * 60_000L, force) {
        val utc = TimeZone.getTimeZone("UTC")
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = utc }
        val pIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = utc }
        val pIst = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("Europe/Istanbul") }

        fun parseAfad(raw: String): List<Quake> {
            val a = JSONArray(raw)
            return List(a.length()) { i ->
                val o = a.getJSONObject(i)
                Quake(
                    o.optString("eventID"),
                    o.optString("magnitude").toDoubleOrNull() ?: o.optDouble("magnitude", 0.0),
                    o.optString("location"),
                    runCatching { pIso.parse(o.optString("date").take(19))?.time }.getOrNull() ?: 0L,
                    o.optString("depth").toDoubleOrNull() ?: o.optDouble("depth", 0.0),
                    o.optString("latitude").toDoubleOrNull() ?: o.optDouble("latitude", 0.0),
                    o.optString("longitude").toDoubleOrNull() ?: o.optDouble("longitude", 0.0),
                )
            }.filter { it.mag >= 1.5 }
        }

        fun parseMirror(raw: String): List<Quake> {
            val res = JSONObject(raw).optJSONArray("result") ?: return emptyList()
            return buildList {
                for (i in 0 until res.length()) {
                    val o = res.getJSONObject(i)
                    val coords = o.optJSONObject("geojson")?.optJSONArray("coordinates") ?: continue
                    val lon = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite()) continue
                    if (lat !in 39.5..41.9 || lon !in 26.0..31.0) continue
                    val mag = o.optDouble("mag", 0.0)
                    if (mag < 1.5) continue
                    val ds = o.optString("date_time").ifBlank { o.optString("date").replace('.', '-') }.take(19)
                    val t = runCatching { pIst.parse(ds)?.time }.getOrNull()
                        ?: runCatching { pIso.parse(ds)?.time }.getOrNull()
                        ?: 0L
                    add(
                        Quake(
                            o.optString("earthquake_id").ifBlank { "$lat,$lon,$t" },
                            mag,
                            o.optString("title"),
                            t,
                            o.optDouble("depth", 0.0),
                            lat,
                            lon,
                        )
                    )
                }
            }.take(40)
        }

        val end = Date(); val start = Date(end.time - 7L * 24 * 3600_000)
        val afadUrl = "https://servisnet.afad.gov.tr/apigateway/deprem/apiv2/event/filter?start=${java.net.URLEncoder.encode(f.format(start), "UTF-8")}&end=${java.net.URLEncoder.encode(f.format(end), "UTF-8")}&format=json&orderby=timedesc&limit=40&minlat=39.5&maxlat=41.9&minlon=26.0&maxlon=31.0&minmag=1.5"
        val raw = diskGet("quakes_v2.json", 5 * 60_000L, force) {
            runCatching { Http.get(afadUrl, 15_000) }.getOrNull()?.takeIf { it.trimStart().startsWith("[") }
                ?: runCatching { Http.get("https://api.orhanaydogdu.com.tr/deprem/afad/live?limit=80", 15_000) }.getOrNull()?.takeIf { it.contains("result") }
                ?: runCatching { Http.get("https://api.orhanaydogdu.com.tr/deprem/kandilli/live?limit=80", 15_000) }.getOrNull()?.takeIf { it.contains("result") }
                ?: throw IllegalStateException("deprem servisi ulasilamadi")
        } ?: return@cached null

        runCatching {
            if (raw.trimStart().startsWith("[")) parseAfad(raw) else parseMirror(raw)
        }.getOrNull()
    }

    // ---- reservoirs (dolulukorani.com, CC BY 4.0: compiled from the water authorities' official figures)
    class Dam(val name: String, val fill: Double, val capacity: String, val volume: String)
    class Dams(val fill: Double, val delta7d: Double?, val measuredAt: Long, val dams: List<Dam>)
    const val DAMS_ATTRIBUTION = "Kaynak: dolulukorani.com API · CC BY 4.0"
    /** Istanbul's reservoirs; the source refreshes twice a day, so a 30 minute cache is plenty. */
    suspend fun dams(force: Boolean = false): Dams? = cached("dams", 30 * 60_000L, force) {
        val dRaw = diskGet("dams.json", 30 * 60_000L, force) { Http.get("https://www.dolulukorani.com/api/v1/provinces/istanbul", 30_000) } ?: return@cached null
        val o = JSONObject(dRaw)
        val a = o.getJSONArray("dams")
        val list = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optBoolean("hasData") && !it.isNull("fillRate") }
            .map { Dam(it.optString("name"), it.optDouble("fillRate"), it.optString("capacity"), it.optString("currentVolume")) }.sortedByDescending { it.fill }
        val t = runCatching { SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(o.optString("measuredAt").take(19))!!.time }.getOrDefault(0L)
        if (list.isEmpty() || o.isNull("fillRate")) null else Dams(o.optDouble("fillRate"), if (o.isNull("delta7d")) null else o.optDouble("delta7d"), t, list)
    }

    data class TrafficPoint(val time: String, val index: Int)
    /** Hourly Istanbul traffic index history (İBB TKM). */
    suspend fun trafficHistory(force: Boolean = false): List<TrafficPoint>? = cached("traffic_hist", 15 * 60_000L, force) {
        val tRaw = diskGet("traffic_hist.json", 15 * 60_000L, force) { Http.get("https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H", 20_000) } ?: return@cached null
        val a = JSONArray(tRaw)
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            val t = o.optString("TrafficIndexDate").let { if (it.length >= 16) it.substring(11, 16) else it }
            TrafficPoint(t, o.optInt("TrafficIndex", -1))
        }.filter { it.index >= 0 }
    }
}
