package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.BusAccident
import com.mmetem55.vardimi.data.City
import com.mmetem55.vardimi.data.FuelTotal
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.RoughRoad
import com.mmetem55.vardimi.data.TopLineUsage
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import com.mmetem55.vardimi.ui.map.rememberLocation
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal fun wx(code: Int): Pair<Int, ImageVector> = when (code) {
    0 -> R.string.wx_clear to Icons.Filled.WbSunny
    1, 2, 3 -> R.string.wx_cloudy to Icons.Filled.Cloud
    45, 48 -> R.string.wx_fog to Icons.Filled.Cloud
    51, 53, 55, 56, 57 -> R.string.wx_drizzle to Icons.Filled.Grain
    61, 63, 65, 66, 67 -> R.string.wx_rain to Icons.Filled.Umbrella
    71, 73, 75, 77, 85, 86 -> R.string.wx_snow to Icons.Filled.AcUnit
    80, 81, 82 -> R.string.wx_showers to Icons.Filled.Umbrella
    95, 96, 99 -> R.string.wx_thunder to Icons.Filled.Thunderstorm
    else -> R.string.wx_cloudy to Icons.Filled.Cloud
}
internal fun aqiBand(i: Int): Pair<Int, Color> = when {
    i <= 50 -> R.string.aq_good to Color(0xFF2E9E5B); i <= 100 -> R.string.aq_moderate to Color(0xFFE5B800); i <= 150 -> R.string.aq_sensitive to Color(0xFFF08A00)
    i <= 200 -> R.string.aq_unhealthy to Color(0xFFE53935); i <= 300 -> R.string.aq_very to Color(0xFF8E3FA8); else -> R.string.aq_hazard to Color(0xFF7E0023)
}

private fun isValidIst(lat: Double, lon: Double) = lat in 40.75..41.65 && lon in 27.95..29.95

