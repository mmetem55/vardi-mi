package com.mmetem55.vardimi.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Place search without Google: well-known places bundled as a list, everything else through the Photon geocoder (OpenStreetMap data, ODbL). */
object Places {
    class Place(val name: String, val lat: Double, val lon: Double, val sub: String, val kind: String)
    private const val PHOTON = "https://photon.komoot.io/api/"
    private const val BBOX = "28.0,40.7,29.95,41.6" // Istanbul province; the query text is the only thing sent
    private var popular: List<Place>? = null
    private val cache = object : LinkedHashMap<String, List<Place>>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, List<Place>>) = size > 40 }

    fun popular(ctx: Context): List<Place> = popular ?: runCatching {
        val a = JSONArray(ctx.assets.open("places.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
        List(a.length()) { i -> a.getJSONObject(i).let { Place(it.getString("n"), it.getDouble("a"), it.getDouble("o"), it.optString("d"), it.optString("k")) } }
    }.getOrDefault(emptyList()).also { popular = it }

    internal fun fold(s: String) = s.lowercase(java.util.Locale.forLanguageTag("tr")).map { when (it) { 'ı' -> 'i'; 'ş' -> 's'; 'ğ' -> 'g'; 'ü' -> 'u'; 'ö' -> 'o'; 'ç' -> 'c'; else -> it } }.joinToString("")

    fun local(ctx: Context, q: String): List<Place> { val f = fold(q.trim()); return popular(ctx).filter { fold(it.name).contains(f) } }

    suspend fun search(q: String): List<Place> = withContext(Dispatchers.IO) {
        val key = fold(q.trim()); cache[key]?.let { return@withContext it }
        runCatching {
            val j = JSONObject(Http.get("$PHOTON?q=" + URLEncoder.encode(q.trim(), "UTF-8") + "&limit=20&lang=default&bbox=$BBOX"))
            val a = j.getJSONArray("features")
            val out = ArrayList<Place>()
            for (i in 0 until a.length()) {
                val f = a.getJSONObject(i); val p = f.getJSONObject("properties"); val c = f.getJSONObject("geometry").getJSONArray("coordinates")
                val name = p.optString("name").ifBlank { p.optString("street") }
                if (name.isBlank()) continue
                val sub = listOf(p.optString("street").takeIf { it != name }, p.optString("district"), p.optString("city")).filterNotNull().filter { it.isNotBlank() }.distinct().joinToString(", ")
                out += Place(name, c.getDouble(1), c.getDouble(0), sub, p.optString("osm_value"))
            }
            out
        }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) cache[key] = it }
    }

    val KINDS = listOf("stop", "metrobus", "rail", "ferry", "minibus", "park", "garage")

    /** Every place of one kind, from the data on the device. */
    suspend fun all(ctx: Context, kind: String): List<Place> = withContext(Dispatchers.Default) {
        runCatching { Transit.load(ctx) }.let {}
        fun transit(mode: String) = Transit.stopsOf(mode).map { Place(Transit.label(it), it.lat, it.lon, "", kind) }
        val list = when (kind) {
            "stop" -> Repo.stops.value?.let { d -> List(d.size) { i -> Place(Tr.nice(d.names[i]), d.lat[i], d.lon[i], listOf(d.ilce[i], d.yon[i]).filter { it.isNotBlank() }.joinToString(" · "), kind) } }.orEmpty()
            "metrobus" -> metrobus()
            "rail" -> runCatching { Extra.railStations(preferStored = true) }.getOrNull().orEmpty().map { Place(it.name, it.lat, it.lon, it.line, kind) } + transit("r")
            "ferry" -> transit("f")
            "minibus" -> transit("b")
            "park" -> runCatching { Extra.parks(preferStored = true) }.getOrNull().orEmpty().map { Place(it.name, it.lat, it.lon, it.district, kind) }
            "garage" -> runCatching { Extra.garages(preferStored = true) }.getOrNull().orEmpty().map { Place(it.name, it.lat, it.lon, it.code, kind) }
            else -> emptyList()
        }
        list.distinctBy { it.name + it.sub + Math.round(it.lat * 1000) + Math.round(it.lon * 1000) }.sortedBy { fold(it.name) }
    }

    private suspend fun metrobus(): List<Place> = runCatching { Repo.metrobusByDir().stops.values.flatten().distinctBy { it.name }.map { Place(Tr.nice(it.name), it.lat, it.lon, it.lines.joinToString(" · "), "metrobus") } }.getOrDefault(emptyList())

    /** Every place the app has data for: well-known places, bus stops, rail stations, car parks, garages, ferry piers and minibus stops. */
    suspend fun localAll(ctx: Context, q: String, near: Pair<Double, Double>? = null): List<Place> = withContext(Dispatchers.Default) {
        val f = fold(q.trim()); if (f.isEmpty()) return@withContext popular(ctx).take(12)
        val out = ArrayList<Place>(); val seen = HashSet<String>()
        fun add(p: Place) { if (seen.add(p.kind + fold(p.name) + p.sub)) out += p }
        popular(ctx).filter { fold(it.name).contains(f) }.forEach(::add)
        metrobus().filter { fold(it.name).contains(f) }.take(10).forEach(::add)
        runCatching { Extra.railStations(preferStored = true) }.getOrNull()?.filter { fold(it.name).contains(f) }?.distinctBy { it.name + it.line }?.take(15)?.forEach { add(Place(it.name, it.lat, it.lon, it.line, "rail")) }
        runCatching { Extra.parks(preferStored = true) }.getOrNull()?.filter { fold(it.name).contains(f) }?.take(10)?.forEach { add(Place(it.name, it.lat, it.lon, it.district, "park")) }
        runCatching { Extra.garages(preferStored = true) }.getOrNull()?.filter { fold(it.name).contains(f) }?.take(8)?.forEach { add(Place(it.name, it.lat, it.lon, it.code, "garage")) }
        runCatching { Transit.load(ctx) }.let {}
        for ((mode, kind) in listOf("r" to "rail", "f" to "ferry", "b" to "minibus"))
            Transit.stopsOf(mode).filter { fold(Transit.label(it)).contains(f) }.take(10).forEach { add(Place(Transit.label(it), it.lat, it.lon, "", kind)) }
        Repo.stops.value?.let { d ->
            var n = 0
            for (i in 0 until d.size) if (fold(d.names[i]).contains(f) || d.codes[i].toString() == f) { add(Place(Tr.nice(d.names[i]), d.lat[i], d.lon[i], listOf(d.ilce[i], d.yon[i]).filter { it.isNotBlank() }.joinToString(" · "), "stop")); if (++n >= 15) break }
        }
        // everything else in the city; an entry the app already lists under the same name close by is not repeated
        PlaceIndex.search(ctx, q, near).filterNot { p -> val name = fold(p.name); out.any { fold(it.name) == name && Math.abs(it.lat - p.lat) < 0.003 && Math.abs(it.lon - p.lon) < 0.004 } }.forEach(::add)
        out
    }
}
