package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import com.mmetem55.vardimi.ui.components.glassCard
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyRow
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.DirOption
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import com.mmetem55.vardimi.data.Transit
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private fun readable(argb: Int): Color { val l = (0.299 * ((argb shr 16) and 255) + 0.587 * ((argb shr 8) and 255) + 0.114 * (argb and 255)) / 255; return if (l > .6) Color(0xFF1B1B1F) else Color.White }

@Composable
private fun RailBadge(name: String, rgb: Int) {
    Box(Modifier.size(56.dp, 34.dp).clip(RoundedCornerShape(11.dp)).background(Color(rgb)), contentAlignment = Alignment.Center) {
        Text(name, color = readable(rgb), fontWeight = FontWeight.Bold, fontSize = if (name.length > 3) 13.sp else 15.sp, maxLines = 1)
    }
}

@Composable
fun RailScreen(onBack: () -> Unit, onLine: (Int) -> Unit, onTransit: (String) -> Unit) {
    val ctx = LocalContext.current
    // Marmaray and the other TCDD line are not in the Metro İstanbul service: they come from the İBB GTFS timetables
    val tcddReady by Transit.ready.collectAsState()
    var announcements by remember { mutableStateOf<List<Extra.RailNews>>(emptyList()) }
    LaunchedEffect(Unit) { Transit.load(ctx) }
    val cs = MaterialTheme.colorScheme
    var lines by remember { mutableStateOf<List<Extra.RailLine>?>(null) }
    var status by remember { mutableStateOf<List<Extra.RailStatus>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun load(force: Boolean) { scope.launch { busy = true; lines = Extra.railLines() ?: lines ?: emptyList(); status = Extra.railStatus(force); announcements = Extra.railAnnouncements(force); busy = false } }
    LaunchedEffect(Unit) { load(false) }
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(lines, q) { val k = trLower(q.trim()); lines?.filter { k.isEmpty() || trLower(it.name).contains(k) || trLower(it.desc).contains(k) } }
    ListPage(stringResource(R.string.menu_rail), stringResource(R.string.menu_rail_sub), onBack, list, { it.id }, stringResource(R.string.search_rail), q, { q = it }, { load(true) }, busy,
        header = {
            val general = status.filter { s -> lines?.none { it.id == s.lineId } != false } // only announcements that belong to no single line
            val tcdd = remember(tcddReady, q) { val k = trLower(q.trim()); Transit.routes("r").sortedWith(compareBy({ it.name }, { r -> -r.dirs.maxOf { it.stops.size } })).filter { k.isEmpty() || trLower(it.title).contains(k) || trLower(it.name).contains(k) } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (general.isNotEmpty()) AlertBox(general.map { it.text })
                val news = metroNews(status.filter { it !in general }, announcements)
                if (news.isNotEmpty() && q.isBlank()) RailNewsStrip(news, lines.orEmpty())
                tcdd.forEach { r ->
                    // operating hours come from today's departures of both directions
                    val hours = remember(r) { r.dirs.flatMap { Transit.departures(it, Repo.dayType()) }.let { if (it.isEmpty()) "" else "${Transit.fmt(it.min())} – ${Transit.fmt(it.max())}" } }
                    CompactRow(null, r.title, hours, { onTransit(r.id) }, stop = false, badgeContent = { RailBadge(r.name, Transit.RAIL_COLOR) },
                        trailing = { val f by Repo.favMisc.collectAsState(); StarButton("ML:${r.id}" in f) { Repo.toggleFav("ML:${r.id}") } })
                }
            }
        }) { l ->
        CompactRow(null, l.desc.ifBlank { l.name }, "${l.first} – ${l.last}", { onLine(l.id) }, stop = false, badgeContent = { RailBadge(l.name, l.rgb) },
            trailing = { val f by Repo.favMisc.collectAsState(); StarButton("RL:${l.id}" in f) { Repo.toggleFav("RL:${l.id}") } })
    }
}

/** Whole-day departures of one station and direction in the same card as the bus timetables. */
@Composable
private fun RailTimetable(station: Extra.RailStation?, dir: Extra.RailDirection?, line: Extra.RailLine?) {
    var day by rememberSaveable { mutableStateOf(Repo.dayType()) }
    var times by remember(station?.id, dir?.id, day) { mutableStateOf<List<Int>?>(null) }
    var loading by remember(station?.id, dir?.id, day) { mutableStateOf(true) }
    LaunchedEffect(station?.id, dir?.id, day, line?.id) {
        if (station == null || dir == null || line == null) return@LaunchedEffect
        times = Extra.railDay(station.id, dir.id, day, line.first.substringBefore(':').toIntOrNull() ?: 5)
        loading = false
    }
    val plan = remember(times, day) { times.orEmpty().map { com.mmetem55.vardimi.data.Departure("r", "r", day, "%02d:%02d".format((it / 60) % 24, it % 60)) } }
    TimetableCard(plan, "r", day, { day = it }, null, emptyList(), nightWraps = true, loading = loading)
    if (!loading && times.isNullOrEmpty() && line != null) Hint(stringResource(R.string.operating_hours) + ": ${line.first} – ${line.last}")
}

/**
 * Metro İstanbul announcements as a row of cards; a card opens the full text in a sheet.
 * Pressing shrinks the card slightly instead of drawing a ripple.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RailNewsStrip(list: List<Extra.RailNews>, lines: List<Extra.RailLine>) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Campaign, null, Modifier.size(20.dp), tint = cs.primary)
            Text(stringResource(R.string.rail_announcements), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list.size) { i ->
                val n = list[i]
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) .96f else 1f, label = "press")
                CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
                Column(
                    Modifier.width(236.dp).height(164.dp).graphicsLayer { scaleX = scale; scaleY = scale }.glassCard(RoundedCornerShape(20.dp), containerColor = cs.surfaceContainerLow)
                        .clickable(source, indication = null) { open = i }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NewsHead(n, lines)
                    Text(n.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.all_announcements), style = MaterialTheme.typography.labelMedium, color = cs.primary)
                        Icon(Icons.Filled.ChevronRight, null, Modifier.size(16.dp), tint = cs.primary)
                    }
                }
                }
            }
        }
    }
    list.getOrNull(open)?.let { n ->
        ModalBottomSheet(onDismissRequest = { open = -1 }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NewsHead(n, lines)
                Text(n.title, style = MaterialTheme.typography.titleLarge)
                Text(n.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}

/** Live service notices first, then the published announcements. */
internal fun metroNews(status: List<Extra.RailStatus>, announcements: List<Extra.RailNews>): List<Extra.RailNews> =
    status.sortedByDescending { it.updated }.map { Extra.RailNews("${it.line} · ${it.text}", it.text, it.updated, live = true) } + announcements

/** Line badges with the date. */
@Composable
internal fun NewsHead(n: Extra.RailNews, lines: List<Extra.RailLine>) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        NewsBadges(n, lines)
        Spacer(Modifier.weight(1f))
        if (n.date.isNotBlank()) Text(n.date.take(10).split('-').reversed().joinToString("."), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}

/** The lines an announcement is about, in their colours; a general icon when it names none. */
@Composable
private fun NewsBadges(n: Extra.RailNews, lines: List<Extra.RailLine>) {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val named = n.lines.take(4)
        if (named.isEmpty()) Box(Modifier.size(24.dp).clip(CircleShape).background(cs.secondaryContainer), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Info, null, Modifier.size(15.dp), tint = cs.onSecondaryContainer) }
        named.forEach { code ->
            val rgb = lines.firstOrNull { it.name == code }?.rgb ?: 0xFF5F6B7A.toInt()
            Text(code, Modifier.clip(RoundedCornerShape(8.dp)).background(Color(rgb)).padding(horizontal = 8.dp, vertical = 3.dp), color = readable(rgb), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AlertBox(texts: List<String>) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.errorContainer).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Filled.Warning, null, Modifier.size(18.dp), tint = cs.onErrorContainer); Text(stringResource(R.string.service_alerts), style = MaterialTheme.typography.titleSmall, color = cs.onErrorContainer) }
        texts.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer) }
    }
}

