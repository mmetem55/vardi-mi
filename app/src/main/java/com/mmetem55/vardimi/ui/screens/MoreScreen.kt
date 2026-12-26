package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.glassCard
import com.mmetem55.vardimi.ui.components.ScreenHeader

@Composable
fun MoreScreen(onFleet: () -> Unit, onMinibus: () -> Unit, onFerry: () -> Unit, onCity: () -> Unit, onLayers: () -> Unit, onRail: () -> Unit, onPark: () -> Unit, onMetrobus: () -> Unit, onGarage: () -> Unit, onWrapped: () -> Unit, onSettings: () -> Unit) {
    val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 20.dp + navPad), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenHeader(stringResource(R.string.tab_more), null, Modifier.padding(top = 12.dp, bottom = 4.dp))
        Group(R.string.section_live) { MenuRow(Icons.Filled.DirectionsBus, R.string.menu_fleet, R.string.menu_fleet_sub, onFleet) }
        Group(R.string.section_city) {
            MenuRow(Icons.Filled.AirportShuttle, R.string.menu_minibus, R.string.menu_minibus_sub, onMinibus)
            MenuRow(Icons.Filled.DirectionsBoat, R.string.menu_ferry, R.string.menu_ferry_sub, onFerry)
            MenuRow(Icons.Filled.LocationCity, R.string.menu_city, R.string.menu_city_sub, onCity)
            MenuRowText(Icons.Filled.Layers, "Şehir katmanları", "Kart dolum, Wi-Fi, şarj, taksi ve eczane", onLayers)
            MenuRow(Icons.Filled.Subway, R.string.menu_rail, R.string.menu_rail_sub, onRail)
            MenuRow(Icons.Filled.LocalParking, R.string.menu_park, R.string.menu_park_sub, onPark)
            MenuRow(Icons.Filled.Train, R.string.menu_metrobus, R.string.menu_metrobus_sub, onMetrobus)
            MenuRow(Icons.Filled.Warehouse, R.string.menu_garage, R.string.menu_garage_sub, onGarage)
        }
        Group(R.string.section_app) {
            MenuRowText(Icons.Filled.AutoAwesome, "Aylık ve Yıllık özetlerin", "Yerel hat ve durak istatistiklerin", onWrapped)
            MenuRow(Icons.Filled.Settings, R.string.tab_settings, R.string.more_settings, onSettings)
        }
    }
}

@Composable
private fun Group(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: Int, sub: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp), containerColor = cs.surfaceContainerLow).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(icon, null, tint = cs.onPrimaryContainer) }
        Column(Modifier.weight(1f)) { Text(stringResource(title), style = MaterialTheme.typography.titleMedium); Hint(stringResource(sub)) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline)
    }
}

@Composable
private fun MenuRowText(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp), containerColor = cs.surfaceContainerLow).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) { Icon(icon, null, tint = cs.onPrimaryContainer) }
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Hint(sub) }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.outline)
    }
}
