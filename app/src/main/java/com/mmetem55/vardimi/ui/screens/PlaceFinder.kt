package com.mmetem55.vardimi.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.PlaceIndex
import com.mmetem55.vardimi.data.Places
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.data.TripHistory
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.SectionTitle
import com.mmetem55.vardimi.ui.map.Locator
import com.mmetem55.vardimi.ui.map.MapState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The user's position for ordering places, or null while unknown. */
@Composable
private fun rememberNear(ms: MapState, ask: Int): Pair<Double, Double>? {
    val ctx = LocalContext.current
    var near by remember { mutableStateOf((ms.user ?: Locator.last(ctx))?.let { it.latitude to it.longitude }) }
    LaunchedEffect(ask, ms.user) { if (ms.user != null) near = ms.user?.let { it.latitude to it.longitude } else if (near == null && Locator.allowed(ctx)) near = (Locator.last(ctx) ?: Locator.fresh(ctx))?.let { it.latitude to it.longitude } }
    return near
}

private fun metres(near: Pair<Double, Double>, lat: Double, lon: Double): Int {
    val x = (lon - near.second) * 83_700; val y = (lat - near.first) * 111_000
    return Math.sqrt(x * x + y * y).toInt()
}

private fun distance(m: Int) = if (m < 1000) "$m m" else "%.1f km".format(m / 1000.0)

/**
 * The one place search of the app: categories on top; with an empty query the recent, nearby and popular places;
 * with a query everything the app knows plus the online geocoder.
 */
@Composable
fun PlaceFinder(ms: MapState, q: String, onPick: (Places.Place) -> Unit, modifier: Modifier = Modifier, extra: List<Places.Place> = emptyList(), onMyLocation: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var asked by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { asked++ }
    val near = rememberNear(ms, asked)
    var kind by remember { mutableStateOf<String?>(null) }
    var recent by remember { mutableStateOf(TripHistory.places(ctx)) }
    val typeNames = stringArrayResource(R.array.place_types)
    fun pick(p: Places.Place) { TripHistory.addPlace(ctx, TripHistory.Spot(p.name, p.lat, p.lon)); onPick(p) }

    LaunchedEffect(Unit) { PlaceIndex.warm(ctx) }
    val popular = remember { Places.popular(ctx) }
    val around by produceState<List<Places.Place>>(emptyList(), near) {
        val me = near ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val stops = Repo.stops.value?.let { d -> Native.nearest(me.first, me.second, 3).map { i -> Places.Place(Tr.nice(d.names[i]), d.lat[i], d.lon[i], d.ilce[i], "stop") } }.orEmpty()
            val rail = Places.all(ctx, "rail").sortedBy { metres(me, it.lat, it.lon) }.take(2)
            (stops + rail + PlaceIndex.around(ctx, me.first, me.second, 6)).sortedBy { metres(me, it.lat, it.lon) }
        }
    }
    val ofKind by produceState<List<Places.Place>>(emptyList(), kind, near, if (kind?.startsWith("osm:") == true) q else "") {
        val k = kind ?: run { value = emptyList(); return@produceState }
        value = withContext(Dispatchers.Default) {
            if (k.startsWith("osm:")) PlaceIndex.ofType(ctx, k.substringAfter(':').toInt(), q, near)
            else Places.all(ctx, k).let { all -> if (near == null) all else all.sortedBy { metres(near, it.lat, it.lon) } }
        }
    }
    val shownKind = remember(ofKind, q, kind) { val f = Places.fold(q.trim()); if (f.isEmpty() || kind?.startsWith("osm:") == true) ofKind else ofKind.filter { Places.fold(it.name).contains(f) } }
    val local by produceState<List<Places.Place>>(emptyList(), q, near) { value = if (q.trim().length < 2) emptyList() else Places.localAll(ctx, q, near) }
    val remote by produceState<List<Places.Place>>(emptyList(), q) { value = if (q.trim().length < 3) emptyList() else { delay(450); Places.search(q) } }

    @Composable
    fun Row(p: Places.Place, icon: ImageVector? = null) = CompactRow(null, p.name, p.sub.ifBlank { null }, { pick(p) },
        badgeContent = { if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary) else PlaceIcon(p.kind, name = p.name) },
        trailing = near?.let { me -> { Text(distance(metres(me, p.lat, p.lon)), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } })

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(kind == null, { kind = null }, { Text(stringResource(R.string.cat_all)) }) }
            items(Places.KINDS + PlaceIndex.CATEGORIES.map { "osm:$it" }, key = { it }) { k ->
                FilterChip(kind == k, { kind = if (kind == k) null else k }, { Text(if (k.startsWith("osm:")) typeNames[k.substringAfter(':').toInt()] else stringResource(kindLabel(k))) }, leadingIcon = { PlaceIcon(k, Modifier.size(16.dp)) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                kind != null -> itemsIndexed(shownKind, key = { i, p -> "k$i${p.name}" }) { _, p -> Row(p) }
                q.isBlank() -> {
                    if (onMyLocation != null) item(key = "me") {
                        CompactRow(null, stringResource(R.string.my_location), null, onMyLocation, badgeContent = { Icon(Icons.Filled.MyLocation, null, tint = MaterialTheme.colorScheme.primary) })
                    }
                    if (recent.isNotEmpty()) {
                        item(key = "rt") { SectionTitle(stringResource(R.string.recent_places)) { TextButton({ TripHistory.clearPlaces(ctx); recent = emptyList() }) { Text(stringResource(R.string.clear)) } } }
                        items(recent.take(4), key = { "h" + it.name + it.lat }) { s -> Row(Places.Place(s.name, s.lat, s.lon, "", "recent"), Icons.Filled.History) }
                    }
                    item(key = "nt") { SectionTitle(stringResource(R.string.near_you)) }
                    if (near == null && !Locator.allowed(ctx)) item(key = "perm") {
                        CompactRow(null, stringResource(R.string.near_allow), null, { permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                            badgeContent = { Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.primary) })
                    }
                    itemsIndexed(around, key = { i, p -> "n$i${p.name}" }) { _, p -> Row(p) }
                    item(key = "pt") { SectionTitle(stringResource(R.string.place_popular)) }
                    itemsIndexed(popular, key = { i, p -> "p$i${p.name}" }) { _, p -> Row(p, Icons.Filled.Star) }
                }
                else -> {
                    val f = Places.fold(q.trim())
                    val own = extra.filter { f.length >= 2 && Places.fold(it.name).contains(f) }.take(30)
                    val rows = own + local + remote.filter { r -> local.none { it.name == r.name } }
                    itemsIndexed(rows, key = { i, p -> "$i${p.name}${p.lat}" }) { _, p -> Row(p) }
                    if (rows.isEmpty() && q.trim().length >= 3) item { Hint(stringResource(R.string.place_none)) }
                }
            }
            item(key = "attr") { Hint(stringResource(R.string.place_attr)) }
        }
    }
}

