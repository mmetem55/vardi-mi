package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.*
import com.mmetem55.vardimi.data.Eta
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.ServiceAlert
import com.mmetem55.vardimi.data.StopDb
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.stopMeta
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StopScreen(code: Int, only: Set<String>?, onBack: () -> Unit, onOpenLine: (String) -> Unit, onShowMap: (StopDb, Int) -> Unit, onOpenStop: (Int) -> Unit) {
    val db by Repo.stops.collectAsState()
    val ver by Repo.stopLinesVersion.collectAsState()
    val progress by Repo.routeProgress.collectAsState()
    val favLines by Repo.favLines.collectAsState()
    val favStops by Repo.favStops.collectAsState()
    val hats by Repo.hats.collectAsState()
    val d = db; val i = d?.indexOf(code) ?: -1
    val localLines = remember(ver, code, favLines, only) { Repo.linesAt(code).filter { only == null || it in only }.sortedWith(compareBy({ it !in favLines }, { it.length }, { it })) }
    var webLines by remember(code) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(code, localLines.isEmpty()) {
        if (localLines.isEmpty()) webLines = Repo.routesAtStopWeb(code).map { it.first }.filter { only == null || it in only }
    }
    val lines = if (localLines.isNotEmpty()) localLines else webLines
    val scope = rememberCoroutineScope()
    // the stop across the road: same name, other code, within 300 m
    val opposite by produceState<Int?>(null, d, code, only) {
        val db0 = d; if (db0 == null || i < 0) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            var best = -1; var bd = 300.0
            for (k in 0 until db0.size) if (k != i && db0.names[k] == db0.names[i] && (only == null || Repo.linesAt(db0.codes[k]).any { it in only })) {
                val x = Math.toRadians(db0.lon[k] - db0.lon[i]) * Math.cos(Math.toRadians(db0.lat[i])); val y = Math.toRadians(db0.lat[k] - db0.lat[i])
                val m = Math.sqrt(x * x + y * y) * 6371000; if (m < bd) { bd = m; best = k }
            }
            if (best >= 0) db0.codes[best] else null
        }
    }

    val results = remember(code) { mutableStateMapOf<String, List<Eta>>() } // line -> ETAs (only lines already fetched)
    val ages = remember(code) { mutableStateMapOf<String, Long>() }
    var filter by remember(code) { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var throttled by remember { mutableStateOf(false) }

    val failed = remember(code) { mutableStateListOf<String>() }
    var lastError by remember(code) { mutableStateOf("") }
    // lines load in parallel and show up one by one as each answer arrives
    suspend fun fetch(ls: List<String>, maxAge: Long) {
        loading = true
        coroutineScope {
            ls.map { l -> async {
                val r = Repo.live(l, maxAge)
                if (r.throttled) throttled = true
                if (r.error != null && r.vehicles.isEmpty()) { if (l !in failed) failed += l; lastError = r.error } else { failed.remove(l); results[l] = Repo.etas(l, code, r.vehicles); ages[l] = r.ageMs }
            } }.forEach { it.await() }
        }
        Repo.quotaRefresh(); loading = false
    }
    // opening costs at most 3 calls (4 for metrobüs
    LaunchedEffect(code) { com.mmetem55.vardimi.data.UsageTracker.recordStop(code, if (i >= 0 && d != null) d.names[i] else "") }
    LaunchedEffect(lines.isNotEmpty(), code) { if (lines.isNotEmpty()) fetch(lines.take(if (only != null) 4 else 3), if (only != null) 90_000L else Repo.LINE_TTL) }

    // departures from the planned timetable: lines that begin here have no approaching vehicle to count
    val board by produceState(emptyList<Repo.Board>(), lines) {
        value = coroutineScope { lines.map { l -> async { if (Repo.startsAt(l, code)) Repo.departureBoard(l, code).filter { it.origin } else emptyList() } }.flatMap { it.await() } }
            .sortedBy { Repo.minutesUntil(it.times.first()) }
    }
    // while the live service fails or no vehicle is on the way, the lines concerned are answered from the timetable too
    val planned by produceState(emptyList<Repo.Board>(), failed.toList(), results.keys.toList(), filter, loading) {
        val without = (failed + results.filter { it.value.isEmpty() }.keys).distinct().filter { filter == null || it == filter }.take(8)
        value = without.flatMap { Repo.departureBoard(it, code) }.filter { !it.origin }.sortedBy { Repo.minutesUntil(it.times.first()) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(title = { Text(d?.names?.getOrNull(i) ?: code.toString(), maxLines = 1) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    StarButton(code.toString() in favStops) { Repo.toggleFavStop(code) }
                    if (d != null && i >= 0) { IconAction(Icons.Filled.Map, null, { onShowMap(d, i) }); Spacer(Modifier.width(8.dp)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 2.dp, 16.dp, 24.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (d != null && i >= 0) item {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Hint(stopMeta(d.ilce[i], d.yon[i], code))
                    opposite?.let { oc -> d.indexOf(oc).takeIf { it >= 0 }?.let { oi ->
                        Row(Modifier.glassPill(androidx.compose.foundation.shape.RoundedCornerShape(12.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onOpenStop(oc) }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.SwapHoriz, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.opposite_stop) + ": " + d.yon[oi].ifBlank { oc.toString() }, style = MaterialTheme.typography.labelMedium)
                        }
                    } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (d.akilli[i]) AssistChip({}, { Text(stringResource(R.string.smart_stop)) })
                        Tr.shelter(d.fiziki[i]).takeIf { it > 0 }?.let { k -> AssistChip({}, { Text(stringResource(R.string.stop_shelter) + ": " + stringResource(when (k) { 1 -> R.string.sh_open; 2 -> R.string.sh_half; 3 -> R.string.sh_closed; else -> R.string.sh_full })) }) }
                        Tr.access(d.engelli[i]).takeIf { it > 0 }?.let { k -> AssistChip({}, { Text(stringResource(if (k == 1) R.string.acc_yes else R.string.acc_no)) }) }
                    }
                }
            }
            val departing = board.filter { filter == null || it.hat == filter }
            if (departing.isNotEmpty()) item(key = "departures") {
                SectionCard(stringResource(R.string.departures_here), extraLarge = true) {
                    departing.take(12).forEach { BoardRow(it, { onOpenLine(it.hat) }) }
                    Hint(stringResource(R.string.departures_note))
                }
            }
            item(key = "eta") {
                SectionCard(extraLarge = true) {
                    SectionTitle(stringResource(R.string.eta_title)) {
                        IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { if (!loading) scope.launch { fetch(filter?.let { listOf(it) } ?: results.keys.toList(), Repo.REFRESH_MIN) } }, busy = loading)
                    }
                    if (lines.isEmpty() && progress.second > 0 && progress.first >= progress.second) Hint(stringResource(R.string.no_lines_here))
                    else if (lines.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.mmetem55.vardimi.ui.components.ShimmerBox(Modifier.fillMaxWidth().height(42.dp))
                        com.mmetem55.vardimi.ui.components.ShimmerBox(Modifier.fillMaxWidth(0.75f).height(42.dp))
                        Hint("${progress.first}/${progress.second}")
                    }
                    else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(lines, key = { it }) { l ->
                                val fetched = results.containsKey(l)
                                FilterChip(filter == l, {
                                    if (filter == l) filter = null else { filter = l; if (!fetched) scope.launch { fetch(listOf(l), Repo.LINE_TTL) } }
                                }, { Text(l) }, leadingIcon = if (fetched && filter != l) ({ Icon(Icons.Filled.Refresh, null, Modifier.size(0.dp)) }) else null)
                            }
                        }
                        val all = (filter?.let { listOf(it) } ?: results.keys.toList()).flatMap { l -> results[l].orEmpty().map { e -> l to e } }.sortedBy { it.second.minutes }
                        androidx.compose.animation.AnimatedContent(
                            targetState = filter to all.take(10),
                            transitionSpec = {
                                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180))
                                    .let { fin -> androidx.compose.animation.ContentTransform(fin, androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))) }
                            },
                            label = "etaList",
                        ) { (_, shown) ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shown.forEach { (l, e) -> EtaRow(l, e, showBadge = true, onClick = { onOpenLine(l) }) }
                            }
                        }
                        val done = (filter?.let { listOf(it) } ?: results.keys.toList()).let { it.isNotEmpty() && it.all { l -> ages.containsKey(l) } }
                        if (all.isEmpty() && done && !loading && planned.isEmpty() && departing.isEmpty()) Hint(stringResource(R.string.no_eta))
                        if (throttled) Hint(stringResource(R.string.throttled))
                        if (failed.isNotEmpty()) ServiceAlert(stringResource(R.string.live_down, lastError), stringResource(R.string.eta_failed, failed.joinToString(" · ")))
                        if (planned.isNotEmpty()) {
                            Text(stringResource(R.string.planned_title), style = MaterialTheme.typography.titleSmall)
                            planned.forEach { BoardRow(it, { onOpenLine(it.hat) }, approx = true) }
                            Hint(stringResource(R.string.planned_note))
                        }
                        ages.values.minOrNull()?.takeIf { it >= 0 }?.let { Hint(stringResource(R.string.updated_ago, (it / 1000).toInt())) }
                    }
                }
            }
            item { SectionTitle(stringResource(R.string.lines_at_stop) + " (${lines.size})") }
            items(lines, key = { "l-$it" }) { l ->
                val h = hats.firstOrNull { it.code == l }
                CompactRow(l, h?.name ?: l, h?.let { "%.1f km · ${it.tarife}".format(it.km) }, { onOpenLine(l) },
                    trailing = { StarButton(l in favLines) { Repo.toggleFavLine(l) } })
            }
        }
    }
}

/** One line of the departure board: where it goes, the planned times and the minutes until the next one. */
@Composable
private fun BoardRow(b: Repo.Board, onClick: () -> Unit, approx: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val wait = Repo.minutesUntil(b.times.first())
    Row(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Monogram(b.hat, large = false)
        Column(Modifier.weight(1f)) {
            Text("→ " + b.dest, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Hint(b.times.joinToString(" · ") { (if (approx) "~" else "") + "%02d:%02d".format(it / 60, it % 60) })
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (wait == 0) stringResource(R.string.arriving) else (if (approx) "~" else "") + wait, style = MaterialTheme.typography.titleLarge, color = cs.primary)
            if (wait > 0) Hint(stringResource(R.string.min_short))
        }
    }
}
