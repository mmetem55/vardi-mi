package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Traffic
import com.mmetem55.vardimi.system.S
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.PillChip
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.Tile
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.components.stopMeta
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.lastLocation
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StopHit(val idx: Int, val meters: Int)

fun fmtDist(m: Int) = if (m < 1000) "$m m" else "%.1f km".format(m / 1000.0)

/** Home: one search box for lines and stops, quick actions, favourites, nearby stops, recent searches, latest announcements. */
@Composable
fun HomeScreen(
    ms: MapState, onLine: (String) -> Unit, onStop: (Int) -> Unit, onPlan: () -> Unit, onLines: () -> Unit,
    onStops: () -> Unit, onTraffic: () -> Unit, onNews: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val hats by Repo.hats.collectAsState(); val db by Repo.stops.collectAsState()
    val favL by Repo.favLines.collectAsState(); val favS by Repo.favStops.collectAsState()
    val recents by Repo.recents.collectAsState(); val tIndex by Traffic.index.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    val key = trLower(q.trim())

    val hatHits = remember(hats, key) {
        if (key.isEmpty()) emptyList() else {
            val starts = hats.filter { trLower(it.code).startsWith(key) }
            (starts + hats.filter { it !in starts && (trLower(it.code).contains(key) || trLower(it.name).contains(key)) }).take(6)
        }
    }
    var stopHits by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(db, key) {
        val d = db
        stopHits = if (d == null || key.length < 2) emptyList() else withContext(Dispatchers.Default) {
            val out = ArrayList<Int>()
            for (i in 0 until d.size) if (trLower(d.names[i]).contains(key) || d.codes[i].toString().startsWith(key)) { out += i; if (out.size >= 6) break }
            out
        }
    }

    val me = remember { ms.user ?: lastLocation(ctx) }
    var nearby by remember { mutableStateOf<List<StopHit>>(emptyList()) }
    LaunchedEffect(db) {
        val d = db ?: return@LaunchedEffect; val p = me ?: return@LaunchedEffect
        nearby = withContext(Dispatchers.Default) {
            Native.nearest(p.latitude, p.longitude, 3).map { i ->
                val x = Math.toRadians(d.lon[i] - p.longitude) * Math.cos(Math.toRadians(p.latitude)); val y = Math.toRadians(d.lat[i] - p.latitude)
                StopHit(i, (Math.sqrt(x * x + y * y) * 6371000).toInt())
            }
        }
    }
    val news by produceState<List<com.mmetem55.vardimi.data.Announcement>?>(null) { value = runCatching { Repo.announcements() }.getOrNull() }

    val greet = stringResource(when (Calendar.getInstance(Repo.IST).get(Calendar.HOUR_OF_DAY)) { in 5..11 -> R.string.greet_morning; in 12..17 -> R.string.greet_afternoon; in 18..21 -> R.string.greet_evening; else -> R.string.greet_night })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(key = "hero") {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                    .background(Brush.verticalGradient(listOf(cs.primaryContainer, cs.surface))).statusBarsPadding().padding(20.dp, 16.dp, 20.dp, 22.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_bus_mono), null, Modifier.size(44.dp), tint = cs.primary)
                    Column(Modifier.weight(1f)) {
                        Text(greet, style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer.copy(alpha = .75f))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = cs.onPrimaryContainer)
                    }
                    tIndex?.let { ti ->
                        Row(Modifier.clip(CircleShape).background(cs.surface.copy(alpha = .7f)).clickable(onClick = onTraffic).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Traffic, null, Modifier.size(18.dp), tint = cs.primary)
                            Text("%$ti", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                SearchField(q, { q = it }, stringResource(R.string.search_all))
            }
        }

        if (key.isNotEmpty()) {
            if (hatHits.isEmpty() && stopHits.isEmpty()) item(key = "none") { Box(Modifier.padding(horizontal = 20.dp)) { Hint(stringResource(R.string.no_result)) } }
            if (hatHits.isNotEmpty()) item(key = "hl") { SectionTitle(stringResource(R.string.tab_lines), Modifier.padding(horizontal = 16.dp)) }
            items(hatHits, key = { "h" + it.code }) { h ->
                CompactRow(h.code, h.name, "%.1f km · ${h.tarife}".format(h.km), { Repo.addRecent("L:${h.code}"); onLine(h.code) }, Modifier.padding(horizontal = 16.dp),
                    trailing = { StarButton(h.code in favL) { Repo.toggleFavLine(h.code) } })
            }
            if (stopHits.isNotEmpty()) item(key = "sl") { SectionTitle(stringResource(R.string.tab_stops), Modifier.padding(horizontal = 16.dp)) }
            items(stopHits, key = { "s" + it }) { i ->
                val d = db!!
                CompactRow(null, d.names[i], stopMeta(d.ilce[i], d.yon[i], d.codes[i]), { Repo.addRecent("S:${d.codes[i]}"); onStop(d.codes[i]) }, Modifier.padding(horizontal = 16.dp), stop = true,
                    trailing = { StarButton(d.codes[i].toString() in favS) { Repo.toggleFavStop(d.codes[i]) } })
            }
            return@LazyColumn
        }

        item(key = "tiles") {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(Icons.Filled.NearMe, stringResource(R.string.tile_nearby), onStops, Modifier.weight(1f))
                Tile(Icons.Filled.Directions, stringResource(R.string.tile_plan), onPlan, Modifier.weight(1f), accent = true)
                Tile(Icons.Filled.DirectionsBus, stringResource(R.string.tab_lines), onLines, Modifier.weight(1f))
                Tile(Icons.Filled.Traffic, stringResource(R.string.traffic), onTraffic, Modifier.weight(1f))
            }
        }

        if (favL.isNotEmpty() || favS.isNotEmpty()) item(key = "favs") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.favorites), Modifier.padding(horizontal = 20.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favL.toList().sorted(), key = { "fl$it" }) { c -> PillChip(Repo.hat(c)?.name?.substringBefore(" - ") ?: c, { onLine(c) }, badge = c) }
                    items(favS.toList(), key = { "fs$it" }) { c -> PillChip(db?.let { d -> d.indexOf(c.toInt()).takeIf { it >= 0 }?.let { d.names[it] } } ?: c, { onStop(c.toInt()) }) }
                }
            }
        }

        if (nearby.isNotEmpty() && db != null) {
            item(key = "nh") { SectionTitle(stringResource(R.string.nearby), Modifier.padding(horizontal = 20.dp), trailing = { TextButton(onStops) { Text(stringResource(R.string.show_all_short)) } }) }
            items(nearby, key = { "n" + it.idx }) { n ->
                val d = db!!
                CompactRow(null, d.names[n.idx], listOf(d.yon[n.idx].takeIf { it.isNotBlank() }?.let { S(R.string.toward, it) }, Repo.linesAt(d.codes[n.idx]).take(6).joinToString(" · ").ifBlank { null }).filterNotNull().joinToString("  ·  ").ifBlank { d.ilce[n.idx] }, { Repo.addRecent("S:${d.codes[n.idx]}"); onStop(d.codes[n.idx]) }, Modifier.padding(horizontal = 16.dp), stop = true,
                    trailing = { Text(fmtDist(n.meters), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant) })
            }
        }

        if (recents.isNotEmpty()) item(key = "recent") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.recent), Modifier.padding(horizontal = 20.dp), trailing = { TextButton({ Repo.clearRecents() }) { Text(stringResource(R.string.clear)) } })
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recents, key = { it }) { r ->
                        val code = r.substring(2)
                        if (r.startsWith("L:")) PillChip(Repo.hat(code)?.name?.substringBefore(" - ") ?: code, { onLine(code) }, badge = code)
                        else PillChip(db?.let { d -> d.indexOf(code.toInt()).takeIf { it >= 0 }?.let { d.names[it] } } ?: code, { onStop(code.toInt()) })
                    }
                }
            }
        }

        news?.take(3)?.takeIf { it.isNotEmpty() }?.let { list ->
            item(key = "nwh") { SectionTitle(stringResource(R.string.tab_news), Modifier.padding(horizontal = 20.dp), trailing = { TextButton(onNews) { Text(stringResource(R.string.show_all_short)) } }) }
            items(list, key = { "nw${it.hat}${it.time}${it.msg.hashCode()}" }) { a ->
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLow).clickable { onLine(a.hat) }.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Monogram(a.hat, large = false)
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.msg, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