@Composable
fun RailLineScreen(lineId: Int, onBack: () -> Unit, onPoi: (PoiSet) -> Unit, onStation: (Int) -> Unit, ms: MapState) {
    val cs = MaterialTheme.colorScheme
    var lines by remember { mutableStateOf<List<Extra.RailLine>?>(null) }
    var st by remember { mutableStateOf<List<Extra.RailStation>?>(null) }
    var alerts by remember { mutableStateOf<List<Extra.RailStatus>>(emptyList()) }
    var rdirs by remember { mutableStateOf<List<Extra.RailDirection>>(emptyList()) }
    var rev by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { lines = Extra.railLines(); st = Extra.railStations() ?: emptyList(); alerts = Extra.railStatus().filter { it.lineId == lineId }; rdirs = Extra.railDirections(lineId) }
    val line = lines?.firstOrNull { it.id == lineId }
    LaunchedEffect(line?.id) { val ln = line ?: return@LaunchedEffect; com.mmetem55.vardimi.data.UsageTracker.recordLine("rail", ln.name, ln.desc.ifBlank { ln.name }) }
    val pos = me(ms)
    var q by rememberSaveable { mutableStateOf("") }
    val ordered = remember(st) { st?.filter { it.lineId == lineId }?.sortedBy { it.order } }
    val shown = remember(ordered, rev) { if (rev) ordered?.reversed() else ordered }
    val list = remember(shown, q) { val k = trLower(q.trim()); shown?.filter { k.isEmpty() || trLower(it.name).contains(k) } }
    // the two end-to-end directions of the line: the one that ends at the last station runs in ascending order
    val mainDirs = rdirs.take(2).takeIf { it.size == 2 }
    val onlyDir = rdirs.singleOrNull() // one-way ring (T3)
    val ascFirst = remember(mainDirs, ordered) { val last = ordered?.lastOrNull()?.name?.let { Tr.fold(it) }; mainDirs?.let { m -> last == null || Tr.fold(m[0].name.substringAfter("->")).trim().let { d -> d.contains(last) || last.contains(d) } || !(Tr.fold(m[1].name.substringAfter("->")).trim().let { d -> d.contains(last) || last.contains(d) }) } ?: true }
    fun set(focus: Int?) = railPoiSet(line, ordered ?: emptyList(), focus)
    ListPage(line?.name ?: "", line?.desc, onBack, list, { it.id }, stringResource(R.string.search_station), q, { q = it },
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val current = mainDirs?.let { m -> if (rev == ascFirst) m[1] else m[0] } ?: onlyDir
                if (mainDirs != null) DirectionSwitch(listOf(false, true).map { back ->
                    val d = if (back == ascFirst) mainDirs[1] else mainDirs[0]
                    DirOption(back.toString(), d.name.substringAfter("->").trim(), null, d.name.substringBefore("->").trim())
                }, rev.toString(), { rev = it.toBoolean() })
                RailTimetable(shown?.firstOrNull(), current, line)
                if (alerts.isNotEmpty()) AlertBox(alerts.map { it.text })
            }
        },
        actions = { IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(set(null)) }) }) { s ->
        val lineColor = Color(line?.rgb ?: 0xFF3D6FE0.toInt())
        val firstId = list?.firstOrNull()?.id
        val lastId = list?.lastOrNull()?.id
        val isFirst = s.id == firstId
        val isLast = s.id == lastId
        val hasSearch = q.isNotBlank()
        RailTimelineRow(
            lineColor = lineColor,
            first = isFirst && !hasSearch,
            last = isLast && !hasSearch,
            travelDown = true,
            gapBridge = 10.dp,
            onClick = { onStation(s.id) },
        ) {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            s.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            fontWeight = if (isFirst || isLast) FontWeight.Bold else FontWeight.Medium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            "#${s.order}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                    if ((isFirst || isLast) && !hasSearch) {
                        Text(
                            if (isFirst) "İlk istasyon" else "Son istasyon",
                            style = MaterialTheme.typography.labelSmall,
                            color = lineColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (s.lift > 0 || s.escalator > 0 || s.wc || s.baby || s.masjid) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (s.lift > 0) Facility(Icons.Filled.Elevator, "${s.lift}")
                            if (s.escalator > 0) Facility(Icons.Filled.Escalator, "${s.escalator}")
                            if (s.wc) Facility(Icons.Filled.Wc, null)
                            if (s.baby) Facility(Icons.Filled.ChildFriendly, null)
                            if (s.masjid) Facility(Icons.Filled.Mosque, null)
                        }
                    }
                }
                Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) })
                val f by Repo.favMisc.collectAsState(); StarButton("RS:${s.id}" in f) { Repo.toggleFav("RS:${s.id}") }
            }
        }
    }
}

