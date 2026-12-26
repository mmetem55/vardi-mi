package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.components.SmallButton
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.stopMeta

/** Local favourites (no account needed): lines and stops in one list. */
@Composable
fun FavoritesScreen(onLine: (String) -> Unit, onStop: (Int) -> Unit, onRailLine: (Int) -> Unit = {}, onRailStation: (Int) -> Unit = {}, onMinibusLine: (String) -> Unit = {}, onMinibusStop: (String) -> Unit = {}) {
    val favL by Repo.favLines.collectAsState(); val favS by Repo.favStops.collectAsState(); val db by Repo.stops.collectAsState()
    val hats by Repo.hats.collectAsState()
    val misc by Repo.favMisc.collectAsState()
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    var railLines by remember { mutableStateOf<List<com.mmetem55.vardimi.data.Extra.RailLine>>(emptyList()) }
    var railStations by remember { mutableStateOf<List<com.mmetem55.vardimi.data.Extra.RailStation>>(emptyList()) }
    val mbReady by com.mmetem55.vardimi.data.Transit.ready.collectAsState()
    LaunchedEffect(misc.isNotEmpty()) {
        if (misc.any { it.startsWith("R") }) { railLines = com.mmetem55.vardimi.data.Extra.railLines() ?: emptyList(); railStations = com.mmetem55.vardimi.data.Extra.railStations() ?: emptyList() }
        if (misc.any { it.startsWith("M") }) com.mmetem55.vardimi.data.Transit.load(ctx0)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.favorites), "${favL.size + favS.size + misc.size}", Modifier.padding(top = 12.dp))
        if (favL.isEmpty() && favS.isEmpty() && misc.isEmpty()) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(Icons.Filled.StarBorder, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp)); Text(stringResource(R.string.fav_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val notify by Repo.notifyOn.collectAsState()
        var allowed by remember { mutableStateOf(com.mmetem55.vardimi.system.Notifier.allowed(ctx)) }
        val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
            allowed = com.mmetem55.vardimi.system.Notifier.allowed(ctx); Repo.setNotify(ok && allowed); com.mmetem55.vardimi.system.Notifier.schedule(ctx)
        }
        val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + navPad), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (favL.isNotEmpty() && !(notify && allowed)) item(key = "notify") {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(androidx.compose.material.icons.Icons.Filled.NotificationsActive, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(stringResource(R.string.fav_notify_hint), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    SmallButton(stringResource(R.string.notify_enable), {
                        if (android.os.Build.VERSION.SDK_INT >= 33 && !com.mmetem55.vardimi.system.Notifier.allowed(ctx)) perm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        else { Repo.setNotify(true); com.mmetem55.vardimi.system.Notifier.ensureChannel(ctx); com.mmetem55.vardimi.system.Notifier.schedule(ctx); allowed = com.mmetem55.vardimi.system.Notifier.allowed(ctx) }
                    }, filled = true)
                }
            }
            if (favL.isNotEmpty()) item(key = "hl") { SectionTitle(stringResource(R.string.tab_lines)) }
            items(favL.toList().sorted(), key = { "l$it" }) { c ->
                val h = hats.firstOrNull { it.code == c }
                CompactRow(c, h?.name ?: c, h?.let { "%.1f km · ${it.tarife}".format(it.km) }, { onLine(c) }, trailing = { StarButton(true) { Repo.toggleFavLine(c) } })
            }
            if (favS.isNotEmpty()) item(key = "hs") { Spacer(Modifier.height(8.dp)); SectionTitle(stringResource(R.string.tab_stops)) }
            items(favS.toList(), key = { "s$it" }) { c ->
                val d = db; val i = d?.indexOf(c.toInt()) ?: -1
                CompactRow(null, if (i >= 0) d!!.names[i] else c, if (i >= 0) stopMeta(d!!.ilce[i], d.yon[i], c.toInt()) else c, { onStop(c.toInt()) }, stop = true, trailing = { StarButton(true) { Repo.toggleFavStop(c.toInt()) } })
            }
            val rl = misc.filter { it.startsWith("RL:") }.mapNotNull { k -> k.removePrefix("RL:").toIntOrNull() }
            val rs = misc.filter { it.startsWith("RS:") }.mapNotNull { k -> k.removePrefix("RS:").toIntOrNull() }
            if (rl.isNotEmpty() || rs.isNotEmpty()) item(key = "hr") { Spacer(Modifier.height(8.dp)); SectionTitle(stringResource(R.string.menu_rail)) }
            items(rl.sorted(), key = { "rl$it" }) { id ->
                val l = railLines.firstOrNull { it.id == id }
                CompactRow(l?.name ?: "$id", l?.desc ?: "", null, { onRailLine(id) }, trailing = { StarButton(true) { Repo.toggleFav("RL:$id") } })
            }
            items(rs.sorted(), key = { "rs$it" }) { id ->
                val st = railStations.firstOrNull { it.id == id }
                CompactRow(st?.line ?: "$id", st?.name ?: "$id", null, { onRailStation(id) }, trailing = { StarButton(true) { Repo.toggleFav("RS:$id") } })
            }
            val ml = misc.filter { it.startsWith("ML:") }.map { it.removePrefix("ML:") }
            val ms = misc.filter { it.startsWith("MS:") }.map { it.removePrefix("MS:") }
            if (ml.isNotEmpty() || ms.isNotEmpty()) item(key = "hm") { Spacer(Modifier.height(8.dp)); SectionTitle(stringResource(R.string.menu_minibus)) }
            items(ml.sorted(), key = { "ml$it" }) { id ->
                val r = if (mbReady) com.mmetem55.vardimi.data.Transit.route(id) else null
                CompactRow(r?.badge ?: "…", r?.title?.let { com.mmetem55.vardimi.data.Tr.nice(it) } ?: id, r?.subtitle?.takeIf { it.isNotBlank() }?.let { com.mmetem55.vardimi.data.Tr.nice(it) }, { onMinibusLine(id) }, trailing = { StarButton(true) { Repo.toggleFav("ML:$id") } })
            }
            items(ms.sorted(), key = { "ms$it" }) { id ->
                val st = if (mbReady) com.mmetem55.vardimi.data.Transit.stops[id] else null
                CompactRow(null, st?.let { com.mmetem55.vardimi.data.Transit.label(it) } ?: id, null, { onMinibusStop(id) }, stop = true, trailing = { StarButton(true) { Repo.toggleFav("MS:$id") } })
            }
        }
    }
}
