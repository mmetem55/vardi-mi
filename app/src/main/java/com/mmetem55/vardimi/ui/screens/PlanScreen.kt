package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassPill
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Accessible
import kotlinx.coroutines.launch
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.data.TripHistory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.Color
import com.mmetem55.vardimi.data.Planner
import com.mmetem55.vardimi.ui.components.SmallButton
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.components.stopMeta
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.lastLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Place(val name: String, val lat: Double, val lon: Double)

private fun modeIcon(m: Planner.Mode) = when (m) {
    Planner.Mode.Bus -> Icons.Filled.DirectionsBus; Planner.Mode.Metrobus -> Icons.Filled.Train; Planner.Mode.Rail -> Icons.Filled.Subway
    Planner.Mode.Minibus -> Icons.Filled.AirportShuttle; Planner.Mode.Ferry -> Icons.Filled.DirectionsBoat
}
private fun modeColor(m: Planner.Mode, primary: Color) = when (m) {
    Planner.Mode.Bus -> primary; Planner.Mode.Metrobus -> Color(0xFFD32F2F); Planner.Mode.Rail -> Color(0xFF3D6FE0)
    Planner.Mode.Minibus -> Color(0xFFB26A00); Planner.Mode.Ferry -> Color(0xFF00838F)
}

/** Journey planner: the native engine (rust/src/router.rs) weighs every connection of every mode, with transfers, and returns the best options. */
/** What the journey search is showing; it outlives the screen so opening the map and going back loses nothing. */
class PlanState {
    val from = mutableStateOf<Place?>(null)
    val to = mutableStateOf<Place?>(null)
    val plans = mutableStateOf<List<Planner.Itinerary>?>(null)
    val open = mutableStateOf(0)
    val excludedModes = mutableStateOf(emptySet<Planner.Mode>())
    val scroll = androidx.compose.foundation.lazy.LazyListState()
    var shownFor = ""
    var useMyLocation = false // start from where the user is, as soon as that is known
}


private enum class PlanFilter(val labelRes: Int, val icon: ImageVector, val alwaysShow: Boolean = false) {
    ALL(R.string.pf_all, Icons.Filled.Tune, alwaysShow = true),
    LESS_WALK(R.string.pf_less_walk, Icons.AutoMirrored.Filled.DirectionsWalk, alwaysShow = true),
    FEWEST_TRANSFERS(R.string.pf_fewest_transfers, Icons.Filled.SwapHoriz, alwaysShow = true),
    CHEAPEST(R.string.pf_cheapest, Icons.Filled.Savings, alwaysShow = true),
    DIRECT(R.string.pf_direct, Icons.AutoMirrored.Filled.ArrowForward),
    MAX_ONE_TRANSFER(R.string.pf_max_one, Icons.AutoMirrored.Filled.CompareArrows),
    SHORT_WALK(R.string.pf_short_walk, Icons.AutoMirrored.Filled.Accessible),
    RAIL_ONLY(R.string.pf_rail_only, Icons.Filled.Train),
    IETT_ONLY(R.string.pf_iett_only, Icons.Filled.DirectionsBus),
    WITH_BUS(R.string.pf_with_bus, Icons.Filled.DirectionsBus),
    WITH_METROBUS(R.string.pf_metrobus, Icons.Filled.AirportShuttle),
    WITH_RAIL(R.string.pf_with_rail, Icons.Filled.Subway),
    WITH_MINIBUS(R.string.pf_minibus, Icons.Filled.DirectionsTransit),
    WITH_FERRY(R.string.pf_ferry, Icons.Filled.DirectionsBoat),
}

private fun walkMinutes(it: Planner.Itinerary): Int =
    it.legs.filterIsInstance<Planner.Walk>().sumOf { it.minutes }

private fun rideLegs(it: Planner.Itinerary): List<Planner.Ride> =
    it.legs.filterIsInstance<Planner.Ride>()

