package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.StatBox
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
import com.mmetem55.vardimi.ui.components.Segmented
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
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
fun RailScreen(onBack: () -> Unit, onLine: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var lines by remember { mutableStateOf<List<Extra.RailLine>?>(null) }
    var status by remember { mutableStateOf<List<Extra.RailStatus>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun load(force: Boolean) { scope.launch { busy = true; lines = Extra.railLines() ?: lines ?: emptyList(); status = Extra.railStatus(force); busy = false } }
    LaunchedEffect(Unit) { load(false) }
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(lines, q) { val k = trLower(q.trim()); lines?.filter { k.isEmpty() || trLower(it.name).contains(k) || trLower(it.desc).contains(k) } }
    ListPage(stringResource(R.string.menu_rail), stringResource(R.string.menu_rail_sub), onBack, list, { it.id }, stringResource(R.string.search_rail), q, { q = it }, { load(true) }, busy,
        header = {
            val general = status.filter { s -> lines?.none { it.id == s.lineId } != false } // only announcements that belong to no single line
            if (general.isNotEmpty()) AlertBox(general.map { it.text })
        }) { l ->
        CompactRow(null, l.desc.ifBlank { l.name }, "${l.first} – ${l.last}", { onLine(l.id) }, stop = false, badgeContent = { RailBadge(l.name, l.rgb) },
            trailing = { val f by Repo.favMisc.collectAsState(); StarButton("RL:${l.id}" in f) { Repo.toggleFav("RL:${l.id}") } })
    }
}

/** Schedule summary of a rail line direction: next train from the first station, typical interval, first and last service. */
@Composable
private fun RailSchedule(line: Extra.RailLine?, first: Extra.RailStation?, dir: Extra.RailDirection?) {
    var times by remember(first?.id, dir?.id) { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(first?.id, dir?.id) {
        if (first == null || dir == null) return@LaunchedEffect
        times = Extra.railTimes(first.id, dir)?.times?.map { t -> t.split(':').let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) } }
    }
    val now = Repo.nowMinutes()
    val t = times
    val next = t?.firstOrNull()?.let { (it - now).let { d -> if (d < -60) d + 1440 else d } }
    val gaps = t?.zipWithNext { a, b -> b - a }?.filter { it in 1..60 }?.sorted()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox(stringResource(R.string.next_trip), next?.let { if (it <= 0) stringResource(R.string.arriving) else "$it ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1.2f), true)
        StatBox(stringResource(R.string.every), gaps?.getOrNull(gaps.size / 2)?.let { "~$it ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1f))
        StatBox(stringResource(R.string.first_last), line?.let { "${it.first}–${it.last}" } ?: "—", Modifier.weight(1.4f))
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
    val pos = me(ms)
    var q by rememberSaveable { mutableStateOf("") }
    val ordered = remember(st) { st?.filter { it.lineId == lineId }?.sortedBy { it.order } }
    val shown = remember(ordered, rev) { if (rev) ordered?.reversed() else ordered }
    val list = remember(shown, q) { val k = trLower(q.trim()); shown?.filter { k.isEmpty() || trLower(it.name).contains(k) } }
    // the two end-to-end directions of the line: the one that ends at the last station runs in ascending order
    val mainDirs = rdirs.take(2).takeIf { it.size == 2 }
    val ascFirst = remember(mainDirs, ordered) { val last = ordered?.lastOrNull()?.name?.let { Tr.fold(it) }; mainDirs?.let { m -> last == null || Tr.fold(m[0].name.substringAfter("->")).trim().let { d -> d.contains(last) || last.contains(d) } || !(Tr.fold(m[1].name.substringAfter("->")).trim().let { d -> d.contains(last) || last.contains(d) }) } ?: true }
    fun set(focus: Int?) = railPoiSet(line, ordered ?: emptyList(), focus)
    ListPage(line?.name ?: "", line?.desc, onBack, list, { it.id }, stringResource(R.string.search_station), q, { q = it },
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RailSchedule(line, shown?.firstOrNull(), mainDirs?.let { m -> if (rev == ascFirst) m[1] else m[0] })
                if (mainDirs != null) {
                    val asc = if (ascFirst) mainDirs[0] else mainDirs[1]; val desc = if (ascFirst) mainDirs[1] else mainDirs[0]
                    Segmented(listOf(false to "→ " + asc.name.substringAfter("->").trim(), true to "→ " + desc.name.substringAfter("->").trim()), rev, { rev = it })
                }
                if (alerts.isNotEmpty()) AlertBox(alerts.map { it.text })
            }
        },
        actions = { IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(set(null)) }) }) { s ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLow).clickable { onStation(s.id) }.padding(start = 12.dp, top = 9.dp, bottom = 9.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color(line?.rgb ?: 0xFF888888.toInt())), contentAlignment = Alignment.Center) { Text("${s.order}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = readable(line?.rgb ?: 0xFF888888.toInt())) }
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (s.lift > 0) Facility(Icons.Filled.Elevator, "${s.lift}")
                    if (s.escalator > 0) Facility(Icons.Filled.Escalator, "${s.escalator}")
                    if (s.wc) Facility(Icons.Filled.Wc, null)
                    if (s.baby) Facility(Icons.Filled.ChildFriendly, null)
                    if (s.masjid) Facility(Icons.Filled.Mosque, null)
                }
            }
            Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) })
            val f by Repo.favMisc.collectAsState(); StarButton("RS:${s.id}" in f) { Repo.toggleFav("RS:${s.id}") }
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
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { stations = Extra.railStations() ?: emptyList(); lines = Extra.railLines() ?: emptyList() }
    val st = stations?.firstOrNull { it.id == stationId }
    val line = lines.firstOrNull { it.id == st?.lineId }
    // every direction of the line is asked at once; only directions that actually run from this station are kept
    suspend fun load(force: Boolean) {
        val lid = st?.lineId ?: return; busy = true
        val all = Extra.railDirections(lid).filter { d -> d.name.count { c -> c == '>' } == 1 }
        dirTimes = kotlinx.coroutines.coroutineScope { all.map { d -> async { Extra.railTimes(stationId, d, force) } }.map { it.await() } }.filterNotNull().filter { it.times.isNotEmpty() }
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
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (st != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                line?.let { RailBadge(it.name, it.rgb) }
                if (st.lift > 0) Facility(Icons.Filled.Elevator, "${st.lift}")
                if (st.escalator > 0) Facility(Icons.Filled.Escalator, "${st.escalator}")
                if (st.wc) Facility(Icons.Filled.Wc, null); if (st.baby) Facility(Icons.Filled.ChildFriendly, null); if (st.masjid) Facility(Icons.Filled.Mosque, null)
            }
            val dt = dirTimes ?: emptyList()
            if (dt.size > 1) Segmented(dt.mapIndexed { i, d -> i to d.dirName.substringAfter("->").trim().let { "→ $it" } }, sel.coerceIn(0, dt.size - 1), { sel = it })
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
                            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s, style = MaterialTheme.typography.titleSmall); Hint("$d ${stringResource(R.string.min_short)}")
                            }
                        }
                    }
                    Hint(stringResource(R.string.timetable_based))
                }
            }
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
