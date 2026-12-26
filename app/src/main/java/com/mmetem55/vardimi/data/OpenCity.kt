package com.mmetem55.vardimi.data

import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Public Istanbul open-data layers fetched directly from data.ibb.gov.tr (CKAN)
 * and TeknikZeka on-duty pharmacy API (api.teknikzeka.net/eczane/).
 * No API keys, no backend server.
 */
object OpenCity {
    private const val CKAN = "https://data.ibb.gov.tr/api/3/action"
    private const val DUTY_API = "https://api.teknikzeka.net/eczane/api.php?islem=nobetci&il=ISTANBUL"
    private val POINT_RX = Regex("POINT\\s*\\(([-0-9.]+)\\s+([-0-9.]+)\\)", RegexOption.IGNORE_CASE)

    /** Latest status from the on-duty pharmacy API: "ok", "pending", "official_empty", or "error". */
    val pharmacyStatus = MutableStateFlow<String?>(null)

    enum class LayerKind(
        val id: String,
        val title: String,
        val shortTitle: String,
        val color: Int,
        val ckanQuery: String,
        val ttlMs: Long,
        val sourceLabel: String,
    ) {
        ISTANBULKART("istanbulkart", "İstanbulkart dolum noktaları", "Kart Dolum", 0xFF1565C0.toInt(), "istanbulkart dolum noktaları", 7L * 24 * 3600_000, "Kaynak: İBB Açık Veri Portalı"),
        WIFI("wifi", "İBB Wi-Fi noktaları", "İBB Wi-Fi", 0xFF00838F.toInt(), "ibb wifi lokasyon", 7L * 24 * 3600_000, "Kaynak: İBB Açık Veri Portalı"),
        EV_CHARGE("ev", "Elektrikli araç şarj istasyonları", "Elektrikli Şarj", 0xFF2E7D32.toInt(), "elektrikli araç şarj istasyonları", 7L * 24 * 3600_000, "Kaynak: İBB Açık Veri Portalı"),
        TAXI("taxi", "Taksi durakları", "Taksi", 0xFFF9A825.toInt(), "taksi durakları", 7L * 24 * 3600_000, "Kaynak: İBB Açık Veri Portalı"),
        PHARMACY("pharmacy", "Nöbetçi eczaneler", "Nöbetçi Eczane", 0xFFC62828.toInt(), "", 5 * 60_000L, "Kaynak: TeknikZeka"),
    }

    data class LayerPoint(
        val id: String,
        val name: String,
        val sub: String,
        val district: String,
        val lat: Double,
        val lon: Double,
    )

    private val memCache = ConcurrentHashMap<String, Pair<Long, List<LayerPoint>>>()
    private fun cacheFile(ctx: android.content.Context, kind: LayerKind) =
        java.io.File(java.io.File(ctx.cacheDir, "open_city").apply { mkdirs() }, "${kind.id}_v2.json")

    private fun readDisk(ctx: android.content.Context?, kind: LayerKind, maxAgeMs: Long): List<LayerPoint>? {
        ctx ?: return null
        return runCatching {
            val f = cacheFile(ctx, kind)
            if (!f.isFile || System.currentTimeMillis() - f.lastModified() > maxAgeMs) return@runCatching null
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                LayerPoint(o.getString("id"), o.getString("n"), o.optString("s"), o.optString("d"), o.getDouble("la"), o.getDouble("lo"))
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun writeDisk(ctx: android.content.Context?, kind: LayerKind, list: List<LayerPoint>) {
        ctx ?: return
        runCatching {
            val arr = JSONArray()
            for (p in list) {
                arr.put(JSONObject().put("id", p.id).put("n", p.name).put("s", p.sub).put("d", p.district).put("la", p.lat).put("lo", p.lon))
            }
            cacheFile(ctx, kind).writeText(arr.toString(), Charsets.UTF_8)
        }.let {}
    }


    suspend fun load(kind: LayerKind, force: Boolean = false, ctx: android.content.Context? = null): List<LayerPoint> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force) {
            memCache[kind.id]?.takeIf { now - it.first < Net.ttl(kind.ttlMs) }?.let { return@withContext it.second }
            readDisk(ctx, kind, Net.ttl(kind.ttlMs))?.let {
                memCache[kind.id] = now to it
                return@withContext it
            }
        }
        val fetched = runCatching {
            if (kind == LayerKind.PHARMACY) fetchDutyPharmacies() else fetchFromCkan(kind)
        }.onFailure {
            if (kind == LayerKind.PHARMACY) pharmacyStatus.value = "error"
        }.getOrNull()

        if (!fetched.isNullOrEmpty()) {
            memCache[kind.id] = now to fetched
            writeDisk(ctx, kind, fetched)
            return@withContext fetched
        }
        memCache[kind.id]?.second ?: readDisk(ctx, kind, 30L * 24 * 3600_000L) ?: emptyList()
    }