private fun applyPlanFilter(list: List<Planner.Itinerary>, filter: PlanFilter): List<Planner.Itinerary> = when (filter) {
    PlanFilter.ALL -> list
    PlanFilter.LESS_WALK -> list.sortedWith(compareBy({ walkMinutes(it) }, { it.minutes }))
    PlanFilter.FEWEST_TRANSFERS -> list.sortedWith(compareBy({ rideLegs(it).size }, { it.minutes }))
    PlanFilter.CHEAPEST -> list.sortedWith(compareBy({ rideLegs(it).size }, { walkMinutes(it) }, { it.minutes }))
    PlanFilter.DIRECT -> list.filter { rideLegs(it).size <= 1 }
    PlanFilter.MAX_ONE_TRANSFER -> list.filter { rideLegs(it).size <= 2 }
    PlanFilter.SHORT_WALK -> list.filter { walkMinutes(it) <= 10 }
    PlanFilter.RAIL_ONLY -> list.filter { val r = rideLegs(it); r.isNotEmpty() && r.all { l -> l.pattern.mode == Planner.Mode.Rail } }
    PlanFilter.IETT_ONLY -> list.filter { val r = rideLegs(it); r.isNotEmpty() && r.all { l -> l.pattern.mode == Planner.Mode.Bus || l.pattern.mode == Planner.Mode.Metrobus } }
    PlanFilter.WITH_BUS -> list.filter { rideLegs(it).any { l -> l.pattern.mode == Planner.Mode.Bus } }
    PlanFilter.WITH_METROBUS -> list.filter { rideLegs(it).any { l -> l.pattern.mode == Planner.Mode.Metrobus } }
    PlanFilter.WITH_RAIL -> list.filter { rideLegs(it).any { l -> l.pattern.mode == Planner.Mode.Rail } }
    PlanFilter.WITH_MINIBUS -> list.filter { rideLegs(it).any { l -> l.pattern.mode == Planner.Mode.Minibus } }
    PlanFilter.WITH_FERRY -> list.filter { rideLegs(it).any { l -> l.pattern.mode == Planner.Mode.Ferry } }
}

@Composable
private fun CompactPlanPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    count: Int?,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primary else cs.surfaceContainerLow, tween(180), label = "pillBg")
    val fg by animateColorAsState(if (selected) cs.onPrimary else cs.onSurface, tween(180), label = "pillFg")
    val borderColor by animateColorAsState(if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.55f), tween(180), label = "pillBorder")
    Row(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = fg)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
        if (count != null && count > 0) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) fg.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) fg.copy(alpha = 0.16f) else cs.surfaceContainerHigh)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

private fun avoidModeLabelRes(m: Planner.Mode) = when (m) {
    Planner.Mode.Bus -> R.string.pf_avoid_bus
    Planner.Mode.Metrobus -> R.string.pf_avoid_metrobus
    Planner.Mode.Rail -> R.string.pf_avoid_rail
    Planner.Mode.Minibus -> R.string.pf_avoid_minibus
    Planner.Mode.Ferry -> R.string.pf_avoid_ferry
}

