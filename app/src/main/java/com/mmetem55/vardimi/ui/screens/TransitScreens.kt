package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import com.mmetem55.vardimi.ui.components.glassCard
import com.mmetem55.vardimi.data.Departure
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.DirOption
import com.mmetem55.vardimi.ui.components.StatBox
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.data.Transit
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.components.Segmented
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import com.mmetem55.vardimi.ui.map.rememberLocation

private fun title(s: String) = Tr.nice(s)

/** Transit / dolmuş ("b") or ferry ("f") lines, stops and a direct-connection planner (İBB open-data timetables). */
@Composable
fun TransitScreen(ms: MapState, mode: String, onBack: () -> Unit, onLine: (String) -> Unit, onStop: (String) -> Unit) {
    val ctx = LocalContext.current
    val ready by Transit.ready.collectAsState()
    LaunchedEffect(Unit) { Transit.load(ctx) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val pos = me(ms)
    val ferry = mode == "f"
    val titleRes = if (ferry) R.string.menu_ferry else R.string.menu_minibus
    val tabs = listOf(0 to stringResource(R.string.mb_lines), 1 to stringResource(if (ferry) R.string.mb_piers else R.string.mb_stops), 2 to stringResource(R.string.mb_plan))
    val lines = remember(ready, q) { if (!ready) null else { val k = trLower(q.trim()); Transit.routes(mode).filter { k.isEmpty() || trLower(it.title).contains(k) || trLower(it.subtitle).contains(k) || trLower(it.no).startsWith(k) } } }
    val stops = remember(ready, q, pos, tab) {
        if (!ready || tab != 1) null else {
            val k = trLower(q.trim()); val all = Transit.stopsOf(mode)
            if (k.length >= 2) all.filter { trLower(it.name).contains(k) }.take(150)
            else pos?.let { p -> all.sortedBy { dist(p.first, p.second, it.lat, it.lon) }.take(60) } ?: all.take(60)
        }
    }
    val switch: @Composable () -> Unit = { Segmented(tabs, tab, { tab = it; q = "" }) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when (tab) {
            0 -> ListPage(stringResource(titleRes), stringResource(R.string.mb_note), onBack, lines, { it.id + it.name }, stringResource(R.string.search_minibus), q, { q = it }, header = switch) { r ->
                CompactRow(r.badge, title(r.title), r.subtitle.takeIf { it.isNotBlank() }?.let { title(it) }, { onLine(r.id) }, trailing = { val f by Repo.favMisc.collectAsState(); StarButton("ML:${r.id}" in f) { Repo.toggleFav("ML:${r.id}") } })
            }
            1 -> ListPage(stringResource(titleRes), stringResource(R.string.mb_note), onBack, stops, { it.id }, stringResource(R.string.search_stops), q, { q = it }, header = switch) { s ->
                CompactRow(null, Transit.label(s), stringResource(R.string.mb_lines_count, Transit.index[s.id]?.map { it.first.id }?.distinct()?.size ?: 0), { onStop(s.id) }, stop = true,
                    trailing = { Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) }); val f by Repo.favMisc.collectAsState(); StarButton("MS:${s.id}" in f) { Repo.toggleFav("MS:${s.id}") } })
            }
            else -> TransitPlanner(ms, mode, onBack, switch, onLine)
        }
    }
}

