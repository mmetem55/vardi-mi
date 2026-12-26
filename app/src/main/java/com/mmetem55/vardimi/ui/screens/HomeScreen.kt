package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import kotlinx.coroutines.async
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.data.City
import org.maplibre.android.geometry.LatLng
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Traffic
import com.mmetem55.vardimi.system.S
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.PillChip
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.Tile
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.components.stopMeta
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.lastLocation
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StopHit(val idx: Int, val meters: Int)

fun fmtDist(m: Int) = if (m < 1000) "$m m" else "%.1f km".format(m / 1000.0)

/** Home: one search box for lines and stops, quick actions, favourites, nearby stops, recent searches, latest announcements. */
@Composable
fun HomeScreen(
    ms: MapState, onLine: (String) -> Unit, onStop: (Int) -> Unit, onPlan: () -> Unit, onLines: () -> Unit,
    onStops: () -> Unit, onTraffic: () -> Unit, onNews: () -> Unit, onMetrobus: () -> Unit = {}, onRail: () -> Unit = {}, onMinibus: () -> Unit = {},
    onFerry: () -> Unit = {}, onPark: () -> Unit = {}, onCity: () -> Unit = {},
    onPlace: (com.mmetem55.vardimi.data.Places.Place) -> Unit = {}, onRoute: (com.mmetem55.vardimi.data.Places.Place) -> Unit = {},
    onPoi: (com.mmetem55.vardimi.ui.map.PoiSet) -> Unit = {},
    onRailLine: (Int) -> Unit = {},
    onRailStation: (Int) -> Unit = {},
    onTransitLine: (String) -> Unit = {},
    onTransitStop: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val hats by Repo.hats.collectAsState(); val db by Repo.stops.collectAsState()
    val favL by Repo.favLines.collectAsState(); val favS by Repo.favStops.collectAsState()
    val recents by Repo.recents.collectAsState(); val tIndex by Traffic.index.collectAsState(); val tSides by Traffic.sides.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val key = trLower(q.trim())

    val hatHits = remember(hats, key) {
        if (key.isEmpty()) emptyList() else {
            val starts = hats.filter { trLower(it.code).startsWith(key) }
            (starts + hats.filter { it !in starts && (trLower(it.code).contains(key) || trLower(it.name).contains(key)) }).take(6)
        }
    }
    var stopHits by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(db, key) {
        val d = db
        stopHits = if (d == null || key.length < 2) emptyList() else withContext(Dispatchers.Default) {
            val out = ArrayList<Int>()
            for (i in 0 until d.size) if (trLower(d.names[i]).contains(key) || d.codes[i].toString().startsWith(key)) { out += i; if (out.size >= 6) break }
            out
        }
    }

    val vehicleHits by produceState<List<com.mmetem55.vardimi.data.Vehicle>>(emptyList(), key) {
        val norm = key.replace(" ", "").replace("-", "")
        value = if (norm.length < 3 || !norm.any { it.isDigit() }) emptyList() else {
            kotlinx.coroutines.delay(180)
            val vs = runCatching { Repo.fleet(maxAgeMs = 15 * 60_000L).vehicles }.getOrDefault(emptyList())
            vs.filter { v ->
                val d = trLower(v.door).replace(" ", "").replace("-", "")
                val p = trLower(v.plate.orEmpty()).replace(" ", "").replace("-", "")
                d.contains(norm) || p.contains(norm)
            }.take(5)
        }
    }

    val railLineHits by produceState<List<com.mmetem55.vardimi.data.Extra.RailLine>>(emptyList(), key) {
        value = if (key.length < 2) emptyList() else runCatching {
            com.mmetem55.vardimi.data.Extra.railLines(preferStored = true).orEmpty()
                .filter { trLower(it.name).contains(key) || trLower(it.desc).contains(key) }
                .take(4)
        }.getOrDefault(emptyList())
    }
    val railStationHits by produceState<List<com.mmetem55.vardimi.data.Extra.RailStation>>(emptyList(), key) {
        value = if (key.length < 2) emptyList() else runCatching {
            com.mmetem55.vardimi.data.Extra.railStations(preferStored = true).orEmpty()
                .filter { trLower(it.name).contains(key) || trLower(it.line).contains(key) }
                .distinctBy { it.name + it.line }
                .take(5)
        }.getOrDefault(emptyList())
    }
    val transitLineHits by produceState<List<com.mmetem55.vardimi.data.Transit.Route>>(emptyList(), key) {
        value = if (key.length < 2) emptyList() else withContext(Dispatchers.Default) {
            runCatching { com.mmetem55.vardimi.data.Transit.load(ctx) }
            com.mmetem55.vardimi.data.Transit.routes
                .filter { trLower(it.name).contains(key) || trLower(it.title).contains(key) || trLower(it.no).contains(key) }
                .take(6)
        }
    }
    val transitStopHits by produceState<List<Pair<String, com.mmetem55.vardimi.data.Transit.Stop>>>(emptyList(), key) {
        value = if (key.length < 2) emptyList() else withContext(Dispatchers.Default) {
            runCatching { com.mmetem55.vardimi.data.Transit.load(ctx) }
            val out = ArrayList<Pair<String, com.mmetem55.vardimi.data.Transit.Stop>>()
            for (mode in listOf("r", "f", "b")) {
                com.mmetem55.vardimi.data.Transit.stopsOf(mode)
                    .filter { trLower(com.mmetem55.vardimi.data.Transit.label(it)).contains(key) }
                    .take(3)
                    .forEach { out.add(mode to it) }
            }
            out
        }
    }

    val me = remember { ms.user ?: lastLocation(ctx) }
    // lines and bus stops have their own sections above; this one is everything else in the city
    val placeHits by produceState<List<com.mmetem55.vardimi.data.Places.Place>>(emptyList(), key) {
        value = if (key.length < 3) emptyList() else {
            kotlinx.coroutines.delay(150)
            com.mmetem55.vardimi.data.Places.localAll(ctx, q, me?.let { it.latitude to it.longitude }).filter { it.kind != "stop" }.take(12)
        }
    }
    var nearby by remember { mutableStateOf<List<StopHit>>(emptyList()) }
    LaunchedEffect(db) {
        val d = db ?: return@LaunchedEffect; val p = me ?: return@LaunchedEffect
        nearby = withContext(Dispatchers.Default) {
            Native.nearest(p.latitude, p.longitude, 3).map { i ->
                val x = Math.toRadians(d.lon[i] - p.longitude) * Math.cos(Math.toRadians(p.latitude)); val y = Math.toRadians(d.lat[i] - p.latitude)
                StopHit(i, (Math.sqrt(x * x + y * y) * 6371000).toInt())
            }
        }
    }
    val news by produceState<List<com.mmetem55.vardimi.data.Announcement>?>(null) { value = runCatching { Repo.announcements() }.getOrNull() }

    val ust by com.mmetem55.vardimi.system.AppUpdate.state.collectAsState()
    val specialDay = remember { com.mmetem55.vardimi.data.SpecialDays.today() }
    val railNewsForDay by produceState<List<com.mmetem55.vardimi.data.Extra.RailNews>>(emptyList(), specialDay?.id) {
        if (specialDay != null) value = runCatching { com.mmetem55.vardimi.data.Extra.railAnnouncements() }.getOrDefault(emptyList())
    }
    val freeStatus = remember(specialDay?.id, news, railNewsForDay) {
        specialDay?.let { com.mmetem55.vardimi.data.SpecialDays.detectFreeTransit(it, news ?: emptyList(), railNewsForDay) }
            ?: com.mmetem55.vardimi.data.SpecialDays.FreeStatus.UNKNOWN
    }
    val freeBadge = remember(freeStatus) { com.mmetem55.vardimi.data.SpecialDays.freeTransitBadge(freeStatus) }
    val baseGreet = stringResource(when (Calendar.getInstance(Repo.IST).get(Calendar.HOUR_OF_DAY)) { in 5..11 -> R.string.greet_morning; in 12..17 -> R.string.greet_afternoon; in 18..21 -> R.string.greet_evening; else -> R.string.greet_night })
    val greet = specialDay?.heroGreeting ?: baseGreet
    val heroStart = specialDay?.let { androidx.compose.ui.graphics.Color(it.bgColor) } ?: cs.primaryContainer
    val heroOn = specialDay?.let { androidx.compose.ui.graphics.Color(it.onBgColor) } ?: cs.onPrimaryContainer
    val heroTint = specialDay?.let { androidx.compose.ui.graphics.Color(it.onBgColor) } ?: cs.primary

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(key = "hero") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(Brush.verticalGradient(listOf(heroStart, cs.surface))).statusBarsPadding().padding(20.dp, 16.dp, 20.dp, 22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_bus_mono), null, Modifier.size(44.dp), tint = heroTint)
                    Column(Modifier.weight(1f)) {
                        Text(greet, style = MaterialTheme.typography.labelLarge, color = heroOn.copy(alpha = .85f))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = heroOn)
                        if (freeBadge != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                freeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = heroOn,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(heroOn.copy(alpha = 0.18f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    tIndex?.let { ti -> TrafficTile(ti, tSides, onTraffic) }
                }
                SearchField(q, { q = it }, stringResource(R.string.search_all))
            }
        }

        if (ust is com.mmetem55.vardimi.system.AppUpdate.State.Available || ust is com.mmetem55.vardimi.system.AppUpdate.State.Ready || ust is com.mmetem55.vardimi.system.AppUpdate.State.Downloading || ust is com.mmetem55.vardimi.system.AppUpdate.State.NeedPermission)
            item(key = "upd") { com.mmetem55.vardimi.ui.components.UpdateBanner() }

        if (key.isNotEmpty()) {
            if (hatHits.isEmpty() && stopHits.isEmpty() && placeHits.isEmpty() && vehicleHits.isEmpty() && railLineHits.isEmpty() && railStationHits.isEmpty() && transitLineHits.isEmpty() && transitStopHits.isEmpty()) item(key = "none") { Box(Modifier.padding(horizontal = 20.dp)) { Hint(stringResource(R.string.no_result)) } }
            if (vehicleHits.isNotEmpty()) item(key = "vl") { SectionTitle("Canlı Araçlar", Modifier.padding(horizontal = 16.dp)) }
            items(vehicleHits, key = { "v_${it.door}_${it.plate}" }) { v ->
                val sub = listOfNotNull(
                    v.plate?.takeIf { it.isNotBlank() },
                    v.hat?.takeIf { it.isNotBlank() }?.let { "Hat $it" },
                    v.time.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                CompactRow(
                    badge = null,
                    title = v.door,
                    subtitle = sub,
                    onClick = {
                        val h = v.hat?.takeIf { it.isNotBlank() }
                        if (h != null) onLine(h)
                        else {
                            val dirTxt = listOfNotNull(
                                v.plate?.takeIf { it.isNotBlank() },
                                v.yon?.takeIf { it.isNotBlank() }?.let { if (it == "G") "Gidiş" else if (it == "D") "Dönüş" else it },
                                v.dest?.takeIf { it.isNotBlank() }?.let { "→ $it" },
                                v.time.takeIf { it.isNotBlank() }
                            ).joinToString(" · ").ifBlank { null }
                            val p = com.mmetem55.vardimi.ui.map.Poi(
                                id = "veh_${v.door}",
                                lat = v.lat,
                                lon = v.lon,
                                title = v.door,
                                sub = dirTxt,
                                color = 0xFF1565C0.toInt(),
                                kind = "vehicle",
                            )
                            onPoi(com.mmetem55.vardimi.ui.map.PoiSet(v.door, listOf(p), focus = p.id))
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    badgeContent = {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(cs.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.DirectionsBus, null, Modifier.size(19.dp), tint = cs.primary)
                        }
                    },
                )
            }
            if (railLineHits.isNotEmpty() || railStationHits.isNotEmpty()) item(key = "rl_hdr") { SectionTitle("Raylı Sistem", Modifier.padding(horizontal = 16.dp)) }
            items(railLineHits, key = { "rl_${it.id}" }) { r ->
                CompactRow(
                    badge = null,
                    title = r.name,
                    subtitle = r.desc,
                    onClick = { onRailLine(r.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    badgeContent = {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF3D6FE0).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Subway, null, Modifier.size(19.dp), tint = Color(0xFF3D6FE0))
                        }
                    },
                )
            }
            items(railStationHits, key = { "rs_${it.id}" }) { s ->
                CompactRow(
                    badge = null,
                    title = s.name,
                    subtitle = s.line,
                    onClick = { onRailStation(s.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    badgeContent = {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF00695C).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Train, null, Modifier.size(19.dp), tint = Color(0xFF00695C))
                        }
                    },
                )
            }
            if (transitLineHits.isNotEmpty() || transitStopHits.isNotEmpty()) item(key = "tr_hdr") { SectionTitle("Vapur, Marmaray ve Minibüs", Modifier.padding(horizontal = 16.dp)) }
            items(transitLineHits, key = { "tl_${it.id}" }) { t ->
                val (ic, col) = when (t.mode) {
                    "f" -> Icons.Filled.DirectionsBoat to Color(0xFF0097A7)
                    "r" -> Icons.Filled.Train to Color(0xFF00695C)
                    else -> Icons.Filled.AirportShuttle to Color(0xFFF9A825)
                }
                CompactRow(
                    badge = null,
                    title = t.title,
                    subtitle = listOf(t.badge, t.subtitle).filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { onTransitLine(t.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    badgeContent = {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(col.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(ic, null, Modifier.size(19.dp), tint = col)
                        }
                    },
                )
            }
            items(transitStopHits, key = { "ts_${it.first}_${it.second.id}" }) { (mode, st) ->
                val (ic, col, lbl) = when (mode) {
                    "f" -> Triple(Icons.Filled.DirectionsBoat, Color(0xFF0097A7), "İskele")
                    "r" -> Triple(Icons.Filled.Train, Color(0xFF00695C), "İstasyon")
                    else -> Triple(Icons.Filled.AirportShuttle, Color(0xFFF9A825), "Minibüs Durağı")
                }
                CompactRow(
                    badge = null,
                    title = com.mmetem55.vardimi.data.Transit.label(st),
                    subtitle = lbl,
                    onClick = { onTransitStop(st.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    badgeContent = {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(col.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(ic, null, Modifier.size(19.dp), tint = col)
                        }
                    },
                )
            }
            if (hatHits.isNotEmpty()) item(key = "hl") { SectionTitle(stringResource(R.string.tab_lines), Modifier.padding(horizontal = 16.dp)) }
            items(hatHits, key = { "h" + it.code }) { h ->
                CompactRow(h.code, h.name, "%.1f km · ${h.tarife}".format(h.km), { Repo.addRecent("L:${h.code}"); onLine(h.code) }, Modifier.padding(horizontal = 16.dp),
                    trailing = { StarButton(h.code in favL) { Repo.toggleFavLine(h.code) } })
            }
            if (stopHits.isNotEmpty()) item(key = "sl") { SectionTitle(stringResource(R.string.tab_stops), Modifier.padding(horizontal = 16.dp)) }
            items(stopHits, key = { "s" + it }) { i ->
                val d = db!!
                CompactRow(null, d.names[i], stopMeta(d.ilce[i], d.yon[i], d.codes[i]), { Repo.addRecent("S:${d.codes[i]}"); onStop(d.codes[i]) }, Modifier.padding(horizontal = 16.dp), stop = true,
                    trailing = { StarButton(d.codes[i].toString() in favS) { Repo.toggleFavStop(d.codes[i]) } })
            }
            if (placeHits.isNotEmpty()) item(key = "pl") { SectionTitle(stringResource(R.string.tab_places), Modifier.padding(horizontal = 16.dp)) }
            items(placeHits.size, key = { "p$it" }) { n ->
                val p = placeHits[n]
                CompactRow(null, p.name, p.sub.ifBlank { null }, { onPlace(p) }, Modifier.padding(horizontal = 16.dp), badgeContent = { PlaceIcon(p.kind) },
                    trailing = { androidx.compose.material3.IconButton({ onRoute(p) }) { Icon(Icons.Filled.Directions, stringResource(R.string.tile_plan), tint = cs.primary) } })
            }
            return@LazyColumn
        }

        item(key = "tiles") {
            // one swipeable strip: the everyday actions first, then every transport mode and city service
            androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Tile(Icons.Filled.NearMe, stringResource(R.string.tile_nearby), onStops, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.Directions, stringResource(R.string.tile_plan), onPlan, Modifier.width(86.dp), accent = true) }
                item { Tile(Icons.Filled.DirectionsBus, stringResource(R.string.tab_lines), onLines, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.Traffic, stringResource(R.string.traffic), onTraffic, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.Train, stringResource(R.string.tile_metrobus), onMetrobus, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.Subway, stringResource(R.string.tile_rail), onRail, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.AirportShuttle, stringResource(R.string.menu_minibus), onMinibus, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.DirectionsBoat, stringResource(R.string.tile_ferry), onFerry, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.LocalParking, stringResource(R.string.tile_park), onPark, Modifier.width(86.dp)) }
                item { Tile(Icons.Filled.LocationCity, stringResource(R.string.tile_city), onCity, Modifier.width(86.dp)) }
            }
        }

        item(key = "city") { CitySummary(me, onCity, onPark) }

        if (favL.isNotEmpty() || favS.isNotEmpty()) item(key = "favs") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.favorites), Modifier.padding(horizontal = 20.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favL.toList().sorted(), key = { "fl$it" }) { c -> PillChip(Repo.hat(c)?.name?.substringBefore(" - ") ?: c, { onLine(c) }, badge = c) }
                    items(favS.toList(), key = { "fs$it" }) { c -> PillChip(db?.let { d -> d.indexOf(c.toInt()).takeIf { it >= 0 }?.let { d.names[it] } } ?: c, { onStop(c.toInt()) }) }
                }
            }
        }

        if (nearby.isNotEmpty() && db != null) {
            item(key = "nh") { SectionTitle(stringResource(R.string.nearby), Modifier.padding(horizontal = 20.dp), trailing = { TextButton(onStops) { Text(stringResource(R.string.show_all_short)) } }) }
            items(nearby, key = { "n" + it.idx }) { n ->
                val d = db!!
                CompactRow(null, d.names[n.idx], listOf(d.yon[n.idx].takeIf { it.isNotBlank() }?.let { S(R.string.toward, it) }, Repo.linesAt(d.codes[n.idx]).take(6).joinToString(" · ").ifBlank { null }).filterNotNull().joinToString("  ·  ").ifBlank { d.ilce[n.idx] }, { Repo.addRecent("S:${d.codes[n.idx]}"); onStop(d.codes[n.idx]) }, Modifier.padding(horizontal = 16.dp), stop = true,
                    trailing = { Text(fmtDist(n.meters), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant) })
            }
        }

        if (recents.isNotEmpty()) item(key = "recent") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.recent), Modifier.padding(horizontal = 20.dp), trailing = { TextButton({ Repo.clearRecents() }) { Text(stringResource(R.string.clear)) } })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recents, key = { it }) { r ->
                        val code = r.substring(2)
                        if (r.startsWith("L:")) PillChip(Repo.hat(code)?.name?.substringBefore(" - ") ?: code, { onLine(code) }, badge = code)
                        else PillChip(db?.let { d -> d.indexOf(code.toInt()).takeIf { it >= 0 }?.let { d.names[it] } } ?: code, { onStop(code.toInt()) })
                    }
                }
            }
        }

        news?.take(3)?.takeIf { it.isNotEmpty() }?.let { list ->
            item(key = "nwh") { SectionTitle(stringResource(R.string.tab_news), Modifier.padding(horizontal = 20.dp), trailing = { TextButton(onNews) { Text(stringResource(R.string.show_all_short)) } }) }
            items(list, key = { "nw${it.hat}${it.time}${it.msg.hashCode()}" }) { a ->
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLow).clickable { onLine(a.hat) }.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Monogram(a.hat, large = false)
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.msg, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}