@Composable
private fun AvoidModePill(
    mode: Planner.Mode,
    excluded: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (excluded) cs.errorContainer else cs.surfaceContainerLow, tween(180), label = "avoidBg")
    val fg by animateColorAsState(if (excluded) cs.onErrorContainer else cs.onSurfaceVariant, tween(180), label = "avoidFg")
    val borderColor by animateColorAsState(if (excluded) cs.error.copy(alpha = 0.6f) else cs.outlineVariant.copy(alpha = 0.45f), tween(180), label = "avoidBorder")
    Row(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(if (excluded) Icons.Filled.Block else modeIcon(mode), contentDescription = null, modifier = Modifier.size(14.dp), tint = fg)
        Text(
            stringResource(avoidModeLabelRes(mode)),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (excluded) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun PlanScreen(ms: MapState, state: PlanState, onBack: () -> Unit, onOpenLine: (String, Int?) -> Unit, onOpenTransit: (String) -> Unit = {}, onOpenRail: (Int) -> Unit = {}, onPoi: (PoiSet) -> Unit = {}) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    var from by state.from
    var to by state.to
    var picking by remember { mutableIntStateOf(0) } // 0 none, 1 from, 2 to
    val prog by Repo.routeProgress.collectAsState()
    var plans by state.plans
    var busy by remember { mutableStateOf(false) }
    var open by state.open
    var excludedModes by state.excludedModes
    var filter by rememberSaveable { mutableStateOf(PlanFilter.ALL) }
    var history by remember { mutableStateOf(TripHistory.journeys(ctx)) }
    LaunchedEffect(Unit) { Planner.ensure(ctx) } // the network is built while the places are still being chosen
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var allowed by remember { mutableIntStateOf(0) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { allowed++ }
    LaunchedEffect(allowed) {
        if (!state.useMyLocation || from != null) return@LaunchedEffect
        if (!com.mmetem55.vardimi.ui.map.Locator.allowed(ctx)) {
            if (allowed == 0) permission.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
            return@LaunchedEffect
        }
        val me = ms.user ?: lastLocation(ctx) ?: com.mmetem55.vardimi.ui.map.Locator.fresh(ctx) ?: return@LaunchedEffect
        state.useMyLocation = false
        if (from == null) from = Place(ctx.getString(R.string.my_location), me.latitude, me.longitude)
    }
    LaunchedEffect(from, to, prog.first / 100, excludedModes) {
        val f = from; val t = to
        if (f == null || t == null) { plans = null; state.shownFor = ""; return@LaunchedEffect }
        // coming back from the map or a line page: the same question keeps its answer and the open card
        val mask = excludedModes.fold(0) { acc, m -> acc or (1 shl m.ordinal) }
        val ask = "${f.lat},${f.lon},${t.lat},${t.lon},${prog.first / 100},$mask"
        if (ask == state.shownFor && plans != null) return@LaunchedEffect
        busy = true
        val ready = Planner.ensure(ctx)
        plans = if (!ready) emptyList() else withContext(Dispatchers.Default) {
            Planner.plan(f.name, f.lat, f.lon, t.name, t.lat, t.lon, excludedModes = excludedModes)
        }
        open = 0; busy = false; state.shownFor = ask
        if (!plans.isNullOrEmpty()) { TripHistory.addJourney(ctx, TripHistory.Journey(TripHistory.Spot(f.name, f.lat, f.lon), TripHistory.Spot(t.name, t.lat, t.lon))); history = TripHistory.journeys(ctx) }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.tile_plan), stringResource(R.string.plan_sub), Modifier.padding(top = 8.dp), onBack)
        SectionCard(modifier = Modifier.padding(16.dp, 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaceField(Icons.Filled.TripOrigin, from?.name, stringResource(R.string.from_where)) { picking = 1 }
                    PlaceField(Icons.Filled.Place, to?.name, stringResource(R.string.to_where)) { picking = 2 }
                }
                IconButton({ val a = from; from = to; to = a }) { Icon(Icons.Filled.SwapVert, stringResource(R.string.swap)) }
            }
        }
        if (prog.second > 0 && prog.first < prog.second) Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Hint(stringResource(R.string.plan_loading, prog.first, prog.second))
        }
        val list = plans
        when {
            busy && list == null -> Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Hint(stringResource(R.string.plan_building)) }
            list == null && history.isEmpty() -> Box(Modifier.padding(24.dp)) { Hint(stringResource(R.string.plan_empty)) }
            list == null -> LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "h") { SectionTitle(stringResource(R.string.recent_journeys)) { TextButton({ TripHistory.clearJourneys(ctx); history = emptyList() }) { Text(stringResource(R.string.clear)) } } }
                items(history.size, key = { "j$it" }) { i ->
                    val j = history[i]
                    // "my location" means where the user is now, not where they were then
                    fun place(sp: TripHistory.Spot) = if (sp.name == ctx.getString(R.string.my_location)) (ms.user ?: lastLocation(ctx))?.let { Place(sp.name, it.latitude, it.longitude) } ?: Place(sp.name, sp.lat, sp.lon) else Place(sp.name, sp.lat, sp.lon)
                    CompactRow(null, j.to.name, j.from.name, { from = place(j.from); to = place(j.to) }, badgeContent = { Icon(Icons.Filled.History, null, tint = cs.primary) })
                }
            }
            list.isEmpty() -> Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (excludedModes.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    items(Planner.Mode.entries, key = { "avoid_${it.name}" }) { m ->
                        val isExcluded = m in excludedModes
                        AvoidModePill(mode = m, excluded = isExcluded) {
                            excludedModes = if (isExcluded) excludedModes - m
                            else if (excludedModes.size < Planner.Mode.entries.size - 1) excludedModes + m
                            else excludedModes
                            filter = PlanFilter.ALL
                            open = 0
                        }
                    }
                }
                }
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint(stringResource(R.string.plan_none))
                    if (excludedModes.isNotEmpty()) {
                        TextButton({ excludedModes = emptySet(); filter = PlanFilter.ALL }) { Text(stringResource(R.string.pf_reset_avoid)) }
                    }
                }
            }
            else -> {
                val filtered = remember(list, filter) { applyPlanFilter(list, filter) }
                val availableFilters = remember(list) {
                    PlanFilter.entries.mapNotNull { f ->
                        val hits = applyPlanFilter(list, f).size
                        if (f.alwaysShow || hits > 0) f to hits else null
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    items(availableFilters, key = { it.first.name }) { (f, hits) ->
                        val showCount = !f.alwaysShow || f == PlanFilter.ALL
                        CompactPlanPill(
                            label = stringResource(f.labelRes),
                            icon = f.icon,
                            selected = filter == f,
                            count = if (showCount) hits else null,
                            onClick = { filter = f; open = 0 },
                        )
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    items(Planner.Mode.entries, key = { "avoid_${it.name}" }) { m ->
                        val isExcluded = m in excludedModes
                        AvoidModePill(mode = m, excluded = isExcluded) {
                            excludedModes = if (isExcluded) excludedModes - m
                            else if (excludedModes.size < Planner.Mode.entries.size - 1) excludedModes + m
                            else excludedModes
                            filter = PlanFilter.ALL
                            open = 0
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Hint(stringResource(R.string.pf_empty))
                        TextButton({ filter = PlanFilter.ALL }) { Text(stringResource(R.string.pf_show_all)) }
                    }
                } else LazyColumn(state = state.scroll, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(filtered, key = { i, it -> filter.name + i + it.minutes + it.legs.size }) { i, it ->
                    ItineraryCard(it, i == 0, open == i, { open = if (open == i) -1 else i }, onOpenLine, onOpenTransit, onOpenRail) {
                        val start = from!!; val end = to!!; val legs = it.legs
                        val pts = ArrayList<Poi>()
                        pts += Poi("o", start.lat, start.lon, start.name, null, 0xFF16A34A.toInt(), kind = "origin")
                        legs.forEachIndexed { n, leg -> if (leg is Planner.Ride) { pts += Poi("b$n", leg.path.first().first, leg.path.first().second, leg.from, leg.pattern.badge, com.mmetem55.vardimi.data.RouteGeometry.color(leg.pattern.mode), kind = stopKind(leg.pattern.mode)); pts += Poi("a$n", leg.path.last().first, leg.path.last().second, leg.to, leg.pattern.badge, com.mmetem55.vardimi.data.RouteGeometry.color(leg.pattern.mode), kind = stopKind(leg.pattern.mode)) } }
                        pts += Poi("d", end.lat, end.lon, end.name, null, 0xFFDC2626.toInt(), kind = "dest")
                        scope.launch {
                            // rides follow the line's geometry and walks follow streets; worked out off the main thread
                            val parts = withContext(Dispatchers.Default) { com.mmetem55.vardimi.data.RouteGeometry.of(ctx, start.lat to start.lon, end.lat to end.lon, legs) }
                            onPoi(PoiSet(ctx.getString(R.string.tile_plan), pts, parts.flatMap { p -> p.points }, parts = parts))
                        }
                    }
                }
                }
            }
        }
    }
    if (picking != 0) PlacePicker(ms, onDismiss = { picking = 0 }) { p -> if (picking == 1) from = p else to = p; picking = 0 }
}