/** Google-Maps-style direct connections: pick two places, get lines with walking, riding time and the next departures. */
@Composable
private fun TransitPlanner(ms: MapState, mode: String, onBack: () -> Unit, switch: @Composable () -> Unit, onLine: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ready by Transit.ready.collectAsState()
    var from by remember { mutableStateOf<Place?>(null) }; var to by remember { mutableStateOf<Place?>(null) }
    var picking by remember { mutableIntStateOf(0) }
    val extra = remember(ready) { Transit.stopsOf(mode).map { Place(Transit.label(it), it.lat, it.lon) } }
    val plans = remember(from, to, ready) { val f = from; val t = to; if (!ready || f == null || t == null) null else Transit.plan(f.lat, f.lon, t.lat, t.lon, mode) }
    val day = Repo.dayType(); val now = Repo.nowMinutes()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(if (mode == "f") R.string.menu_ferry else R.string.menu_minibus), stringResource(R.string.mb_note), Modifier.padding(top = 8.dp), onBack)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            switch()
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceField(androidx.compose.material.icons.Icons.Filled.TripOrigin, from?.name, stringResource(R.string.from_where)) { picking = 1 }
                        PlaceField(androidx.compose.material.icons.Icons.Filled.Place, to?.name, stringResource(R.string.to_where)) { picking = 2 }
                    }
                    IconButton({ val a = from; from = to; to = a }) { Icon(androidx.compose.material.icons.Icons.Filled.SwapVert, stringResource(R.string.swap)) }
                }
            }
        }
        when {
            plans == null -> Box(Modifier.padding(24.dp)) { Hint(stringResource(R.string.plan_empty)) }
            plans.isEmpty() -> Box(Modifier.padding(24.dp)) { Hint(stringResource(R.string.plan_none)) }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 20.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(plans.size, key = { "p$it" }) { i ->
                    val p = plans[i]; val d = p.route.dirs[p.dirIdx]
                    val walkMin = (p.walk / 80)
                    val times = Transit.nextAt(d, p.from, day, now + walkMin)
                    Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow).clickable { onLine(p.route.id) }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Monogram(p.route.badge, large = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title(p.route.title), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint(Transit.stops[d.stops[p.from]]?.let { Transit.label(it) } + " → " + Transit.stops[d.stops[p.to]]?.let { Transit.label(it) })
                            Hint(stringResource(R.string.walk) + " " + fmtDist(p.walk) + " · " + p.ride + " " + stringResource(R.string.min_short))
                            Text(times.joinToString("  ") { Transit.fmt(it) }, style = MaterialTheme.typography.bodyMedium, color = cs.primary, fontWeight = FontWeight.Medium)
                        }
                        times.firstOrNull()?.let { t -> Column(horizontalAlignment = Alignment.End) { Text("${(t - now).coerceAtLeast(0)}", style = MaterialTheme.typography.titleLarge, color = cs.primary); Hint(stringResource(R.string.min_short)) } }
                    }
                }
            }
        }
    }
    if (picking != 0) PlacePicker(ms, onDismiss = { picking = 0 }, extra = extra) { pl -> if (picking == 1) from = pl else to = pl; picking = 0 }
}

