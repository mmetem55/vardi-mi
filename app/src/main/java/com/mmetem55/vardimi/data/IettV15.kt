package com.mmetem55.vardimi.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Additional official İETT SOAP services documented in
 * "TR_İETT Web Servis Kullanım Dokümanı V.1.5" (İBB Open Data License).
 */
object IettV15 {
    private const val FILO = "https://api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx"
    private const val IBB = "https://api.ibb.gov.tr/iett/ibb/ibb.asmx"
    private const val IBB360 = "https://api.ibb.gov.tr/iett/ibb/ibb360.asmx"
    private const val ARAC = "https://api.ibb.gov.tr/iett/AracAnaVeri/AracOzellik.asmx"
    private val IST = TimeZone.getTimeZone("Europe/Istanbul")

    data class BusAccident(val time: String, val lat: Double, val lon: Double, val type: String)
    data class RoughRoad(val id: Int, val door: String, val message: String, val time: String, val lat: Double, val lon: Double)
    data class LineServiceInfo(val code: String, val name: String, val fullName: String, val status: String)
    data class TopLineUsage(val date: String, val hat: String, val trips: Int)
    data class ArchiveTrip(val id: String, val day: String, val hat: String, val routeCode: String, val door: String, val start: String, val end: String, val status: String)
    data class FuelTotal(val year: Int, val month: Int, val liters: Double)

    private fun fmtDate(daysOffset: Int, pattern: String): String = Calendar.getInstance(IST).apply {
        add(Calendar.DAY_OF_MONTH, daysOffset)
    }.let { SimpleDateFormat(pattern, Locale.US).apply { timeZone = IST }.format(it.time) }

    // Simple in-memory caches to respect gateway rate limits
    private var accCache: Pair<Long, List<BusAccident>>? = null
    private var roughCache: Pair<Long, List<RoughRoad>>? = null
    private var topCache: Pair<Long, List<TopLineUsage>>? = null
    private var fuelCache: Pair<Long, FuelTotal>? = null
    private val lineInfoCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, LineServiceInfo>>()

    /** GetKazaLokasyon_json (Tarih: yyyy-MM-dd, V.1.5 §6.1.2/6.1.3). Defaults to today (IST). */
    suspend fun accidents(dateYmd: String = fmtDate(0, "yyyy-MM-dd"), force: Boolean = false): List<BusAccident> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) accCache?.let { (at, list) -> if (now - at < 15 * 60_000L) return@withContext list }
        runCatching {
            val raw = Http.soap(FILO, "GetKazaLokasyon_json", mapOf("Tarih" to dateYmd), timeoutMs = 15_000, retries = 0)
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                BusAccident(
                    time = o.optString("DTOLAYBASLANGICZAMANI").trim(),
                    lat = o.optString("NENLEM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NENLEM", 0.0),
                    lon = o.optString("NBOYLAM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NBOYLAM", 0.0),
                    type = o.optString("Tur").trim().ifBlank { "Kaza" }
                )
            }.also { accCache = now to it }
        }.getOrElse { accCache?.second ?: emptyList() }
    }

    /** GetBozukSatih_json (V.1.5 §6.1.2/6.1.3): driver-reported rough road messages. */
    suspend fun roughRoads(force: Boolean = false): List<RoughRoad> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) roughCache?.let { (at, list) -> if (now - at < 30 * 60_000L) return@withContext list }
        runCatching {
            val raw = Http.soap(FILO, "GetBozukSatih_json", emptyMap(), timeoutMs = 15_000, retries = 0)
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                RoughRoad(
                    id = o.optInt("NMESAJID"),
                    door = o.optString("SKAPINUMARA").ifBlank { o.optString("SKAPINUMARASI") }.trim(),
                    message = o.optString("SMESAJMETNI").trim(),
                    time = o.optString("DTKAYITZAMANI").trim(),
                    lat = o.optString("NENLEM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NENLEM", 0.0),
                    lon = o.optString("NBOYLAM").replace(',', '.').toDoubleOrNull() ?: o.optDouble("NBOYLAM", 0.0),
                )
            }.filter { it.message.isNotBlank() }.also { roughCache = now to it }
        }.getOrElse { roughCache?.second ?: emptyList() }
    }

    /** HatServisi_GYY (XML, V.1.5 §7.1.1/7.1.2): active/inactive service status for a line. */
    suspend fun lineServiceInfo(hat: String, force: Boolean = false): LineServiceInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) lineInfoCache[hat]?.let { (at, info) -> if (now - at < 6 * 3600_000L) return@withContext info }
        runCatching {
            val xml = Http.soap(IBB, "HatServisi_GYY", mapOf("hat_kodu" to hat), timeoutMs = 12_000, retries = 0)
            fun tag(name: String) = Regex("""<$name>(.*?)</$name>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.let { Http.unescHtml(it).trim() }.orEmpty()
            val code = tag("HAT_KODU")
            if (code.isBlank()) return@withContext null
            LineServiceInfo(code, tag("HAT_ADI"), tag("TAM_HAT_ADI"), tag("HAT_DURUMU"))
                .also { lineInfoCache[hat] = now to it }
        }.getOrElse { lineInfoCache[hat]?.second }
    }

    /** GetIettYolculukHat_json (Tarih: yyyy-MM-dd, V.1.5 §10.1.2/10.1.3): top 50 busiest lines for a date. */
    suspend fun topLines(dateYmd: String = fmtDate(-1, "yyyy-MM-dd"), force: Boolean = false): List<TopLineUsage> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) topCache?.let { (at, list) -> if (now - at < 6 * 3600_000L) return@withContext list }
        runCatching {
            val raw = Http.soap(IBB360, "GetIettYolculukHat_json", mapOf("Tarih" to dateYmd), timeoutMs = 20_000, retries = 0)
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                TopLineUsage(
                    date = o.optString("Gun").trim(),
                    hat = o.optString("Hat").trim(),
                    trips = o.optInt("Yolculuk", o.optString("Yolculuk").toIntOrNull() ?: 0)
                )
            }.filter { it.hat.isNotBlank() && it.trips > 0 }
                .sortedByDescending { it.trips }
                .also { topCache = now to it }
        }.getOrElse { topCache?.second ?: emptyList() }
    }

    /** GetIettArsivGorev_json (Tarih: yyyyMMdd — NO dashes per V.1.5 §10.1.2!): historical duty archive. */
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

    /** GetAkarYakitToplamLitre_json (Yil, Ay — 2019+, V.1.5 §9.1.1/9.1.2): monthly total fleet fuel in liters. */
    suspend fun fuelTotal(year: Int? = null, month: Int? = null, force: Boolean = false): FuelTotal? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && year == null && month == null) fuelCache?.let { (at, f) -> if (now - at < 24 * 3600_000L) return@withContext f }
        val cal = Calendar.getInstance(IST).apply { add(Calendar.MONTH, -1) }
        val y = (year ?: cal.get(Calendar.YEAR)).coerceAtLeast(2019)
        val m = (month ?: (cal.get(Calendar.MONTH) + 1)).coerceIn(1, 12)
        runCatching {
            val raw = Http.soap(ARAC, "GetAkarYakitToplamLitre_json", mapOf("Yil" to y.toString(), "Ay" to m.toString()), timeoutMs = 15_000, retries = 0)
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
