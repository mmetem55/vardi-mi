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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.Poi
import com.mmetem55.vardimi.ui.map.PoiSet

@Composable
fun GarageScreen(ms: MapState, onBack: () -> Unit, onPoi: (PoiSet) -> Unit) {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf<List<Extra.Garage>?>(null) }
    LaunchedEffect(Unit) { all = Extra.garages() ?: emptyList() }
    val pos = me(ms)
    var q by rememberSaveable { mutableStateOf("") }
    val list = remember(all, q, pos) { val k = trLower(q.trim()); all?.filter { k.isEmpty() || trLower(it.name).contains(k) }?.sortedBy { g -> pos?.let { dist(it.first, it.second, g.lat, g.lon) } ?: 0 }?.let { l -> if (pos == null) l.sortedBy { it.name } else l } }
    fun garageSet(focus: String?) = PoiSet(ctx.getString(R.string.menu_garage), (all ?: emptyList()).map { Poi("g${it.code}${it.name}", it.lat, it.lon, it.name, it.code, 0xFF3D6FE0.toInt(), kind = "garage") }, focus = focus)
    ListPage(stringResource(R.string.menu_garage), stringResource(R.string.menu_garage_sub), onBack, list, { it.code + it.name }, stringResource(R.string.search_garage), q, { q = it },
        actions = { IconAction(Icons.Filled.Map, stringResource(R.string.show_on_map), { onPoi(garageSet(null)) }) }) { g ->
        CompactRow(null, g.name, g.code, { onPoi(garageSet("g${g.code}${g.name}")) }, badgeContent = { Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Warehouse, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) } },
            trailing = { Dist(pos?.let { dist(it.first, it.second, g.lat, g.lon) }) })
    }
}