/** One minibus line: direction, day, departure hours, and the stops with their times. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransitLineScreen(ms: MapState, routeId: String, onBack: () -> Unit, onStop: (String) -> Unit, onPoi: (PoiSet) -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    val ready by Transit.ready.collectAsState()
    LaunchedEffect(Unit) { Transit.load(ctx) }
    val route = if (ready) Transit.route(routeId) else null
    LaunchedEffect(route?.id) {
        val r = route ?: return@LaunchedEffect
        val m = when (r.mode) { "r" -> "rail"; "f" -> "ferry"; else -> "minibus" }
        com.mmetem55.vardimi.data.UsageTracker.recordLine(m, r.badge.ifBlank { r.id }, r.name.ifBlank { r.badge })
    }
    var di by rememberSaveable { mutableIntStateOf(0) }
    var day by rememberSaveable { mutableStateOf(Repo.dayType()) }
    var sel by remember(di, day) { mutableStateOf<Int?>(null) }
    val dir = route?.dirs?.getOrNull(di)
    val times = remember(dir, day) { dir?.let { Transit.departures(it, day) } ?: emptyList() }
    val today = day == Repo.dayType(); val now = Repo.nowMinutes()
    val next = if (today) times.firstOrNull { it >= now } else null
    val primary = cs.primary.toArgb()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val rail = route?.mode == "r"
        ScreenHeader(route?.let { if (rail) it.name else title(it.title) } ?: "", route?.let { if (rail) it.title else title(it.subtitle) }?.takeIf { it.isNotBlank() }, Modifier.padding(top = 8.dp), onBack, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val f by Repo.favMisc.collectAsState(); IconAction(if ("ML:$routeId" in f) androidx.compose.material.icons.Icons.Filled.Star else androidx.compose.material.icons.Icons.Filled.StarBorder, null, { Repo.toggleFav("ML:$routeId") }, active = "ML:$routeId" in f)
            if (route != null && dir != null) IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), {
                val pts = dir.stops.mapNotNull { Transit.stops[it] }
                val line = dir.poly.takeIf { it.isNotBlank() }?.let { Transit.decode(it) } ?: pts.map { it.lat to it.lon }
                val color = if (rail) railLineColor(route.name, Color(Transit.RAIL_COLOR)).toArgb() else transitModeColor(route.mode, route.id + route.title)
                onPoi(PoiSet(if (rail) route.name else title(route.title), pts.map { Poi("m${it.id}", it.lat, it.lon, Transit.label(it), if (rail) route.name else null, color, if (rail) "tstop:${it.id}" else null, if (rail) "rail" else if (route.mode == "f") "ferry" else "minibus") }, line = line, lineColor = color))
            })
            }
        })
        if (route == null || dir == null) { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }; return@Column }
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 20.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (route.dirs.size > 1) item(key = "dirs") {
                DirectionSwitch(route.dirs.mapIndexed { i, d ->
                    val same = route.dirs.map { it.head }.distinct().size < route.dirs.size
                    DirOption("$i", title(if (same) (Transit.stops[d.stops.last()]?.name ?: d.head) else d.head), null, Transit.stops[d.stops.first()]?.let { Transit.label(it) }.orEmpty())
                }, "$di", { di = it.toInt() })
            }
            if (route.mode != "r") item(key = "days") { Segmented(listOf("I" to stringResource(R.string.day_weekday), "C" to stringResource(R.string.day_sat), "P" to stringResource(R.string.day_sun)), day, { day = it }) }
            item(key = "near") {
                val pos by rememberLocation(ms)
                val near = remember(pos, dir) { pos?.let { p -> dir.stops.indices.minByOrNull { i -> Transit.stops[dir.stops[i]]?.let { dist(p.first, p.second, it.lat, it.lon) } ?: Int.MAX_VALUE } } }
                val ns = near?.let { Transit.stops[dir.stops[it]] }
                val nd = pos?.let { p -> ns?.let { dist(p.first, p.second, it.lat, it.lon) } }
                if (near != null && ns != null && nd != null && nd < 1500) {
                    val nx = Transit.nextAt(dir, near, day, now).firstOrNull()
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.secondaryContainer).clickable { onStop(ns.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(androidx.compose.material.icons.Icons.Filled.NearMe, null, tint = cs.onSecondaryContainer)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.mb_nearest), style = MaterialTheme.typography.labelSmall, color = cs.onSecondaryContainer.copy(alpha = .8f))
                            Text(Transit.label(ns) + " · " + fmtDist(nd), style = MaterialTheme.typography.titleSmall, color = cs.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (today && nx != null) Text(Transit.fmt(nx), style = MaterialTheme.typography.titleMedium, color = cs.onSecondaryContainer)
                    }
                }
            }
            if (route.mode == "r") item(key = "rail-times") {
                // the same timetable card as for buses, filled from the İBB GTFS departure windows
                val plan = remember(dir, day) { times.map { Departure("r", "r", day, Transit.fmt(it)) } }
                TimetableCard(plan, "r", day, { day = it }, null, emptyList(), nightWraps = true, selected = sel, onPick = { sel = if (it == sel) null else it })
                Hint(stringResource(R.string.mb_tap_hint))
            } else if (times.isEmpty()) item(key = "none") { Hint(stringResource(R.string.mb_no_service)) } else {
                item(key = "stats") {
                    val hw = Transit.headway(dir, day, if (today) now else 0)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StatBox(stringResource(R.string.next_trip), next?.let { if (it - now <= 0) stringResource(R.string.arriving) else "${Transit.fmt(it)} · ${it - now} ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1.5f), true)
                        StatBox(stringResource(R.string.every), hw?.let { "~$it ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1f), false)
                        StatBox(stringResource(R.string.first_last), "${Transit.fmt(times.first())}–${Transit.fmt(times.last())}", Modifier.weight(1.3f), false)
                    }
                }
                item(key = "grid") {
                    val windows = remember(dir, day) { Transit.windows(dir, day) }
                    val freqWindows = windows.filter { it[2] > 0 }
                    var all by remember(di, day) { mutableStateOf(freqWindows.isEmpty()) } // fixed-time trips (ferries): show the full hour table at once
                    SectionCard(stringResource(R.string.mb_departures)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            freqWindows.forEach { w ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (w[0] == w[1]) Transit.fmt(w[0]) else "${Transit.fmt(w[0])} – ${Transit.fmt(w[1])}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(120.dp))
                                    if (w[2] > 0) Text(stringResource(R.string.mb_every_n, w[2]), style = MaterialTheme.typography.bodyMedium, color = cs.primary)
                                }
                            }
                        }
                        val shown = if (all) times else (if (today) times.filter { it >= now } else times).take(12)
                        if (!all) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            shown.forEach { t -> TimeChip(t, t == next, t == sel, false) { sel = if (t == sel) null else t } }
                        } else {
                            val byHour = times.groupBy { it / 60 }.toSortedMap()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                byHour.forEach { (h, list) ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(Modifier.width(36.dp).glassPill(RoundedCornerShape(10.dp), containerColor = cs.surfaceContainerHigh).padding(vertical = 5.dp), contentAlignment = Alignment.Center) { Text("%02d".format(h % 24), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            list.forEach { t -> TimeChip(t, t == next, t == sel, today && t < now, minutesOnly = true) { sel = if (t == sel) null else t } }
                                        }
                                    }
                                }
                            }
                        }
                        if (freqWindows.isNotEmpty()) TextButton({ all = !all }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text(stringResource(if (all) R.string.show_less else R.string.show_all, times.size), style = MaterialTheme.typography.labelLarge) }
                        Hint(stringResource(R.string.mb_tap_hint))
                    }
                }
            }
            item(key = "sh") { SectionTitle(stringResource(R.string.stops_title) + " (${dir.stops.size})" + (sel?.let { "  ·  " + stringResource(R.string.mb_trip_at, Transit.fmt(it)) } ?: ""), Modifier.padding(top = 4.dp)) }
            items(dir.stops.size, key = { "s$di-$it" }) { i ->
                val s = Transit.stops[dir.stops[i]]
                val labelText = s?.let { Transit.label(it) } ?: dir.stops[i]
                val etaText = sel?.let { Transit.fmt(it + dir.off.getOrElse(i) { 0 }) } ?: "+${dir.off.getOrElse(i) { 0 }} ${stringResource(R.string.min_short)}"
                val isFerry = route.mode == "f"
                val lineColor = if (rail) railLineColor(route.name, Color(Transit.RAIL_COLOR))
                    else Color(transitModeColor(route.mode, route.id + route.title))
                val firstLabel = when {
                    rail -> "İlk istasyon"
                    isFerry -> "İlk iskele"
                    else -> "İlk durak"
                }
                val lastLabel = when {
                    rail -> "Son istasyon"
                    isFerry -> "Son iskele"
                    else -> "Son durak"
                }
                val isFirst = i == 0
                val isLast = i == dir.stops.size - 1
                RailTimelineRow(
                    lineColor = lineColor,
                    first = isFirst,
                    last = isLast,
                    travelDown = true,
                    gapBridge = 12.dp,
                    dashed = isFerry,
                    trackWidth = if (rail) 5.dp else 4.dp,
                    onClick = { onStop(dir.stops[i]) },
                ) {
                    Row(Modifier.fillMaxWidth().padding(end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    labelText,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    fontWeight = if (isFirst || isLast) FontWeight.Bold else FontWeight.Medium,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Text(
                                    "#${i + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                            }
                            if (isFirst || isLast) {
                                Text(
                                    if (isFirst) firstLabel else lastLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = lineColor,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Text(
                            etaText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (sel != null) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel != null) lineColor else cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeChip(t: Int, isNext: Boolean, isSel: Boolean, past: Boolean, minutesOnly: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(if (minutesOnly) "%02d".format(t % 60) else Transit.fmt(t), fontSize = 15.sp, fontWeight = if (isNext || isSel) FontWeight.Bold else FontWeight.Medium,
        color = when { isSel -> cs.onTertiary; isNext -> cs.onPrimary; past -> cs.outline; else -> cs.onSurface },
        modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(when { isSel -> cs.tertiary; isNext -> cs.primary; else -> androidx.compose.ui.graphics.Color.Transparent }).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp))
}


/** One minibus stop: the lines that serve it with their next times at this stop. */
@Composable
fun TransitStopScreen(stopId: String, onBack: () -> Unit, onLine: (String) -> Unit, onPoi: (PoiSet) -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    val ready by Transit.ready.collectAsState()
    LaunchedEffect(Unit) { Transit.load(ctx) }
    val stop = if (ready) Transit.stops[stopId] else null
    val day = Repo.dayType(); val now = Repo.nowMinutes()
    val rows = remember(ready, stopId) { Transit.index[stopId].orEmpty().map { (r, di, si) ->
        val d = r.dirs[di]; val all = Transit.departures(d, day).map { it + d.off.getOrElse(si) { 0 } }
        val upcoming = all.filter { it >= now }
        Triple(r to d, upcoming.take(4), all.firstOrNull())
    }.sortedBy { it.second.firstOrNull() ?: Int.MAX_VALUE } }
    val primary = cs.primary.toArgb()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val railStop = rows.any { it.first.first.mode == "r" }
        ScreenHeader(stop?.let { Transit.label(it) } ?: "", if (railStop) "Marmaray · TCDD" else stringResource(R.string.mb_note), Modifier.padding(top = 8.dp), onBack, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val f by Repo.favMisc.collectAsState(); IconAction(if ("MS:$stopId" in f) androidx.compose.material.icons.Icons.Filled.Star else androidx.compose.material.icons.Icons.Filled.StarBorder, null, { Repo.toggleFav("MS:$stopId") }, active = "MS:$stopId" in f)
            if (stop != null) IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(PoiSet(Transit.label(stop), listOf(Poi("m${stop.id}", stop.lat, stop.lon, Transit.label(stop), null, if (railStop) Transit.RAIL_COLOR else rows.firstOrNull()?.first?.first?.let { transitModeColor(it.mode, it.id + it.title) } ?: primary, null, if (railStop) "rail" else if (rows.any { it.first.first.mode == "f" }) "ferry" else "minibus")), focus = "m${stop.id}")) })
            }
        })
        if (stop == null) { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }; return@Column }
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 20.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows.size, key = { "r$it" }) { i ->
                val (rd, up, firstAny) = rows[i]; val (r, d) = rd
                Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow).clickable { onLine(r.id) }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Monogram(r.badge, large = false)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(if (r.mode == "r") r.title else title(r.name), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Hint("→ " + title(d.head))
                        Text(if (up.isEmpty()) (firstAny?.let { stringResource(R.string.mb_first_at, Transit.fmt(it)) } ?: "—") else up.joinToString("  ") { Transit.fmt(it) }, style = MaterialTheme.typography.bodyMedium, color = cs.primary, fontWeight = FontWeight.Medium)
                    }
                    up.firstOrNull()?.let { Column(horizontalAlignment = Alignment.End) { Text("${(it - now).coerceAtLeast(0)}", style = MaterialTheme.typography.titleLarge, color = cs.primary); Hint(stringResource(R.string.min_short)) } }
                }
            }
        }
    }
}