/** Compact city card: weather, nearest air-quality reading, latest earthquake, and the two nearest car parks with free spaces. */
@Composable
private fun CitySummary(me: LatLng?, onCity: () -> Unit, onPark: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val lat = me?.latitude ?: 41.0136; val lon = me?.longitude ?: 28.955
    var weather by remember { mutableStateOf<City.Weather?>(null) }
    var air by remember { mutableStateOf<City.Air?>(null) }
    var quake by remember { mutableStateOf<City.Quake?>(null) }
    var parks by remember { mutableStateOf<List<Extra.Park>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(lat.toFloat(), lon.toFloat()) {
        kotlinx.coroutines.coroutineScope {
            val w = async { City.weather(lat, lon) }; val a = async { City.air(lat, lon) }; val q = async { City.quakes() }; val p = async { Extra.parks() }
            weather = w.await(); air = a.await()?.firstOrNull { it.index != null }; quake = q.await()?.maxByOrNull { it.time }
            parks = p.await().orEmpty().filter { it.open && it.empty > 0 }.sortedBy { dist(lat, lon, it.lat, it.lon) }.take(2)
        }
        loading = false
    }
    if (loading && weather == null && air == null && quake == null && parks.isEmpty()) { CitySkeleton(); return }
    if (weather == null && air == null && quake == null && parks.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cs.surfaceContainerLow).clickable(onClick = onCity).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            weather?.let { w -> val (txt, icon) = wx(w.code); CityCell(Modifier.weight(1.3f), icon, "${Math.round(w.temp)}°", stringResource(txt)) }
            air?.let { a -> val band = a.index?.let { aqiBand(it) }; CityCell(Modifier.weight(1.2f), Icons.Filled.Air, "${a.index}", band?.let { stringResource(it.first) } ?: "", band?.second) }
            quake?.let { q -> CityCell(Modifier.weight(1f), Icons.Filled.Sensors, "%.1f".format(java.util.Locale.US, q.mag), stringResource(R.string.home_quake)) }
        }
        if (parks.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onPark), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_parks), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant); Text(stringResource(R.string.show_all_short), style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
            parks.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.LocalParking, null, Modifier.size(18.dp), tint = cs.tertiary)
                    Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.empty}", style = MaterialTheme.typography.titleSmall, color = cs.primary); Text(fmtDist(dist(lat, lon, p.lat, p.lon)), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun CityCell(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, tint: androidx.compose.ui.graphics.Color? = null) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint ?: cs.primary)
        Column { Text(value, style = MaterialTheme.typography.titleMedium); Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Placeholder with the same shape as the city card, pulsing until the data arrives, so the home screen never looks empty. */
@Composable
private fun CitySkeleton() {
    val cs = MaterialTheme.colorScheme
    val a by androidx.compose.animation.core.rememberInfiniteTransition(label = "sk").animateFloat(.35f, .85f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cs.surfaceContainerLow).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1.3f, 1.2f, 1f).forEach { w -> Box(Modifier.weight(w).height(46.dp).clip(RoundedCornerShape(14.dp)).background(cs.surfaceContainerHigh.copy(alpha = a))) }
        }
        repeat(2) { Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(9.dp)).background(cs.surfaceContainerHigh.copy(alpha = a))) }
    }
}

/** City traffic in the header: value on top and label below like the other home tiles, one column per side. */
@Composable
private fun TrafficTile(city: Int, sides: Pair<Int, Int>?, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    @Composable
    fun value(v: Int, label: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val color = when { v < 30 -> androidx.compose.ui.graphics.Color(0xFF2E9E5B); v < 60 -> androidx.compose.ui.graphics.Color(0xFFE09600); else -> androidx.compose.ui.graphics.Color(0xFFE53935) }
        Text("%$v", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
    }
    Row(Modifier.clip(RoundedCornerShape(18.dp)).background(cs.surface.copy(alpha = .75f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.Traffic, stringResource(R.string.chip_traffic), Modifier.size(20.dp), tint = cs.primary)
        if (sides == null) value(city, stringResource(R.string.chip_traffic)) else {
            value(sides.first, stringResource(R.string.traffic_europe))
            Box(Modifier.size(1.dp, 26.dp).background(cs.outlineVariant))
            value(sides.second, stringResource(R.string.traffic_asia))
        }
    }
}
