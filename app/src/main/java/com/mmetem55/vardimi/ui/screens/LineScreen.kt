package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import com.mmetem55.vardimi.ui.components.glassCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.*
import com.mmetem55.vardimi.data.Announcement
import com.mmetem55.vardimi.data.Departure
import com.mmetem55.vardimi.data.Eta
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Vehicle
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.stopMeta
import com.mmetem55.vardimi.ui.map.MiniMap
import com.mmetem55.vardimi.data.Route
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.data.Variants
import com.mmetem55.vardimi.ui.components.DirOption
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.ServiceAlert
import com.mmetem55.vardimi.ui.components.VariantChips
import kotlinx.coroutines.launch

private sealed interface TItem { data class StopAt(val i: Int) : TItem; data class Gap(val i: Int) : TItem }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LineScreen(
    code: String, atStop: Int?, onBack: () -> Unit, onOpenStop: (Int) -> Unit, onShowMap: (dir: String, door: String?, variant: String?) -> Unit, onSwitch: (String) -> Unit,
) {
    val hats by Repo.hats.collectAsState()
    val favs by Repo.favLines.collectAsState()
    val bottomUp by Repo.bottomUp.collectAsState()
    val stopsDb by Repo.stops.collectAsState()
    val hat = hats.firstOrNull { it.code == code }
    var route by remember(code) { mutableStateOf(Repo.cachedRoute(code)) }
    var dir by rememberSaveable(code) { mutableStateOf("") }
    var plan by remember(code) { mutableStateOf<List<Departure>>(emptyList()) }
    var ann by remember(code) { mutableStateOf<List<Announcement>>(emptyList()) }
    var live by remember(code) { mutableStateOf(Repo.liveCached(code)) }
    var loading by remember { mutableStateOf(false) }
    var dayType by rememberSaveable { mutableStateOf(Repo.dayType()) }
    var variant by rememberSaveable(code, dir) { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val related = remember(code, hats) { Repo.relatedLines(code) }

    fun refresh(maxAge: Long) { scope.launch { loading = true; live = Repo.live(code, maxAge); Repo.quotaRefresh(); loading = false } }
    LaunchedEffect(code) {
        com.mmetem55.vardimi.data.UsageTracker.recordLine(if (Repo.isMetrobus(code)) "metrobus" else "bus", code, code)
        route = Repo.route(code); if (dir.isEmpty()) dir = route?.dirs?.keys?.let { k -> if ("G" in k) "G" else k.firstOrNull() } ?: ""
        plan = Repo.timetable(code)
        val statusAnn = Repo.lineStatus(code).map { msg -> Announcement(code, code, "Canlı", msg) }
        val infoAnn = Repo.lineServiceInfo(code)?.takeIf { it.status.trim() == "0" }?.let { listOf(Announcement(code, it.name.ifBlank { code }, "Durum", "Bu hat şu an hizmet dışı görünüyor.", "Hat Durumu")) }.orEmpty()
        ann = infoAnn + statusAnn + Repo.announcements().filter { it.hat == code }
        if (live == null || live!!.ageMs > Repo.LINE_TTL) refresh(Repo.LINE_TTL) // opening costs at most one call, and none if data is fresh
    }
    val extraName = stringResource(R.string.variant_other)
    val variants = remember(plan, dir) { Variants.of(plan, code, dir) { extraName.format(it) } }
    val shapesReady by Shapes.ready.collectAsState()
    // the stops of the chosen route (an extra route skips part of the main one)
    val stops = remember(route, dir, variant, shapesReady) { route?.dirs?.get(dir)?.let { Variants.stopsOn(code, dir, variant, it) } ?: emptyList() }
    val shownRoute = remember(code, dir, stops) { if (stops.isEmpty()) null else Route(code, mapOf(dir to stops)) }
    val inDir = remember(live, dir) { Variants.inDirection(live?.vehicles.orEmpty(), dir) }
    val vehicles = remember(inDir, variant, variants, shapesReady) {
        val vs = Variants.onRoute(inDir, variant, variants)
        Shapes.pick(code, dir, variant)?.let { Shapes.points(it) }?.let { (la, lo) -> Variants.headed(vs, la, lo) } ?: vs
    }

    // vehicle -> stop / between stops
    val placement = remember(shownRoute, dir, vehicles) {
        val atStopMap = HashMap<Int, MutableList<Vehicle>>(); val gapMap = HashMap<Int, MutableList<Vehicle>>()
        val r = shownRoute
        if (r != null) for (v in vehicles) {
            val p = Repo.place(r, dir, v) ?: continue
            val i = p.toInt(); val f = p - i
            when { f < 0.22 -> atStopMap.getOrPut(i) { ArrayList() } += v; f > 0.78 -> atStopMap.getOrPut(i + 1) { ArrayList() } += v; else -> gapMap.getOrPut(i) { ArrayList() } += v }
        }
        atStopMap to gapMap
    }
    val timeline = remember(stops, bottomUp) {
        val fwd = ArrayList<TItem>(); stops.indices.forEach { i -> fwd += TItem.StopAt(i); if (i < stops.size - 1) fwd += TItem.Gap(i) }
        if (bottomUp) fwd.reversed() else fwd
    }

    // stop-context ETA (when opened from a stop)
    var etas by remember(code, atStop) { mutableStateOf<List<Eta>>(emptyList()) }
    LaunchedEffect(live, atStop, route) { if (atStop != null) etas = Repo.etas(code, atStop, live?.vehicles ?: emptyList()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Box {
                        Row(Modifier.clip(RoundedCornerShape(12.dp)).then(if (related.isNotEmpty()) Modifier.clickable { menu = true } else Modifier), verticalAlignment = Alignment.CenterVertically) {
                            Monogram(code, large = false)
                            if (related.isNotEmpty()) { Spacer(Modifier.width(4.dp)); Icon(Icons.Filled.ArrowDropDown, null) }
                        }
                        DropdownMenu(menu, { menu = false }) {
                            related.forEach { h -> DropdownMenuItem({ Text("${h.code} · ${h.name}", maxLines = 1) }, { menu = false; onSwitch(h.code) }) }
                        }
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    StarButton(code in favs) { Repo.toggleFavLine(code) }
                    IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onShowMap(dir, null, variant) }); Spacer(Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 2.dp, 16.dp, 24.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(hat?.name ?: code, style = MaterialTheme.typography.titleLarge)
                    hat?.let {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip({}, { Text("%.1f km".format(it.km)) }, leadingIcon = { Icon(Icons.Filled.Route, null, Modifier.size(16.dp)) })
                            AssistChip({}, { Text("${it.minutes.toInt()} ${stringResource(R.string.min_short)}") }, leadingIcon = { Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp)) })
                            if (it.tarife.isNotBlank()) AssistChip({}, { Text(it.tarife) }, leadingIcon = { Icon(Icons.Filled.ConfirmationNumber, null, Modifier.size(16.dp)) })
                        }
                    }
                }
            }
            val dirs = route?.dirs?.keys?.toList() ?: emptyList()
            if (dirs.size > 1) item(key = "dirs") {
                DirectionSwitch(dirs.map { d -> DirOption(d, route?.dirs?.get(d)?.lastOrNull()?.name ?: d, live?.takeIf { it.ageMs >= 0 }?.let { Variants.inDirection(it.vehicles, d).size }, route?.dirs?.get(d)?.firstOrNull()?.name.orEmpty()) }, dir, { dir = it })
            }
            if (variants.isNotEmpty()) item(key = "variants-$dir") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    VariantChips(variants, variant, { c -> if (live == null) null else Variants.onRoute(inDir, c, variants).size }, { variant = it })
                    variants.firstOrNull { it.code == variant }?.let { v ->
                        Hint(listOfNotNull(v.name.ifBlank { null }, v.km.takeIf { it > 0 }?.let { "%.1f km".format(it) }).joinToString(" · "))
                        if (!v.hasShape) Hint(stringResource(R.string.variant_no_shape))
                    }
                }
            }
            live?.error?.let { err ->
                item(key = "live-down") {
                    val next = plan.filter { it.yon == dir && it.gunTipi == Repo.dayType() && (variant == null || it.guzergah == variant) && toMin(it.time) >= Repo.nowMinutes() }.map { it.time }.distinct().sorted().take(4)
                    ServiceAlert(
                        stringResource(R.string.live_down, err),
                        if (next.isEmpty()) stringResource(R.string.live_down_hint) else stringResource(R.string.live_down_next, stops.firstOrNull()?.name ?: code, next.joinToString(" · ")),
                        action = stringResource(R.string.retry), onAction = { if (!loading) refresh(Repo.REFRESH_MIN) },
                    )
                }
            }
            if (atStop != null) item {
                SectionCard(extraLarge = true) {
                    val sn = stopsDb?.let { d -> d.indexOf(atStop).takeIf { it >= 0 }?.let { d.names[it] } } ?: atStop.toString()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.arriving_at, sn), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    }
                    if (etas.isEmpty()) Hint(stringResource(R.string.no_eta)) else etas.take(6).forEach { EtaRow(code, it, showBadge = false) }
                }
            }
            item {
                Card(modifier = Modifier.glassCard(MaterialTheme.shapes.extraLarge, containerColor = MaterialTheme.colorScheme.surfaceContainerLow), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Box {
                        MiniMap(shownRoute, dir, vehicles, Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.extraLarge), variant) { onShowMap(dir, null, variant) }
                        Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { if (!loading) refresh(Repo.REFRESH_MIN) }, busy = loading)
                            IconAction(Icons.Filled.OpenInFull, stringResource(R.string.show_on_map), { onShowMap(dir, null, variant) })
                        }
                        val l = live
                        AssistChip({}, { Text(when { l == null -> "…"; l.throttled -> stringResource(R.string.throttled); l.ageMs < 0 -> stringResource(R.string.live_none); else -> "${vehicles.size} · " + stringResource(R.string.updated_ago, (l.ageMs.coerceAtLeast(0) / 1000).toInt()) }) },
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp), colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)))
                    }
                }
            }
            if (ann.isNotEmpty()) item {
                val cs = MaterialTheme.colorScheme
                SectionCard(stringResource(R.string.announcements_title)) {
                    ann.forEachIndexed { idx, a ->
                        if (idx > 0) {
                            HorizontalDivider(
                                Modifier.padding(vertical = 8.dp),
                                color = cs.outlineVariant.copy(alpha = 0.28f),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(a.msg, style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            val isLive = a.time.equals("Canlı", ignoreCase = true)
                            if (a.time.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        a.time,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isLive) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (isLive) cs.primaryContainer else cs.surfaceContainerHigh)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                    if (a.tip.isNotBlank()) Hint(a.tip)
                                }
                            }
                        }
                    }
                }
            }
            item { TimetableCard(plan, dir, dayType, { dayType = it }, variant, variants, Repo.timetableSavedAt(code)) }
            item {
                val cs = MaterialTheme.colorScheme
                Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.stops_title) + " (${stops.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.glassPill(RoundedCornerShape(12.dp), containerColor = cs.surfaceContainerHigh).clickable { Repo.setBottomUp(!bottomUp) }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.SwapVert, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(if (bottomUp) R.string.order_bottom_up else R.string.order_top_down), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (stops.size > 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.dep_stop), style = MaterialTheme.typography.labelSmall, color = cs.primary, fontWeight = FontWeight.Bold)
                            Text(stops.first().name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = cs.primary)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.arr_stop), style = MaterialTheme.typography.labelSmall, color = cs.primary, fontWeight = FontWeight.Bold)
                            Text(stops.last().name, style = MaterialTheme.typography.titleSmall, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (bottomUp) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(16.dp), tint = cs.primary)
                        Hint(stringResource(if (bottomUp) R.string.travel_up else R.string.travel_down))
                    }
                }
            }
            items(timeline, key = { t -> when (t) { is TItem.StopAt -> "s-$dir-${t.i}"; is TItem.Gap -> "g-$dir-${t.i}" } }) { t ->
                when (t) {
                    is TItem.StopAt -> {
                        val s = stops[t.i]
                        TimelineRow(first = t.i == 0, last = t.i == stops.size - 1, topCap = timeline.first() == t, bottomCap = timeline.last() == t, node = true, onClick = { onOpenStop(s.code) }) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), fontWeight = if (t.i == 0 || t.i == stops.size - 1 || s.code == atStop) FontWeight.Bold else FontWeight.Medium,
                                    color = if (s.code == atStop) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (t.i == 0 || t.i == stops.size - 1) Text(stringResource(if (t.i == 0) R.string.dep_stop else R.string.arr_stop), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Hint(stopMeta(s.ilce, stopsDb?.let { d -> d.indexOf(s.code).takeIf { it >= 0 }?.let { d.yon[it] } } ?: "", s.code))
                                placement.first[t.i]?.let { bs -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { bs.forEach { BusChip(it) { onShowMap(dir, it.door, variant) } } } }
                            }
                        }
                    }
                    is TItem.Gap -> {
                        val bs = placement.second[t.i]
                        TimelineRow(first = false, last = false, topCap = false, bottomCap = false, node = false, busOnRail = !bs.isNullOrEmpty(), travelUp = bottomUp, onClick = null) {
                            if (bs.isNullOrEmpty()) Spacer(Modifier.height(18.dp)) else FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { bs.forEach { BusChip(it) { onShowMap(dir, it.door, variant) } } }
                        }
                    }
                }
            }
        }
    }
}


