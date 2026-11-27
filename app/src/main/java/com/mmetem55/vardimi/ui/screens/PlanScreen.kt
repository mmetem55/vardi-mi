package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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

/** Direct-connection planner: pick two places, get every line that runs from one to the other without a transfer. */
@Composable
fun PlanScreen(ms: MapState, onBack: () -> Unit, onOpenLine: (String, Int?) -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    var from by remember { mutableStateOf<Place?>(null) }
    var to by remember { mutableStateOf<Place?>(null) }
    var picking by remember { mutableIntStateOf(0) } // 0 none, 1 from, 2 to
    val prog by Repo.routeProgress.collectAsState()
    var trips by remember { mutableStateOf<List<Repo.Trip>?>(null) }
    LaunchedEffect(from, to, prog.first / 50) {
        val f = from; val t = to
        if (f == null || t == null) { trips = null; return@LaunchedEffect }
        Repo.loadAllRoutes()
        trips = withContext(Dispatchers.Default) { Repo.trips(f.lat, f.lon, t.lat, t.lon) }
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
        val list = trips
        when {
            list == null -> Box(Modifier.padding(24.dp)) { Hint(stringResource(R.string.plan_empty)) }
            list.isEmpty() -> Box(Modifier.padding(24.dp)) { Hint(stringResource(R.string.plan_none)) }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.hat + it.dir }) { t ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.surfaceContainerLow).clickable { onOpenLine(t.hat, t.from.code) }.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Monogram(t.hat, large = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(t.from.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("→ ${t.to.name}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint("${t.stops} ${stringResource(R.string.stop_count)} · ${stringResource(R.string.walk)} ${fmtDist(t.walkMeters)}")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("~${t.minutes}", style = MaterialTheme.typography.titleLarge, color = cs.primary)
                            Hint(stringResource(R.string.min_short))
                        }
                    }
                }
            }
        }
    }
    if (picking != 0) PlacePicker(ms, onDismiss = { picking = 0 }) { p -> if (picking == 1) from = p else to = p; picking = 0 }
}

@Composable
internal fun PlaceField(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String?, hint: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = cs.primary)
        Text(value ?: hint, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (value == null) cs.onSurfaceVariant else cs.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlacePicker(ms: MapState, onDismiss: () -> Unit, extra: List<Place> = emptyList(), onPick: (Place) -> Unit) {
    val ctx = LocalContext.current
    val db by Repo.stops.collectAsState()
    var q by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(db, q) {
        val d = db ?: return@LaunchedEffect; val k = trLower(q.trim())
        rows = if (k.length < 2) emptyList() else withContext(Dispatchers.Default) {
            val seen = HashSet<String>(); val out = ArrayList<Int>()
            for (i in 0 until d.size) if (trLower(d.names[i]).contains(k) && seen.add(d.names[i] + d.yon[i])) { out += i; if (out.size >= 40) break }
            out
        }
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(.9f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchField(q, { q = it }, stringResource(R.string.search_stops))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (q.isBlank()) item(key = "me") {
                    CompactRow(null, stringResource(R.string.my_location), null, {
                        (ms.user ?: lastLocation(ctx))?.let { onPick(Place(ctx.getString(R.string.my_location), it.latitude, it.longitude)) }
                    }, trailing = { Icon(Icons.Filled.MyLocation, null, Modifier.padding(end = 12.dp)) })
                }
                items(extra.filter { q.length >= 2 && trLower(it.name).contains(trLower(q.trim())) }.take(30), key = { "x" + it.name + it.lat }) { pl -> CompactRow(null, pl.name, null, { onPick(pl) }, stop = true) }
                items(rows, key = { it }) { i -> val d = db!!; CompactRow(null, d.names[i], stopMeta(d.ilce[i], d.yon[i], d.codes[i]), { onPick(Place(d.names[i], d.lat[i], d.lon[i])) }, stop = true) }
            }
        }
    }
}
