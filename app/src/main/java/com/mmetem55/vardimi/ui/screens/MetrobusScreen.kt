package com.mmetem55.vardimi.ui.screens

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.ui.map.PoiSet
import com.mmetem55.vardimi.ui.map.Poi
import androidx.compose.ui.platform.LocalContext
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.DirOption
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState

/** Only stops of the metrobüs lines (34, 34A, 34Z …), in travel order for the chosen direction; opening one shows live arrivals of metrobüs lines only. */
@Composable
fun MetrobusScreen(ms: MapState, onBack: () -> Unit, onStop: (Int) -> Unit, onLive: () -> Unit, onPoi: (PoiSet) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val hats by Repo.hats.collectAsState()
    var byDir by remember { mutableStateOf<Repo.MbDirs?>(null) }
    LaunchedEffect(hats.size) { if (hats.isNotEmpty()) byDir = Repo.metrobusByDir() }
    val pos = me(ms)
    var dir by rememberSaveable { mutableStateOf("G") }
    var q by rememberSaveable { mutableStateOf("") }
    val dirs = byDir?.stops?.keys?.sorted() ?: emptyList()
    val cur = if (dir in dirs) dir else dirs.firstOrNull() ?: "G"
    val list = remember(byDir, cur, q) {
        val k = trLower(q.trim()); byDir?.stops?.get(cur)?.filter { k.isEmpty() || trLower(it.name).contains(k) || it.lines.any { c -> trLower(c).startsWith(k) } }
    }
    ListPage(stringResource(R.string.menu_metrobus), Repo.metrobusLines().joinToString(" · "), onBack, list, { it.code }, stringResource(R.string.search_stops), q, { q = it },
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
        }) { s ->
        CompactRow(null, s.name, s.lines.joinToString(" · "), { onStop(s.code) }, stop = true, trailing = { Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) }); val f by Repo.favStops.collectAsState(); StarButton(s.code.toString() in f) { Repo.toggleFavStop(s.code) } })
    }
}

private const val METROBUS_COLOR = 0xFFE53935.toInt()

private fun trTitle(s: String) = com.mmetem55.vardimi.data.Tr.nice(s)
