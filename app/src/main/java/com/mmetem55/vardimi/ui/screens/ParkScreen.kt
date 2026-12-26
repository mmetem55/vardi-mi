package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassCard
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import kotlinx.coroutines.launch

@Composable
fun ParkScreen(ms: MapState, onBack: () -> Unit, onPoi: (PoiSet) -> Unit) {
    val cs = MaterialTheme.colorScheme; val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    var all by remember { mutableStateOf<List<Extra.Park>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    var onlyFree by rememberSaveable { mutableStateOf(false) }
    val pos = me(ms)
    fun load(force: Boolean) { scope.launch { busy = true; val r = Extra.parks(force); failed = r == null; if (r != null) all = r; busy = false } }
    LaunchedEffect(Unit) { load(false) }
    val list = remember(all, q, onlyFree, pos) {
        val k = trLower(q.trim())
        all?.filter { (k.isEmpty() || trLower(it.name).contains(k) || trLower(it.district).contains(k)) && (!onlyFree || (it.open && it.empty > 0)) }
            ?.sortedBy { p -> pos?.let { dist(it.first, it.second, p.lat, p.lon) } ?: 0 }?.let { l -> if (pos == null) l.sortedBy { it.name } else l }?.take(150)
    }
    fun parkColor(p: Extra.Park): Color { val r = if (p.capacity > 0) p.empty.toFloat() / p.capacity else 0f; return when { !p.open -> Color(0xFF8A8F98); r < .08f -> Color(0xFFE53935); r < .25f -> Color(0xFFE59A00); else -> Color(0xFF2E9E5B) } }
    fun parkSet(focus: Int?) = PoiSet(ctx.getString(R.string.menu_park), (all ?: emptyList()).map { p ->
        Poi("p${p.id}", p.lat, p.lon, p.name, (if (p.open) "${p.empty} / ${p.capacity} " + ctx.getString(R.string.free_short) else ctx.getString(R.string.closed)) + " · " + p.district + " · " + p.hours, parkColor(p).toArgb(), kind = "park")
    }, focus = focus?.let { "p$it" })
    ListPage(stringResource(R.string.menu_park), stringResource(R.string.menu_park_sub), onBack, list, { it.id }, stringResource(R.string.search_park), q, { q = it }, { load(true) }, busy,
        actions = { IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(parkSet(null)) }) },
        header = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(onlyFree, { onlyFree = !onlyFree }, { Text(stringResource(R.string.has_space)) })
                if (failed) Hint(stringResource(R.string.offline_hint))
            }
        }) { p ->
        val ratio = if (p.capacity > 0) (p.empty.toFloat() / p.capacity).coerceIn(0f, 1f) else 0f
        val color = when { !p.open -> cs.outline; ratio < .08f -> cs.error; ratio < .25f -> Color(0xFFE59A00); else -> Color(0xFF2E9E5B) }
        Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow).clickable { onPoi(parkSet(p.id)) }.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(cs.tertiaryContainer), contentAlignment = Alignment.Center) { Icon(Icons.Filled.LocalParking, null, Modifier.size(20.dp), tint = cs.onTertiaryContainer) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Hint(listOf(p.district, com.mmetem55.vardimi.data.Tr.title(p.type), p.hours, if (p.freeMin > 0) "${p.freeMin} ${stringResource(R.string.min_short)} ${stringResource(R.string.free_short)}" else null).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(cs.surfaceContainerHighest)) { Box(Modifier.fillMaxWidth(ratio).fillMaxHeight().background(color)) }
                ParkPrices(p.id)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (p.open) "${p.empty}" else "—", style = MaterialTheme.typography.titleLarge, color = color)
                Hint(if (p.open) "/ ${p.capacity}" else stringResource(R.string.closed))
            }
        }
    }
}

/** Turkish-friendly capitalization for raw İSPARK address strings (fixes spaces around '/' and lowercase words). */
private fun formatParkAddress(raw: String): String {
    val tr = java.util.Locale.forLanguageTag("tr-TR")
    return raw.trim()
        .replace(Regex("""\s*/\s*"""), " / ")
        .replace(Regex("""\s+"""), " ")
        .split(" ")
        .joinToString(" ") { w ->
            if (w == "/" || w.isEmpty()) w
            else {
                val lower = w.lowercase(tr)
                lower.replaceFirstChar { it.titlecase(tr) }
            }
        }
}

private fun formatTlInt(value: Int): String =
    java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("tr-TR")).format(value)

/** Price list of a car park, fetched only when asked for. */
@Composable
private fun ParkPrices(id: Int) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable(id) { mutableStateOf(false) }
    var detail by remember(id) { mutableStateOf<Extra.ParkDetail?>(null) }
    var loaded by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, open) { if (open && detail == null) { detail = Extra.parkDetail(id); loaded = true } }
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 4.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(stringResource(R.string.park_price_show), style = MaterialTheme.typography.labelLarge, color = cs.primary)
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = cs.primary,
            )
        }
        if (open) {
            val d = detail
            if (d == null) Hint(if (loaded) stringResource(R.string.park_no_tariff) else "…") else {
                if (d.tariff.isEmpty()) Hint(stringResource(R.string.park_no_tariff))
                d.tariff.forEach { rawLine ->
                    val cleaned = rawLine.trim().replace(Regex("""\s*:\s*"""), ": ")
                    Text(
                        if (cleaned.endsWith("TL", ignoreCase = true)) cleaned else "$cleaned TL",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface,
                    )
                }
                if (d.monthly > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Filled.CalendarMonth, null, Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                        Text(
                            "Aylık abonelik: ${formatTlInt(d.monthly)} TL",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                if (d.address.isNotBlank()) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Filled.LocationOn, null, Modifier.size(14.dp).padding(top = 1.dp), tint = cs.onSurfaceVariant)
                        Text(
                            formatParkAddress(d.address),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                if (d.updated.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Schedule, null, Modifier.size(13.dp), tint = cs.onSurfaceVariant.copy(alpha = 0.75f))
                        Text(
                            stringResource(R.string.park_updated, d.updated),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}