/** One row of the vertical stop timeline: rail with node on the left, content on the right. */
@Composable
private fun TimelineRow(first: Boolean, last: Boolean, topCap: Boolean, bottomCap: Boolean, node: Boolean, busOnRail: Boolean = false, travelUp: Boolean? = null, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val rail = MaterialTheme.colorScheme.outlineVariant; val primary = MaterialTheme.colorScheme.primary; val surface = MaterialTheme.colorScheme.background
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Box(Modifier.width(44.dp).fillMaxHeight().drawBehind {
            val x = size.width / 2
            val y0 = if (topCap) size.height * (if (node) 0.38f else 0f) else 0f
            val y1 = if (bottomCap) size.height * (if (node) 0.38f else 1f) else size.height + 12.dp.toPx() // bridge the list's item spacing
            drawLine(rail, Offset(x, y0), Offset(x, y1), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            if (!node && travelUp != null && !busOnRail) { // small chevron on the rail: which way the bus travels
                val cy = size.height / 2; val w = 5.dp.toPx(); val h = 3.5.dp.toPx(); val dy = if (travelUp) -h else h
                drawLine(primary, Offset(x - w, cy - dy), Offset(x, cy + dy), 2.5.dp.toPx(), StrokeCap.Round); drawLine(primary, Offset(x + w, cy - dy), Offset(x, cy + dy), 2.5.dp.toPx(), StrokeCap.Round)
            }
            if (node) {
                val r = (if (first || last) 8.dp else 5.dp).toPx(); val cy = size.height * 0.38f
                drawCircle(surface, r + 2.dp.toPx(), Offset(x, cy)); drawCircle(if (first || last) primary else rail, r, Offset(x, cy))
                if (first || last) drawCircle(surface, r * 0.4f, Offset(x, cy))
            }
        }, contentAlignment = Alignment.Center) {
            if (busOnRail) Box(Modifier.size(24.dp).clip(CircleShape).background(primary), contentAlignment = Alignment.Center) { Icon(Icons.Filled.DirectionsBus, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onPrimary) }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun BusChip(v: Vehicle, onClick: () -> Unit) {
    Surface(onClick, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.DirectionsBus, null, Modifier.size(14.dp))
            Text(v.door, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            if (v.speed >= 0) Text("${v.speed.toInt()} ${stringResource(R.string.unit_kmh)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun EtaRow(line: String, e: Eta, showBadge: Boolean, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showBadge) Monogram(line, large = false)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (e.minutes <= 1) stringResource(R.string.arriving) else "${e.minutes} ${stringResource(R.string.min_short)}", style = MaterialTheme.typography.titleLarge)
                if (e.delayMin >= 2) Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
                    Text(stringResource(R.string.delay_late, e.delayMin), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
            Hint(listOfNotNull(e.vehicle.door, "%.1f km".format(e.meters / 1000.0), e.vehicle.speed.takeIf { it >= 0 }?.let { "${it.toInt()} ${stringResource(R.string.unit_kmh)}" }, if (e.trafficBased) stringResource(R.string.by_traffic) else stringResource(R.string.by_schedule)).joinToString(" · "))
        }
    }
}

private fun toMin(t: String): Int { val p = t.split(':'); return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0) }