/** Clean map of one rail line: the line through its stations in the line colour + the stations. */
fun railPoiSet(line: Extra.RailLine?, ordered: List<Extra.RailStation>, focus: Int?): PoiSet {
    val col = line?.rgb ?: 0xFF3D6FE0.toInt()
    return PoiSet(line?.name ?: "", ordered.map { Poi("s${it.id}", it.lat, it.lon, it.name, "${it.line} · ${it.order}", col, "rail:${it.id}", "rail") },
        line = ordered.map { it.lat to it.lon }, lineColor = col, focus = focus?.let { "s$it" })
}

/** Station page: next trains per direction (Metro İstanbul timetable service), facilities, map. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RailStationScreen(stationId: Int, onBack: () -> Unit, onPoi: (PoiSet) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var stations by remember { mutableStateOf<List<Extra.RailStation>?>(null) }
    var lines by remember { mutableStateOf<List<Extra.RailLine>>(emptyList()) }
    var dirTimes by remember { mutableStateOf<List<Extra.RailTimes>?>(null) }
    var sel by rememberSaveable { mutableStateOf(0) }
    var dirs by remember { mutableStateOf<List<Extra.RailDirection>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { stations = Extra.railStations() ?: emptyList(); lines = Extra.railLines() ?: emptyList() }
    val st = stations?.firstOrNull { it.id == stationId }
    val line = lines.firstOrNull { it.id == st?.lineId }
    // every direction of the line is asked at once; only directions that actually run from this station are kept
    suspend fun load(force: Boolean) {
        val lid = st?.lineId ?: return; busy = true
        val all = Extra.railDirections(lid).filter { d -> d.name.count { c -> c == '>' } == 1 }
        dirs = all
        val answers = kotlinx.coroutines.coroutineScope { all.map { d -> async { Extra.railTimes(stationId, d, force) } }.map { it.await() } }.filterNotNull()
        // at night no direction has a next train: the main two stay, so their timetable can still be read
        dirTimes = answers.filter { it.times.isNotEmpty() }.ifEmpty { answers.take(2) }
        busy = false
    }
    LaunchedEffect(st?.lineId) { load(false) }
    val now = Repo.nowMinutes()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(st?.name ?: "", line?.desc, Modifier.padding(top = 8.dp), onBack, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st != null) { val f by Repo.favMisc.collectAsState(); IconAction(if ("RS:${st.id}" in f) Icons.Filled.Star else Icons.Filled.StarBorder, null, { Repo.toggleFav("RS:${st.id}") }, active = "RS:${st.id}" in f) }
                if (st != null) IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(railPoiSet(line, stations!!.filter { it.lineId == st.lineId }.sortedBy { it.order }, st.id)) })
                IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { scope.launch { load(true) } }, busy = busy)
            }
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (st != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                line?.let { RailBadge(it.name, it.rgb) }
                if (st.lift > 0) Facility(Icons.Filled.Elevator, "${st.lift}")
                if (st.escalator > 0) Facility(Icons.Filled.Escalator, "${st.escalator}")
                if (st.wc) Facility(Icons.Filled.Wc, null); if (st.baby) Facility(Icons.Filled.ChildFriendly, null); if (st.masjid) Facility(Icons.Filled.Mosque, null)
            }
            val dt = dirTimes ?: emptyList()
            DirectionSwitch(dt.mapIndexed { i, d -> DirOption("$i", d.dirName.substringAfter("->").trim(), null, d.dirName.substringBefore("->").trim()) }, "${sel.coerceIn(0, (dt.size - 1).coerceAtLeast(0))}", { sel = it.toInt() })
            SectionCard(stringResource(R.string.next_trains)) {
                val t = dt.getOrNull(sel.coerceIn(0, (dt.size - 1).coerceAtLeast(0))) ?: if (dirTimes == null) null else Extra.RailTimes(0, "", emptyList())
                if (t == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Hint("…") }
                else if (t.times.isEmpty()) Hint(stringResource(R.string.no_more_trains))
                else {
                    val mins = t.times.map { s -> val m = s.split(':').let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }; s to (m - now).let { d -> if (d < -60) d + 1440 else d } }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(if (mins[0].second <= 0) stringResource(R.string.arriving) else "${mins[0].second} ${stringResource(R.string.min_short)}", style = MaterialTheme.typography.headlineMedium, color = cs.primary)
                        Hint(mins[0].first)
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        mins.drop(1).forEach { (s, d) ->
                            Column(Modifier.glassPill(RoundedCornerShape(12.dp), containerColor = cs.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s, style = MaterialTheme.typography.titleSmall); Hint("$d ${stringResource(R.string.min_short)}")
                            }
                        }
                    }
                    Hint(stringResource(R.string.timetable_based))
                }
            }
            dt.getOrNull(sel.coerceIn(0, (dt.size - 1).coerceAtLeast(0)))?.let { t -> st?.let { RailTimetable(it, dirs.firstOrNull { d -> d.id == t.directionId }, line) } }
        }
    }
}

@Composable
private fun Facility(icon: ImageVector, n: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        if (n != null) Text(n, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/** Official accent colour for Marmaray / TCDD rail lines (B1 teal, B2 crimson). */
internal fun railLineColor(name: String, fallback: Color): Color = when {
    name.startsWith("B1", ignoreCase = true) || name.contains("Marmaray", ignoreCase = true) -> Color(0xFF008996)
    name.startsWith("B2", ignoreCase = true) -> Color(0xFFC62828)
    else -> fallback
}