@Composable
private fun ItineraryCard(it: Planner.Itinerary, best: Boolean, expanded: Boolean, onToggle: () -> Unit, onOpenLine: (String, Int?) -> Unit, onOpenTransit: (String) -> Unit, onOpenRail: (Int) -> Unit, onMap: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (best) cs.primaryContainer.copy(alpha = .55f) else cs.surfaceContainerLow).clickable(onClick = onToggle).animateContentSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                it.legs.forEachIndexed { n, leg ->
                    if (n > 0) Icon(Icons.Filled.ChevronRight, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                    when (leg) {
                        is Planner.Walk -> Row(Modifier.glassPill(RoundedCornerShape(50), containerColor = cs.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, Modifier.size(16.dp)); Text("${leg.minutes}", style = MaterialTheme.typography.labelMedium)
                        }
                        is Planner.Ride -> Row(Modifier.clip(RoundedCornerShape(50)).background(modeColor(leg.pattern.mode, cs.primary)).padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(modeIcon(leg.pattern.mode), null, Modifier.size(15.dp), tint = Color.White); Text(leg.pattern.badge, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${it.minutes} ${stringResource(R.string.min_short)}", style = MaterialTheme.typography.titleLarge, color = cs.primary)
                Hint(when (it.transfers) { 0 -> stringResource(R.string.plan_direct); 1 -> stringResource(R.string.plan_transfer_one); else -> stringResource(R.string.plan_transfers, it.transfers) })
            }
        }
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                it.legs.forEach { leg ->
                    when (leg) {
                        is Planner.Walk -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant)
                            Text(stringResource(R.string.plan_walk_to, fmtDist(leg.meters), leg.minutes, leg.to ?: ""), style = MaterialTheme.typography.bodyMedium)
                        }
                        is Planner.Ride -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                            when (leg.pattern.mode) { Planner.Mode.Bus, Planner.Mode.Metrobus -> onOpenLine(leg.pattern.key, null); else -> if (leg.pattern.key.startsWith("t:")) onOpenTransit(leg.pattern.key.removePrefix("t:")) else leg.pattern.key.toIntOrNull()?.let(onOpenRail) }
                        }.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                            Icon(modeIcon(leg.pattern.mode), null, Modifier.size(22.dp), tint = modeColor(leg.pattern.mode, cs.primary))
                            Column(Modifier.weight(1f)) {
                                Text("${leg.pattern.badge} · ${stringResource(R.string.plan_toward, leg.pattern.head)}", style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(R.string.plan_board, leg.from), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.plan_alight, leg.to), style = MaterialTheme.typography.bodyMedium)
                                Hint("${leg.stops} ${stringResource(R.string.stop_count)} · ${leg.minutes} ${stringResource(R.string.min_short)} · " + stringResource(R.string.plan_wait, leg.wait))
                            }
                        }
                    }
                }
                SmallButton(stringResource(R.string.show_on_map), onMap, Icons.Filled.Map, filled = true)
            }
        }
    }
}

