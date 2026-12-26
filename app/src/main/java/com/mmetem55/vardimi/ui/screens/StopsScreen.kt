package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.components.stopMeta
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.lastLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StopRow(val idx: Int, val sub: String, val meters: Int)


@Composable
fun StopsScreen(ms: MapState, onOpen: (Int) -> Unit, onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val db by Repo.stops.collectAsState()
    val favs by Repo.favStops.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var onlyFav by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf(ms.user ?: lastLocation(ctx)) }
    val locPerm = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (com.mmetem55.vardimi.ui.map.Locator.allowed(ctx)) {
            scope.launch {
                val fresh = ms.user ?: lastLocation(ctx) ?: com.mmetem55.vardimi.ui.map.Locator.fresh(ctx)
                if (fresh != null) { ms.user = fresh; me = fresh }
            }
        }
    }
    LaunchedEffect(ms.user) { if (ms.user != null) me = ms.user }
    var rows by remember { mutableStateOf<List<StopRow>>(emptyList()) }
    LaunchedEffect(db, q, onlyFav, favs, me) {
        val d = db ?: return@LaunchedEffect
        rows = withContext(Dispatchers.Default) {
            val k = trLower(q.trim())
            val (la, lo) = me?.let { it.latitude to it.longitude } ?: (41.0136 to 28.9550)
            fun dist(i: Int): Int { val x = Math.toRadians(d.lon[i] - lo) * Math.cos(Math.toRadians(la)); val y = Math.toRadians(d.lat[i] - la); return (Math.sqrt(x * x + y * y) * 6371000).toInt() }
            if (onlyFav) favs.mapNotNull { d.indexOf(it.toInt()).takeIf { i -> i >= 0 } }.map { StopRow(it, stopMeta(d.ilce[it], d.yon[it], d.codes[it]), dist(it)) }
            else if (k.isEmpty()) Native.nearest(la, lo, 40).map { i -> StopRow(i, stopMeta(d.ilce[i], d.yon[i], d.codes[i]), dist(i)) }
            else {
                val out = ArrayList<StopRow>()
                for (i in 0 until d.size) {
                    if (trLower(d.names[i]).contains(k) || d.codes[i].toString().startsWith(k)) { out += StopRow(i, stopMeta(d.ilce[i], d.yon[i], d.codes[i]), dist(i)); if (out.size >= 120) break }
                }
                out
            }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.tab_stops), db?.let { "${it.size}" }, Modifier.padding(top = 12.dp), onBack)
        SearchField(q, { q = it }, stringResource(R.string.search_stops), Modifier.padding(16.dp, 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    !onlyFav && q.isBlank(),
                    {
                        onlyFav = false; q = ""
                        if (!com.mmetem55.vardimi.ui.map.Locator.allowed(ctx)) {
                            locPerm.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                        } else if (me == null) {
                            scope.launch {
                                val fresh = ms.user ?: lastLocation(ctx) ?: com.mmetem55.vardimi.ui.map.Locator.fresh(ctx)
                                if (fresh != null) { ms.user = fresh; me = fresh }
                            }
                        }
                    },
                    { Text(stringResource(R.string.nearby)) },
                    leadingIcon = { Icon(Icons.Filled.NearMe, null, Modifier.size(18.dp)) }
                )
            }
            item { FilterChip(onlyFav, { onlyFav = !onlyFav }, { Text(stringResource(R.string.favorites)) }, leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(18.dp)) }) }
        }
        if (db == null) Text(stringResource(R.string.loading_db), Modifier.padding(24.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it.idx }) { r ->
                val d = db!!
                CompactRow(null, d.names[r.idx], r.sub, { onOpen(d.codes[r.idx]) }, stop = true,
                    trailing = {
                        if (me != null || q.isBlank()) Text(if (r.meters < 1000) "${r.meters} m" else "%.1f km".format(r.meters / 1000.0), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        StarButton(d.codes[r.idx].toString() in favs) { Repo.toggleFavStop(d.codes[r.idx]) }
                    })
            }
        }
    }
}
