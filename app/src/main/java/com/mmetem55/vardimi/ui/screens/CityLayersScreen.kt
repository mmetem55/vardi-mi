package com.mmetem55.vardimi.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.data.OpenCity
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet
import kotlinx.coroutines.launch

private fun layerIcon(k: OpenCity.LayerKind): ImageVector = when (k) {
    OpenCity.LayerKind.ISTANBULKART -> Icons.Filled.CreditCard
    OpenCity.LayerKind.WIFI -> Icons.Filled.Wifi
    OpenCity.LayerKind.EV_CHARGE -> Icons.Filled.EvStation
    OpenCity.LayerKind.TAXI -> Icons.Filled.LocalTaxi
    OpenCity.LayerKind.PHARMACY -> Icons.Filled.LocalPharmacy
}

@Composable
fun CityLayersScreen(
    ms: MapState,
    onBack: () -> Unit,
    onPoi: (PoiSet) -> Unit,
    onRoute: (Poi) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val pos = me(ms)
    val pStatus by OpenCity.pharmacyStatus.collectAsState()

    var selectedName by rememberSaveable { mutableStateOf(OpenCity.LayerKind.ISTANBULKART.name) }
    val selected = remember(selectedName) {
        runCatching { OpenCity.LayerKind.valueOf(selectedName) }.getOrDefault(OpenCity.LayerKind.ISTANBULKART)
    }
    var query by rememberSaveable(selectedName) { mutableStateOf("") }
    var items by remember(selectedName) { mutableStateOf<List<OpenCity.LayerPoint>?>(null) }
    var busy by remember { mutableStateOf(true) }
    var loadedFor by remember { mutableStateOf<String?>(null) }

    fun reload(force: Boolean) {
        val target = selectedName
        val kind = selected
        scope.launch {
            busy = true
            val res = OpenCity.load(kind, force = force, ctx = ctx.applicationContext)
            if (selectedName == target) {
                items = res
                loadedFor = target
                busy = false
            }
        }
    }

    LaunchedEffect(selectedName) { busy = true; reload(false) }

    val geoSubs = remember(selectedName) { mutableStateMapOf<String, String>() }
    val filtered = remember(items, query, pos) {
        val k = trLower(query.trim())
        items
            ?.filter { k.isEmpty() || trLower(it.name).contains(k) || trLower(it.district).contains(k) || trLower(it.sub).contains(k) }
            ?.sortedBy { p -> pos?.let { dist(it.first, it.second, p.lat, p.lon) } ?: 0 }
            ?.let { l -> if (pos == null) l.sortedBy { it.name } else l }
            ?.take(200)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(
            title = "Şehir katmanları",
            subtitle = "İBB Açık Veri Portalı ve nöbetçi eczaneler",
            onBack = onBack,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconAction(Icons.Filled.Refresh, "Yenile", { reload(true) }, busy = busy)
                    if (!filtered.isNullOrEmpty()) {
                        IconAction(Icons.Filled.Map, "Haritada göster", { onPoi(OpenCity.toPoiSet(selected, filtered)) })
                    }
                }
            },
        )

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OpenCity.LayerKind.entries.forEach { kind ->
                    val active = kind == selected
                    val accent = Color(kind.color)
                    val bg by animateColorAsState(if (active) accent else cs.surfaceContainerLow, tween(170), label = "lBg")
                    val fg by animateColorAsState(if (active) Color.White else cs.onSurface, tween(170), label = "lFg")
                    val brd by animateColorAsState(if (active) accent else cs.outlineVariant.copy(alpha = 0.5f), tween(170), label = "lBrd")
                    Row(
                        Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .background(bg)
                            .border(1.dp, brd, RoundedCornerShape(50))
                            .clickable { selectedName = kind.name }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(layerIcon(kind), null, Modifier.size(15.dp), tint = fg)
                        Text(kind.shortTitle, style = MaterialTheme.typography.labelMedium, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, color = fg, maxLines = 1)
                    }
                }
            }
            SearchField(query, { query = it }, "${selected.shortTitle} ara")
        }

        Spacer(Modifier.height(8.dp))

        LaunchedEffect(filtered, selectedName) {
            val need = filtered?.take(15)?.filter { p -> p.sub.isBlank() || p.sub.endsWith(" yakını") }.orEmpty()
            for (p in need) {
                if (geoSubs.containsKey(p.id)) continue
                val addr = OpenCity.reverseGeocodeCached(ctx.applicationContext, p.lat, p.lon)
                if (!addr.isNullOrBlank()) geoSubs[p.id] = addr
            }
        }

        when {
            (busy || loadedFor != selectedName) && filtered.isNullOrEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                }
            }
            filtered.isNullOrEmpty() -> {
                val emptyMsg = if (selected == OpenCity.LayerKind.PHARMACY) {
                    when (pStatus) {
                        "pending" -> "Bugünün resmî nöbetçi eczane listesi henüz yayınlanmadı. (Kaynak: TeknikZeka)"
                        "official_empty" -> "Bu kapsam için resmî nöbetçi eczane kaydı bulunamadı. (Kaynak: TeknikZeka)"
                        else -> "Nöbetçi eczaneler şu an yüklenemedi. Veri kaynağı geçici olarak erişilemez olabilir."
                    }
                } else {
                    "${selected.title} şu an yüklenemedi. Veri kaynağı geçici olarak erişilemez olabilir."
                }
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Hint(emptyMsg)
                }
            }
            else -> {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "meta") {
                        Hint("${filtered.size} kayıt · ${selected.sourceLabel}")
                    }
                    items(filtered, key = { it.id }) { p ->
                        val geoSub = geoSubs[p.id]
                        val sub = if (!geoSub.isNullOrBlank()) geoSub else listOf(p.sub, p.district).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                        val accent = Color(selected.color)
                        val asPoi = Poi(
                            id = p.id,
                            lat = p.lat,
                            lon = p.lon,
                            title = p.name,
                            sub = sub.ifBlank { null },
                            color = selected.color,
                            kind = selected.id,
                        )
                        CompactRow(
                            badge = null,
                            title = p.name,
                            subtitle = sub.ifBlank { null },
                            onClick = { onPoi(OpenCity.toPoiSet(selected, filtered, focusId = p.id)) },
                            badgeContent = {
                                Box(
                                    Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(layerIcon(selected), null, Modifier.size(19.dp), tint = accent)
                                }
                            },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Dist(pos?.let { dist(it.first, it.second, p.lat, p.lon) })
                                    IconButton(onClick = { onRoute(asPoi) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Filled.Directions, contentDescription = "Nasıl giderim?", tint = cs.primary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            },
                        )
                    }
                    item(key = "pad") { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
