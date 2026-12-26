package com.mmetem55.vardimi.ui.map

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Transit

/** Place categories that can be shown on the clean map: every stop or station of one kind. */
enum class Layer(val title: Int, val icon: ImageVector) {
    Bus(R.string.layer_bus, Icons.Filled.DirectionsBus),
    Rail(R.string.menu_rail, Icons.Filled.Subway),
    Park(R.string.menu_park, Icons.Filled.LocalParking),
    Garage(R.string.menu_garage, Icons.Filled.Warehouse),
    Metrobus(R.string.menu_metrobus, Icons.Filled.Train),
    Ferry(R.string.layer_ferry, Icons.Filled.DirectionsBoat),
    Minibus(R.string.menu_minibus, Icons.Filled.AirportShuttle),
    Air(R.string.layer_air, Icons.Filled.Air),
    Quake(R.string.layer_quake, Icons.Filled.Sensors),
    Accident(R.string.layer_accident, Icons.Filled.CarCrash);

    /** Points of this category; null when the data is not available (offline and not cached). */
    suspend fun build(ctx: Context): PoiSet? {
        val name = ctx.getString(title)
        return when (this) {
            Bus -> Repo.stops.value?.takeIf { it.size > 0 }?.let { d -> PoiSet(name, List(d.size) { i ->
                Poi("s${d.codes[i]}", d.lat[i], d.lon[i], com.mmetem55.vardimi.data.Tr.nice(d.names[i]), listOf(d.ilce[i], d.yon[i]).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }, 0xFF1565C0.toInt(), "stop:${d.codes[i]}", "stop")
            }) }
            Air -> com.mmetem55.vardimi.data.City.allAirStations()?.filter { it.lat != 0.0 }?.takeIf { it.isNotEmpty() }?.let { l -> PoiSet(name, l.map { a ->
                val v = a.index; val col = when { v == null -> 0xFF757575; v <= 50 -> 0xFF2E7D32; v <= 100 -> 0xFFF9A825; v <= 150 -> 0xFFEF6C00; else -> 0xFFC62828 }
                Poi("a${a.station}", a.lat, a.lon, a.station, listOfNotNull(v?.let { "AQI $it" }, a.pollutant, a.district.takeIf { it.isNotBlank() }).joinToString(" · "), col.toInt(), kind = "air")
            }) }
            Quake -> com.mmetem55.vardimi.data.City.quakes()?.takeIf { it.isNotEmpty() }?.let { l -> PoiSet(name, l.map { q ->
                val col = if (q.mag >= 5) 0xFFC62828 else if (q.mag >= 4) 0xFFEF6C00 else 0xFFF9A825
                Poi("q${q.id}", q.lat, q.lon, "M" + "%.1f".format(java.util.Locale.US, q.mag) + " " + q.place, "${q.depth} km", col.toInt(), kind = "quake")
            }) }
            Rail -> {
                if (!Transit.ready.value) Transit.load(ctx)
                val metro = Extra.railStations().orEmpty().map { Poi("s${it.id}", it.lat, it.lon, it.name, it.line, 0xFF3D6FE0.toInt(), "rail:${it.id}", "rail") }
                val tcdd = Transit.stopsOf("r").map { Poi("t${it.id}", it.lat, it.lon, Transit.label(it), Transit.index[it.id].orEmpty().map { e -> e.first.name }.distinct().joinToString(" · "), Transit.RAIL_COLOR, "tstop:${it.id}", "rail") }
                (metro + tcdd).takeIf { it.isNotEmpty() }?.let { PoiSet(name, it) }
            }
            Park -> Extra.parks()?.let { l -> PoiSet(name, l.map { p ->
                val col = if (!p.open) 0xFF757575 else if (p.empty > 0) 0xFF2E7D32 else 0xFFC62828
                Poi("p${p.id}", p.lat, p.lon, p.name, (if (p.open) "${p.empty} / ${p.capacity} " + ctx.getString(R.string.free_short) else ctx.getString(R.string.closed)) + " · " + p.district, col.toInt(), kind = "park")
            }) }
            Garage -> Extra.garages()?.let { l -> PoiSet(name, l.map { Poi("g${it.code}${it.name}", it.lat, it.lon, it.name, it.code, 0xFF3D6FE0.toInt(), kind = "garage") }) }
            Metrobus -> Repo.metrobusByDir().stops.values.flatten().distinctBy { it.code }.takeIf { it.isNotEmpty() }?.let { l ->
                PoiSet(name, l.map { Poi("m${it.code}", it.lat, it.lon, it.name, it.lines.joinToString(" · "), 0xFFE53935.toInt(), "mstop:${it.code}", "stop") }) }
            Accident -> {
                val english = ctx.resources.configuration.locales[0].language != "tr"
                val basePts = Extra.trafficEvents().orEmpty()
                    .filter { Repo.isRecentEnough(it.time) }
                    .sortedByDescending { it.kind.ordinal }
                    .map { e ->
                        val (label, color, glyph) = when (e.kind) {
                            Extra.EventKind.Accident -> Triple(R.string.event_accident, 0xFFC62828, "accident")
                            Extra.EventKind.Breakdown -> Triple(R.string.event_breakdown, 0xFFF9A825, "breakdown")
                            Extra.EventKind.Work -> Triple(R.string.event_work, 0xFFEF6C00, "work")
                            Extra.EventKind.Other -> Triple(R.string.event_other, 0xFF546E7A, "notice")
                        }
                        val text = if (english && e.textEn.isNotBlank()) e.textEn else e.text
                        Poi("k${e.id}", e.lat, e.lon, ctx.getString(label), listOf(text, e.time).filter { it.isNotBlank() }.joinToString("\n"), color.toInt(), kind = glyph)
                    }
                val busAccPts = Repo.accidents().mapIndexedNotNull { i, a ->
                    if (!(a.lat in 40.75..41.65 && a.lon in 27.95..29.95)) null
                    else Poi("ia$i", a.lat, a.lon, a.type, a.time.ifBlank { null }, 0xFFD32F2F.toInt(), kind = "accident")
                }
                val roughPts = Repo.roughRoads().mapNotNull { r ->
                    if (!(r.lat in 40.75..41.65 && r.lon in 27.95..29.95)) null
                    else Poi("ir${r.id}", r.lat, r.lon, r.message, listOfNotNull(r.door.takeIf { it.isNotBlank() }, r.time.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null }, 0xFFF08A00.toInt(), kind = "rough_road")
                }
                (roughPts + basePts + busAccPts).takeIf { it.isNotEmpty() }?.let { PoiSet(name, it) }
            }
            Ferry -> transit(ctx, "f", name, 0xFF0097A7.toInt())
            Minibus -> transit(ctx, "b", name, 0xFFF9A825.toInt())
        }
    }

    private suspend fun transit(ctx: Context, mode: String, name: String, color: Int): PoiSet? {
        if (!Transit.ready.value) Transit.load(ctx)
        val l = Transit.stopsOf(mode).takeIf { it.isNotEmpty() } ?: return null
        return PoiSet(name, l.map { Poi("t${it.id}", it.lat, it.lon, Transit.label(it), null, color, "tstop:${it.id}", if (mode == "f") "ferry" else "minibus") })
    }
}