/** City data: weather, air quality, reservoirs, İETT summaries and earthquakes. */
@Composable
fun CityScreen(ms: MapState, onBack: () -> Unit, onPoi: (PoiSet) -> Unit = {}) {
    val cs = MaterialTheme.colorScheme; val scope = rememberCoroutineScope()
    val pos by rememberLocation(ms)
    val lat = pos?.first ?: 41.0136; val lon = pos?.second ?: 28.955
    var weather by remember { mutableStateOf<City.Weather?>(null) }
    var air by remember { mutableStateOf<List<City.Air>?>(null) }
    var quakes by remember { mutableStateOf<List<City.Quake>?>(null) }
    var dams by remember { mutableStateOf<City.Dams?>(null) }
    var topLines by remember { mutableStateOf<List<TopLineUsage>>(emptyList()) }
    var busAcc by remember { mutableStateOf<List<BusAccident>>(emptyList()) }
    var roughRoads by remember { mutableStateOf<List<RoughRoad>>(emptyList()) }
    var fuel by remember { mutableStateOf<FuelTotal?>(null) }
    var busy by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }
    suspend fun load(force: Boolean) {
        busy = true
        coroutineScope {
            val w = async { City.weather(lat, lon, force) }
            val a = async { City.air(lat, lon, force) }
            val q = async { City.quakes(force) }
            val d = async { City.dams(force) }
            val t = async { Repo.topLines(force = force) }
            val ac = async { Repo.accidents(force = force) }
            val rr = async { Repo.roughRoads(force = force) }
            val fl = async { Repo.fuelTotal(force = force) }
            weather = w.await(); air = a.await(); quakes = q.await(); dams = d.await()
            topLines = t.await(); busAcc = ac.await(); roughRoads = rr.await(); fuel = fl.await()
        }
        failed = weather == null && air == null && quakes == null && dams == null && topLines.isEmpty() && busAcc.isEmpty() && roughRoads.isEmpty() && fuel == null
        busy = false
    }
    LaunchedEffect(lat.toFloat(), lon.toFloat()) { load(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.menu_city), stringResource(R.string.menu_city_sub), Modifier.padding(top = 8.dp), onBack, trailing = { IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { scope.launch { load(true) } }, busy = busy) })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (failed) Hint(stringResource(R.string.offline_hint))
            // ---- weather
            SectionCard(stringResource(R.string.city_weather)) {
                val w = weather
                if (w == null) Hint(if (busy) "…" else "—") else {
                    val (txt, icon) = wx(w.code)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(icon, null, Modifier.size(44.dp), tint = cs.primary)
                        Column(Modifier.weight(1f)) {
                            Text("${Math.round(w.temp)}°", style = MaterialTheme.typography.displaySmall)
                            Hint(stringResource(txt) + " · " + stringResource(R.string.wx_feels, Math.round(w.feels).toInt()))
                        }
                        Column(horizontalAlignment = Alignment.End) { Hint(stringResource(R.string.wx_wind, Math.round(w.wind).toInt())); Hint(stringResource(R.string.wx_humidity, w.humidity)) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        w.days.drop(1).forEach { d ->
                            val (_, ic) = wx(d.code)
                            Column(Modifier.weight(1f).glassPill(RoundedCornerShape(14.dp), containerColor = cs.surfaceContainerHigh).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(runCatching { SimpleDateFormat("EEE", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(d.date)!!) }.getOrDefault(d.date.takeLast(5)), style = MaterialTheme.typography.labelMedium)
                                Icon(ic, null, Modifier.size(22.dp), tint = cs.primary)
                                Text("${Math.round(d.max)}° / ${Math.round(d.min)}°", style = MaterialTheme.typography.labelMedium)
                                if (d.rain > 0) Hint(stringResource(R.string.pct, d.rain))
                            }
                        }
                    }
                }
            }
            // ---- air quality
            SectionCard(stringResource(R.string.city_air)) {
                val a = air
                if (a == null) Hint(if (busy) "…" else "—") else a.forEach { s ->
                    val band = s.index?.let { aqiBand(it) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(band?.second ?: cs.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                            Text(s.index?.toString() ?: "—", fontWeight = FontWeight.Bold, color = if (band != null) Color.White else cs.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(s.station, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint(listOfNotNull(band?.let { stringResource(it.first) }, s.pollutant?.takeIf { it.isNotBlank() && s.index != null }, s.time, s.district.takeIf { it.isNotBlank() }, "%.1f km".format(Locale.US, s.km)).joinToString(" · "))
                        }
                    }
                }
            }
            // ---- reservoirs
            SectionCard(stringResource(R.string.city_dams)) {
                val d = dams
                if (d == null) Hint(if (busy) "…" else "—") else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("%" + "%.1f".format(Locale.US, d.fill), style = MaterialTheme.typography.displaySmall)
                        d.delta7d?.let { Hint(stringResource(R.string.dams_week, (if (it >= 0) "+" else "") + "%.1f".format(Locale.US, it))) }
                    }
                    LinearProgressIndicator(progress = { (d.fill / 100.0).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                    d.dams.forEach { m ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("%" + "%.1f".format(Locale.US, m.fill), style = MaterialTheme.typography.titleSmall) }
                            LinearProgressIndicator(progress = { (m.fill / 100.0).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), color = if (m.fill < 30) Color(0xFFE53935) else if (m.fill < 50) Color(0xFFF08A00) else cs.primary)
                            Hint(m.volume + " / " + m.capacity)
                        }
                    }
                }
            }
            // ---- İETT en yoğun hatlar
            if (topLines.isNotEmpty()) {
                val maxTrips = topLines.first().trips.coerceAtLeast(1).toFloat()
                SectionCard("İETT En Yoğun Hatlar") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.primary.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.TrendingUp, null, Modifier.size(22.dp), tint = cs.primary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Dünün en çok tercih edilen hatları", style = MaterialTheme.typography.titleSmall)
                            topLines.firstOrNull()?.date?.takeIf { it.isNotBlank() }?.let { Hint(it) }
                        }
                    }
                    topLines.take(10).forEachIndexed { idx, row ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(cs.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
                                }
                                Text(row.hat, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("%,d".format(Locale.forLanguageTag("tr"), row.trips) + " yolculuk", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            LinearProgressIndicator(
                                progress = { (row.trips / maxTrips).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = if (idx < 3) cs.primary else cs.outline
                            )
                        }
                    }
                }
            }
            // ---- İETT saha bildirimleri (kaza ve bozuk satıh)
            if (busAcc.isNotEmpty() || roughRoads.isNotEmpty()) {
                SectionCard("İETT Saha Bildirimleri") {
                    if (busAcc.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE53935).copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Warning, null, Modifier.size(22.dp), tint = Color(0xFFE53935))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Bugünkü kaza bildirimleri", style = MaterialTheme.typography.titleSmall)
                                Hint("${busAcc.size} kayıt")
                            }
                        }
                        busAcc.take(5).forEachIndexed { i, a ->
                            val hasGeo = isValidIst(a.lat, a.lon)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.DirectionsBus, null, Modifier.size(18.dp), tint = Color(0xFFE53935))
                                Column(Modifier.weight(1f)) {
                                    Text(a.type, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Hint(listOfNotNull(a.time.takeIf { it.isNotBlank() }, if (hasGeo) "%.4f, %.4f".format(Locale.US, a.lat, a.lon) else null).joinToString(" · "))
                                }
                                if (hasGeo) {
                                    IconButton(
                                        onClick = {
                                            val p = Poi("acc_$i", a.lat, a.lon, a.type, a.time.ifBlank { null }, 0xFFE53935.toInt(), kind = "accident")
                                            onPoi(PoiSet("Otobüs Kazası", listOf(p), focus = p.id))
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Filled.Map, contentDescription = "Haritada göster", tint = cs.primary, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (roughRoads.isNotEmpty()) {
                        if (busAcc.isNotEmpty()) Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF08A00).copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Construction, null, Modifier.size(22.dp), tint = Color(0xFFF08A00))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Bozuk yol bildirimleri", style = MaterialTheme.typography.titleSmall)
                                Hint("${roughRoads.size} sürücü bildirimi")
                            }
                        }
                        roughRoads.take(6).forEach { r ->
                            val hasGeo = isValidIst(r.lat, r.lon)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.ReportProblem, null, Modifier.size(18.dp), tint = Color(0xFFF08A00))
                                Column(Modifier.weight(1f)) {
                                    Text(r.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Hint(listOfNotNull(
                                        r.door.takeIf { it.isNotBlank() },
                                        r.time.takeIf { it.isNotBlank() },
                                        if (hasGeo) "%.4f, %.4f".format(Locale.US, r.lat, r.lon) else null
                                    ).joinToString(" · "))
                                }
                                if (hasGeo) {
                                    IconButton(
                                        onClick = {
                                            val sub = listOfNotNull(r.door.takeIf { it.isNotBlank() }, r.time.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { null }
                                            val p = Poi("rough_${r.id}", r.lat, r.lon, r.message, sub, 0xFFF08A00.toInt(), kind = "rough_road")
                                            onPoi(PoiSet("Bozuk Yol Bildirimi", listOf(p), focus = p.id))
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Filled.Map, contentDescription = "Haritada göster", tint = cs.primary, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // ---- İETT aylık akaryakıt tüketimi
            fuel?.let { f ->
                SectionCard("İETT Aylık Akaryakıt") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(cs.primary.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.LocalGasStation, null, Modifier.size(24.dp), tint = cs.primary)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("%,.0f L".format(Locale.forLanguageTag("tr"), f.liters), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Hint("Dönem: %02d/%d · Filo toplam tüketimi".format(Locale.US, f.month, f.year))
                        }
                    }
                }
            }
            // ---- earthquakes (en altta)
            SectionCard(stringResource(R.string.city_quakes)) {
                val q = quakes
                if (q == null) Hint(if (busy) "…" else "—") else if (q.isEmpty()) Hint(stringResource(R.string.no_result)) else q.take(15).forEach { e ->
                    val col = when { e.mag >= 4.0 -> Color(0xFFE53935); e.mag >= 3.0 -> Color(0xFFF08A00); else -> cs.outline }
                    val km = Math.round(java.lang.Math.sqrt(Math.pow((e.lat - 41.0136) * 111.0, 2.0) + Math.pow((e.lon - 28.955) * 84.0, 2.0))).toInt()
                    val ago = ((System.currentTimeMillis() - e.time) / 60000).toInt()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(col.copy(alpha = .18f)), contentAlignment = Alignment.Center) { Text("%.1f".format(Locale.US, e.mag), fontWeight = FontWeight.Bold, color = col) }
                        Column(Modifier.weight(1f)) {
                            Text(com.mmetem55.vardimi.data.Tr.nice(e.place), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint((if (ago < 60) stringResource(R.string.ago_min, ago) else if (ago < 1440) stringResource(R.string.ago_hour, ago / 60) else stringResource(R.string.ago_day, ago / 1440)) + " · " + stringResource(R.string.quake_depth, e.depth.toInt()) + " · " + stringResource(R.string.quake_dist, km))
                        }
                    }
                }
            }
            Hint("Kaynaklar: Open-Meteo, dolulukorani.com, İBB Açık Veri Portalı. ${com.mmetem55.vardimi.data.City.QUAKES_ATTRIBUTION}")
        }
    }
}