@Composable
internal fun PlaceField(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String?, hint: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().glassPill(RoundedCornerShape(16.dp), containerColor = cs.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = cs.primary)
        Text(value ?: hint, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (value == null) cs.onSurfaceVariant else cs.onSurface)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlacePicker(ms: MapState, onDismiss: () -> Unit, extra: List<Place> = emptyList(), onPick: (Place) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    fun pickCurrentLocation() {
        scope.launch {
            val loc = ms.user ?: lastLocation(ctx) ?: com.mmetem55.vardimi.ui.map.Locator.fresh(ctx)
            if (loc != null) {
                ms.user = loc
                onPick(Place(ctx.getString(R.string.my_location), loc.latitude, loc.longitude))
            } else {
                android.widget.Toast.makeText(ctx, R.string.location_unavailable, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val locPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (com.mmetem55.vardimi.ui.map.Locator.allowed(ctx)) pickCurrentLocation()
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(.9f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchField(q, { q = it }, stringResource(R.string.place_search))
            PlaceFinder(ms, q, { onPick(Place(it.name, it.lat, it.lon)) },
                extra = extra.map { com.mmetem55.vardimi.data.Places.Place(it.name, it.lat, it.lon, "", "stop") },
                onMyLocation = {
                    if (!com.mmetem55.vardimi.ui.map.Locator.allowed(ctx)) {
                        locPermLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                    } else {
                        pickCurrentLocation()
                    }
                })
        }
    }
}

/** Marker kind of a boarding or alighting stop. */
private fun stopKind(mode: Planner.Mode) = when (mode) { Planner.Mode.Rail -> "rail"; Planner.Mode.Ferry -> "ferry"; Planner.Mode.Minibus -> "minibus"; else -> "stop" }
