package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.ui.components.DirOption
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only stops of the metrobüs lines (34, 34A, 34Z …), in travel order for the chosen direction; opening one shows live arrivals of metrobüs lines only. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetrobusScreen(ms: MapState, onBack: () -> Unit, onStop: (Int) -> Unit, onLive: () -> Unit, onPoi: (PoiSet) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val hats by Repo.hats.collectAsState()
    var byDir by remember { mutableStateOf<Repo.MbDirs?>(null) }
    LaunchedEffect(Unit) { com.mmetem55.vardimi.data.UsageTracker.recordLine("metrobus", "34", "Metrobüs") }
    LaunchedEffect(hats.size) { if (hats.isNotEmpty()) byDir = Repo.metrobusByDir() }
    val pos = me(ms)
    var dir by rememberSaveable { mutableStateOf("G") }
    var q by rememberSaveable { mutableStateOf("") }
    val dirs = byDir?.stops?.keys?.sorted() ?: emptyList()
    val cur = if (dir in dirs) dir else dirs.firstOrNull() ?: "G"
    val list = remember(byDir, cur, q) {
        val k = trLower(q.trim()); byDir?.stops?.get(cur)?.filter { k.isEmpty() || trLower(it.name).contains(k) || it.lines.any { c -> trLower(c).startsWith(k) } }
    }
    val mbColor = Color(METROBUS_COLOR)
    ListPage(
        stringResource(R.string.menu_metrobus),
        Repo.metrobusLines().joinToString(" · "),
        onBack,
        list,
        { it.code },
        stringResource(R.string.search_stops),
        q,
        { q = it },
        actions = {
            IconAction(Icons.Filled.Map, stringResource(R.string.metro_route_map), {
                val stops = byDir?.stops?.get(cur).orEmpty()
                if (stops.isNotEmpty()) scope.launch {
                    // 34G runs the whole corridor, so its road geometry draws the metrobus road
                    val line = withContext(Dispatchers.Default) { Shapes.pick("34G", cur)?.let { Shapes.points(it) }?.let { (la, lo) -> List(la.size) { la[it] to lo[it] } }.orEmpty() }
                    onPoi(PoiSet(ctx.getString(R.string.menu_metrobus), stops.map { Poi("m${it.code}", it.lat, it.lon, it.name, it.lines.joinToString(" · "), METROBUS_COLOR, "mstop:${it.code}", "stop") },
                        line = line.ifEmpty { stops.map { it.lat to it.lon } }, lineColor = METROBUS_COLOR))
                }
            })
            IconAction(Icons.Filled.DirectionsBus, stringResource(R.string.metrobus_live), onLive)
        },
        header = {
            if (dirs.size > 1) DirectionSwitch(dirs.map { d ->
                val stops = byDir?.stops?.get(d).orEmpty()
                DirOption(d, trTitle(byDir?.labels?.get(d) ?: stops.lastOrNull()?.name ?: d), null, trTitle(stops.firstOrNull()?.name.orEmpty()))
            }, cur, { dir = it })
        },
    ) { s ->
        val firstCode = list?.firstOrNull()?.code
        val lastCode = list?.lastOrNull()?.code
        val isFirst = s.code == firstCode
        val isLast = s.code == lastCode
        val hasSearch = q.isNotBlank()
        RailTimelineRow(
            lineColor = mbColor,
            first = isFirst && !hasSearch,
            last = isLast && !hasSearch,
            travelDown = true,
            gapBridge = 10.dp,
            trackWidth = 5.dp,
            onClick = { onStop(s.code) },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(end = 4.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        s.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        fontWeight = if (isFirst || isLast) FontWeight.Bold else FontWeight.Medium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if ((isFirst || isLast) && !hasSearch) {
                        Text(
                            if (isFirst) "İlk istasyon" else "Son istasyon",
                            style = MaterialTheme.typography.labelSmall,
                            color = mbColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    // Preserve Metrobüs's multi-line stop model with compact line badges
                    if (s.lines.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            s.lines.forEach { code ->
                                Text(
                                    code,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = mbColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(mbColor.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) })
                val f by Repo.favStops.collectAsState()
                StarButton(s.code.toString() in f) { Repo.toggleFavStop(s.code) }
            }
        }
    }
}

private const val METROBUS_COLOR = 0xFFE53935.toInt()

private fun trTitle(s: String) = com.mmetem55.vardimi.data.Tr.nice(s)