private val FERRY_PALETTE = listOf(
    0xFF00897B.toInt(), // deep teal
    0xFF0284C7.toInt(), // ocean blue
    0xFF0369A1.toInt(), // marine sky
    0xFF0097A7.toInt(), // turquoise
    0xFF1D4ED8.toInt(), // Aegean blue
    0xFF0F766E.toInt(), // sea emerald
    0xFF3949AB.toInt(), // harbour indigo
    0xFF0E7490.toInt(), // cyan slate
)

private val MINIBUS_PALETTE = listOf(
    0xFF7C3AED.toInt(), // violet
    0xFFBE123C.toInt(), // crimson
    0xFF059669.toInt(), // emerald
    0xFF4338CA.toInt(), // indigo
    0xFF0F766E.toInt(), // deep teal
    0xFFA21CAF.toInt(), // fuchsia plum
    0xFF0284C7.toInt(), // azure
    0xFF15803D.toInt(), // forest green
    0xFF9D174D.toInt(), // berry
    0xFF0E7490.toInt(), // petrol
)

private fun transitModeColor(mode: String, key: String): Int {
    val pal = if (mode == "f") FERRY_PALETTE else MINIBUS_PALETTE
    val idx = (key.hashCode() and 0x7FFFFFFF) % pal.size
    return pal[idx]
}