    private fun fetchDutyPharmacies(): List<LayerPoint> {
        val raw = Http.get(DUTY_API, 20_000).trim()
        val root = JSONObject(raw)
        val arr = root.optJSONArray("sonuc") ?: run {
            pharmacyStatus.value = "official_empty"
            return emptyList()
        }
        val out = ArrayList<LayerPoint>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val lat = o.optString("lat").replace(',', '.').toDoubleOrNull() ?: o.optDouble("lat", Double.NaN)
            val lon = o.optString("lon").replace(',', '.').toDoubleOrNull()
                ?: o.optString("lng").replace(',', '.').toDoubleOrNull()
                ?: o.optDouble("lon", o.optDouble("lng", Double.NaN))
            if (!validIstanbul(lat, lon)) continue
            val name = o.optString("name", "").trim().ifBlank { "Nöbetçi Eczane" }
            val district = o.optString("district", "").trim()
            val address = o.optString("address", "").trim()
            val phone = o.optString("phone", "").trim()
            val sub = listOf(address, phone).filter { it.isNotBlank() && !it.equals("null", true) }.joinToString(" · ")
            val id = "${name}_${district}_$i".lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]+"), "_")
            out.add(LayerPoint("pharmacy_$id", name, sub, district, lat, lon))
        }
        pharmacyStatus.value = if (out.isEmpty()) "official_empty" else "ok"
        return out
    }

    private fun fetchFromCkan(kind: LayerKind): List<LayerPoint> {
        val q = URLEncoder.encode(kind.ckanQuery, "UTF-8")
        val search = JSONObject(Http.get("$CKAN/package_search?q=$q&rows=4", 20_000))
        val results = search.optJSONObject("result")?.optJSONArray("results") ?: return emptyList()

        for (i in 0 until results.length()) {
            val pkg = results.getJSONObject(i)
            val resources = pkg.optJSONArray("resources") ?: continue
            for (r in 0 until resources.length()) {
                val res = resources.getJSONObject(r)
                val resId = res.optString("id")
                val active = res.optBoolean("datastore_active", false)
                if (active && resId.isNotBlank()) {
                    val pts = runCatching { parseDatastore(kind, resId) }.getOrNull()
                    if (!pts.isNullOrEmpty()) return pts
                }
            }
            for (r in 0 until resources.length()) {
                val res = resources.getJSONObject(r)
                val url = res.optString("url")
                val fmt = res.optString("format").lowercase(Locale.ROOT)
                if (url.startsWith("https://") && (fmt.contains("geojson") || fmt == "json")) {
                    val pts = runCatching { parseGeoJsonOrJson(kind, url) }.getOrNull()
                    if (!pts.isNullOrEmpty()) return pts
                }
            }
        }
        return emptyList()
    }

    private fun parseDatastore(kind: LayerKind, resId: String): List<LayerPoint> {
        val j = JSONObject(Http.get("$CKAN/datastore_search?resource_id=$resId&limit=600", 20_000))
        val recs = j.optJSONObject("result")?.optJSONArray("records") ?: return emptyList()
        return extractPoints(kind, recs)
    }

    private fun parseGeoJsonOrJson(kind: LayerKind, url: String): List<LayerPoint> {
        val raw = Http.get(url, 20_000).trim()
        if (raw.startsWith("{")) {
            val o = JSONObject(raw)
            val feats = o.optJSONArray("features")
            if (feats != null) return extractFeatures(kind, feats)
            val arr = o.optJSONArray("records") ?: o.optJSONArray("data") ?: return emptyList()
            return extractPoints(kind, arr)
        } else if (raw.startsWith("[")) {
            return extractPoints(kind, JSONArray(raw))
        }
        return emptyList()
    }

    private fun extractFeatures(kind: LayerKind, feats: JSONArray): List<LayerPoint> {
        val out = ArrayList<LayerPoint>(minOf(feats.length(), 600))
        for (i in 0 until minOf(feats.length(), 600)) {
            val f = feats.optJSONObject(i) ?: continue
            val geom = f.optJSONObject("geometry") ?: continue
            val coords = geom.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (!validIstanbul(lat, lon)) continue
            val props = f.optJSONObject("properties") ?: JSONObject()
            val rawDate = pickString(props, DATE_KEYS)
            if (rawDate.isNotBlank() && !Repo.isRecentEnough(rawDate)) continue
            val name = smartName(props, kind)
            val district = smartDistrict(props)
            val sub = smartSub(props, name, district)
            out.add(LayerPoint("${kind.id}_$i", name, sub, district, lat, lon))
        }
        return out
    }

    private fun extractPoints(kind: LayerKind, arr: JSONArray): List<LayerPoint> {
        val out = ArrayList<LayerPoint>(minOf(arr.length(), 600))
        for (i in 0 until minOf(arr.length(), 600)) {
            val o = arr.optJSONObject(i) ?: continue
            val pair = pickCoords(o) ?: continue
            val (lat, lon) = pair
            if (!validIstanbul(lat, lon)) continue
            val rawDate = pickString(o, DATE_KEYS)
            if (rawDate.isNotBlank() && !Repo.isRecentEnough(rawDate)) continue
            val name = smartName(o, kind)
            val district = smartDistrict(o)
            val sub = smartSub(o, name, district)
            out.add(LayerPoint("${kind.id}_$i", name, sub, district, lat, lon))
        }
        return out
    }

    private fun pickCoords(o: JSONObject): Pair<Double, Double>? {
        val latKeys = arrayOf("lat", "latitude", "enlem", "y_koordinat", "LATITUDE", "ENLEM", "Y")
        val lonKeys = arrayOf("lon", "lng", "longitude", "boylam", "x_koordinat", "LONGITUDE", "BOYLAM", "X")
        for (lk in latKeys) {
            if (!o.has(lk)) continue
            val la = o.optString(lk).replace(',', '.').toDoubleOrNull() ?: continue
            for (ok in lonKeys) {
                if (!o.has(ok)) continue
                val lo = o.optString(ok).replace(',', '.').toDoubleOrNull() ?: continue
                if (validIstanbul(la, lo)) return la to lo
            }
        }
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.optString(k)
            if (v.contains("POINT", ignoreCase = true)) {
                val m = POINT_RX.find(v) ?: continue
                val lon = m.groupValues[1].toDoubleOrNull() ?: continue
                val lat = m.groupValues[2].toDoubleOrNull() ?: continue
                if (validIstanbul(lat, lon)) return lat to lon
            }
        }
        return null
    }


    private fun smartName(o: JSONObject, kind: LayerKind): String {
        val exact = pickString(o, NAME_KEYS)
        if (exact.isNotBlank()) return exact
        val hints = arrayOf("name", "ad", "isim", "lokasyon", "location", "wifi", "nokta", "yer", "tesis", "durak", "bayi", "title", "baslik")
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val low = k.lowercase(Locale.ROOT)
            if (low == "_id" || low == "id" || low.contains("lat") || low.contains("lon") || low.contains("coord") || low.contains("geom") || low.contains("enlem") || low.contains("boylam")) continue
            if (hints.any { low.contains(it) }) {
                val v = o.optString(k).trim()
                if (v.length in 2..80 && !v.equals("null", true) && !v.startsWith("POINT", true)) return v
            }
        }
        return kind.shortTitle
    }

    private fun smartSub(o: JSONObject, name: String, district: String): String {
        val parts = ArrayList<String>(3)
        fun addPart(raw: String) {
            val v = raw.trim()
            if (v.length < 2 || v.length > 140) return
            if (v.equals("null", true) || v.equals("none", true) || v == "-" || v.startsWith("POINT", true)) return
            if (v.equals(name, true) || v.equals(district, true)) return
            if (parts.any { it.equals(v, true) || it.contains(v, true) }) return
            parts.add(v)
        }
        val exact = pickString(o, SUB_KEYS)
        if (exact.isNotBlank()) addPart(exact)
        val subHints = arrayOf(
            "adres", "address", "mahalle", "mah_", "neighbourhood", "neighborhood",
            "cadde", "sokak", "street", "bulvar", "mevki", "semt", "bolge", "region",
            "lokasyon_tip", "location_type", "sub_type", "durak_tip", "yer_tip",
            "tip", "type", "kategori", "category", "aciklama", "desc", "detay", "detail",
            "telefon", "phone", "tel", "municipality", "belediye", "kapasite", "capacity",
        )
        val it = o.keys()
        while (it.hasNext() && parts.size < 2) {
            val k = it.next()
            val low = foldKey(k)
            if (low == "_id" || low == "id" || low.contains("lat") || low.contains("lon") || low.contains("coord") || low.contains("geom") || low.contains("enlem") || low.contains("boylam") || low.contains("tarih") || low.contains("date")) continue
            if (subHints.any { low.contains(it) }) {
                addPart(o.optString(k))
            }
        }
        if (parts.isEmpty() && district.isNotBlank()) return district
        return parts.joinToString(" · ")
    }

    private fun smartDistrict(o: JSONObject): String {
        val exact = pickString(o, DISTRICT_KEYS)
        if (exact.isNotBlank()) return exact
        val hints = arrayOf("ilce", "district", "county", "town", "municipality", "belediye")
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val low = foldKey(k)
            if (hints.any { low.contains(it) }) {
                val v = o.optString(k).trim()
                if (v.length in 2..40 && !v.equals("null", true)) return v
            }
        }
        return ""
    }

    /** Normalizes Turkish/ASCII JSON key names so "İLÇE"/"ILCE"/"ilce" and "LOKASYON_TİPİ" all match. */
    private fun foldKey(k: String): String = k.trim()
        .replace('İ', 'i').replace('I', 'i').replace('ı', 'i')
        .replace('Ş', 's').replace('ş', 's')
        .replace('Ğ', 'g').replace('ğ', 'g')
        .replace('Ü', 'u').replace('ü', 'u')
        .replace('Ö', 'o').replace('ö', 'o')
        .replace('Ç', 'c').replace('ç', 'c')
        .lowercase(Locale.ROOT)

    private fun pickString(o: JSONObject, keys: Array<String>): String {
        for (k in keys) {
            val v = o.optString(k).trim()
            if (v.isNotEmpty() && !v.equals("null", ignoreCase = true) && !v.equals("none", ignoreCase = true)) return v
        }
        val foldedKeys = keys.map { foldKey(it) }.toSet()
        val it = o.keys()
        while (it.hasNext()) {
            val rk = it.next()
            if (foldKey(rk) in foldedKeys) {
                val v = o.optString(rk).trim()
                if (v.isNotEmpty() && !v.equals("null", ignoreCase = true) && !v.equals("none", ignoreCase = true)) return v
            }
        }
        return ""
    }

    private fun validIstanbul(lat: Double, lon: Double): Boolean =
        lat in 40.75..41.65 && lon in 27.95..29.95

    fun toPoiSet(kind: LayerKind, list: List<LayerPoint>, focusId: String? = null): PoiSet =
        PoiSet(
            title = kind.title,
            points = list.map { p ->
                Poi(
                    id = p.id,
                    lat = p.lat,
                    lon = p.lon,
                    title = p.name,
                    sub = listOf(p.sub, p.district).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { null },
                    color = kind.color,
                    kind = kind.id,
                )
            },
            focus = focusId,
        )

    private val NAME_KEYS = arrayOf(
        "name", "ad", "adi", "ADI", "NAME", "TESIS_ADI", "DURAK_ADI", "DURAKADI", "TAKSI_DURAGI_ADI",
        "LOKASYON", "LOKASYON_ADI", "LOKASYONADI", "WIFI_ADI", "NOKTA_ADI", "YER_ADI", "ISIM",
        "ECZANE_ADI", "ISTASYON_ADI", "BASLIK", "title", "BAYI_ADI", "KURUM", "OPERATOR", "BOLGE",
    )
    private val DISTRICT_KEYS = arrayOf(
        "district", "ilce", "ILCE", "ILCE_ADI", "ILCEADI", "DISTRICT", "DISTRICT_NAME",
        "county", "COUNTY", "COUNTY_NAME", "TOWN", "TOWN_NAME", "BELEDIYE", "MUNICIPALITY",
    )
    private val SUB_KEYS = arrayOf(
        "address", "adres", "ADRES", "ACIK_ADRES", "ACIKADRES", "ADRES_DETAY", "ADDRESS",
        "LOCATION_ADDRESS", "FULL_ADDRESS", "KOORDINAT_ADRES",
        "MAHALLE", "MAHALLE_ADI", "NEIGHBOURHOOD", "NEIGHBORHOOD", "NEIGHBOURHOOD_NAME",
        "CADDE", "SOKAK", "CADDE_SOKAK", "BULVAR", "MEVKI", "SEMT", "BOLGE",
        "LOCATION_TYPE", "LOCATION_SUB_TYPE", "LOKASYON_TIPI", "LOKASYON_ALT_TIPI",
        "DURAK_TIPI", "YER_TIPI", "ACIKLAMA", "DETAY", "TELEFON", "TEL", "phone", "TUR", "KATEGORI",
    )
    private val DATE_KEYS = arrayOf(
        "TARIH", "GUNCELLEME_TARIHI", "KAYIT_TARIHI", "OLUSTURMA_TARIHI", "date", "updated_at", "tarih",
    )
}