/**
 * Vertical metro/rail timeline row modelled after İETT's bus TimelineRow, tailored for rail lines:
 * continuous line-coloured track, crisp circular station nodes (ringed terminal endpoints),
 * and subtle directional chevrons between stations.
 */
@Composable
internal fun RailTimelineRow(
    lineColor: Color,
    first: Boolean,
    last: Boolean,
    travelDown: Boolean = true,
    gapBridge: Dp = 0.dp,
    dashed: Boolean = false,
    trackWidth: Dp = 5.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.background
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(42.dp)
                .fillMaxHeight()
                .drawBehind {
                    val x = size.width / 2f
                    val cy = size.height / 2f
                    val trackW = trackWidth.toPx()
                    val bridge = gapBridge.toPx()
                    val y0 = if (first) cy else 0f
                    val y1 = if (last) cy else size.height + bridge
                    if (y1 > y0) {
                        val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()), 0f) else null
                        drawLine(lineColor, Offset(x, y0), Offset(x, y1), strokeWidth = trackW, cap = StrokeCap.Round, pathEffect = dash)
                    }
                    // Subtle directional chevron along the rail below each non-terminal station
                    if (!last && bridge >= 0f) {
                        val arrowY = size.height + bridge * 0.45f
                        val aw = 3.8.dp.toPx()
                        val ah = 2.8.dp.toPx()
                        val dy = if (travelDown) ah else -ah
                        drawLine(lineColor.copy(alpha = 0.7f), Offset(x - aw, arrowY - dy), Offset(x, arrowY + dy), 1.8.dp.toPx(), StrokeCap.Round)
                        drawLine(lineColor.copy(alpha = 0.7f), Offset(x + aw, arrowY - dy), Offset(x, arrowY + dy), 1.8.dp.toPx(), StrokeCap.Round)
                    }
                    if (first || last) {
                        val r = 8.5.dp.toPx()
                        drawCircle(surface, r + 2.dp.toPx(), Offset(x, cy))
                        drawCircle(lineColor, r, Offset(x, cy))
                        drawCircle(Color.White, r * 0.42f, Offset(x, cy))
                    } else {
                        val r = 6.dp.toPx()
                        drawCircle(surface, r + 1.5.dp.toPx(), Offset(x, cy))
                        drawCircle(surface, r, Offset(x, cy))
                        drawCircle(lineColor, r, Offset(x, cy), style = Stroke(width = 2.8.dp.toPx()))
                    }
                },
        )
        Box(Modifier.weight(1f)) { content() }
    }
}
