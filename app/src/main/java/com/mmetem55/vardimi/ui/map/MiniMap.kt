package com.mmetem55.vardimi.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.mmetem55.vardimi.data.Route
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.data.Vehicle
import com.mmetem55.vardimi.ui.theme.LocalDark
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style

/** Small non-interactive map: route of one direction + live buses. Tap anywhere to open the full map. */
@Composable
fun MiniMap(route: Route?, dir: String, vehicles: List<Vehicle>, modifier: Modifier = Modifier, variant: String? = null, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    val density = ctx.resources.displayMetrics.density
    val colors = mapColors(dark)
    val mv = rememberMapView(textureMode = true)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    LaunchedEffect(mv) {
        mv.getMapAsync { m ->
            map = m; m.uiSettings.setAllGesturesEnabled(false); m.uiSettings.isLogoEnabled = false; m.uiSettings.isAttributionEnabled = false; m.uiSettings.isCompassEnabled = false
            m.setLatLngBoundsForCameraTarget(MapKit.ISTANBUL); m.setMinZoomPreference(8.0)
        }
    }
    LaunchedEffect(map, dark) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setStyle(Style.Builder().fromUri(if (dark) MapKit.STYLE_DARK else MapKit.STYLE_LIGHT)) { st -> MapKit.install(ctx, st, colors, density, mini = true); style = st }
    }
    // the map view is transparent until style and route are in place, so no blank white frame shows while it is built
    var shown by remember { mutableStateOf(false) }
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (shown && style != null) 1f else 0f, androidx.compose.animation.core.tween(220), label = "mini")
    val shapesReady by Shapes.ready.collectAsState()
    LaunchedEffect(style, route, dir, variant, shapesReady) {
        val (l, s) = MapKit.routeJson(route, dir, variant)
        style?.src("route")?.setGeoJson(l); style?.src("rstops")?.setGeoJson(s)
        val pts = MapKit.routePoints(route, dir, variant) ?: run { if (style != null) shown = true; return@LaunchedEffect }
        if (pts.size > 1) map?.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(pts).build(), (28 * density).toInt()))
        shown = true
    }
    LaunchedEffect(style, vehicles) {
        style?.src("veh")?.setGeoJson(MapKit.fc(vehicles.joinToString(",") { MapKit.vehicleFeature(it, it.lat, it.lon, true, false) }))
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        AndroidView({ mv }, Modifier.fillMaxSize().alpha(alpha))
        Box(Modifier.fillMaxSize().clickable(onClick = onClick))
    }
}