private fun kindLabel(k: String) = when (k) {
    "stop" -> R.string.cat_bus; "metrobus" -> R.string.cat_metrobus; "rail" -> R.string.cat_rail; "ferry" -> R.string.cat_ferry
    "minibus" -> R.string.cat_minibus; "park" -> R.string.cat_park; else -> R.string.cat_garage
}

/** The icon of a place: transit kinds of the app, or "osm:<type>" for the city index. */
fun placeGlyph(kind: String, name: String = ""): ImageVector = when (kind) {
    "stop", "metrobus" -> Icons.Filled.DirectionsBus; "rail" -> Icons.Filled.Train; "ferry" -> Icons.Filled.DirectionsBoat
    "minibus" -> Icons.Filled.AirportShuttle; "park", "osm:10" -> Icons.Filled.LocalParking; "garage" -> Icons.Filled.Warehouse
    "osm:2" -> Icons.Filled.Restaurant; "osm:3" -> Icons.Filled.ShoppingBag; "osm:4" -> Icons.Filled.School; "osm:5" -> Icons.Filled.LocalHospital
    "osm:6" -> if (name.contains("Kilise") || name.contains("Church")) Icons.Filled.Church else if (name.contains("Sinagog")) Icons.Filled.Synagogue else Icons.Filled.Mosque
    "osm:7" -> Icons.Filled.AccountBalance; "osm:8" -> Icons.Filled.LocalAtm; "osm:9" -> Icons.Filled.LocalGasStation
    "osm:11" -> Icons.Filled.Hotel; "osm:12" -> Icons.Filled.TheaterComedy; "osm:13" -> Icons.Filled.PhotoCamera; "osm:14" -> Icons.Filled.Park
    "osm:15" -> Icons.Filled.SportsSoccer; "osm:16" -> Icons.Filled.Terrain; "osm:17" -> Icons.Filled.Apartment; "osm:18" -> Icons.Filled.Commute
    "osm:19" -> Icons.Filled.Work; "osm:1" -> Icons.Filled.Signpost
    else -> Icons.Filled.Place
}

/** The colour of a category, close to what map users know. */
fun placeColor(kind: String): Int = when (kind) {
    "osm:2" -> 0xFFE8710A; "osm:3" -> 0xFF4285F4; "osm:4" -> 0xFF8D6E63; "osm:5" -> 0xFFE5534B; "osm:6" -> 0xFF7E57C2
    "osm:7" -> 0xFF546E7A; "osm:8" -> 0xFF00838F; "osm:9" -> 0xFF5C6BC0; "osm:10" -> 0xFF1E73BE; "osm:11" -> 0xFFC2528B
    "osm:12" -> 0xFF00897B; "osm:13" -> 0xFF0097A7; "osm:14" -> 0xFF2E7D32; "osm:15" -> 0xFF558B2F; "osm:16" -> 0xFF689F38
    "osm:18" -> 0xFF3949AB; "metrobus" -> 0xFFE53935
    else -> 0xFF78828C
}.toInt()

@Composable
fun PlaceIcon(kind: String, modifier: Modifier = Modifier, name: String = "") {
    Icon(placeGlyph(kind, name), null, modifier, tint = if (kind.startsWith("osm:") || kind == "metrobus") Color(placeColor(kind)) else MaterialTheme.colorScheme.primary)
}
