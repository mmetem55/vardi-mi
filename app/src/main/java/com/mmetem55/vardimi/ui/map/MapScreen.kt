package com.mmetem55.vardimi.ui.map

import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import android.Manifest
import android.content.Context
import android.graphics.RectF
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.SearchField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Variants
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.mmetem55.vardimi.ui.components.DirOption
import com.mmetem55.vardimi.ui.components.DirectionSwitch
import com.mmetem55.vardimi.ui.components.VariantChips
import com.mmetem55.vardimi.data.*
import com.mmetem55.vardimi.data.LiveResult
import com.mmetem55.vardimi.data.Net
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Route
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.data.Traffic
import com.mmetem55.vardimi.data.Vehicle
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.MapButton
import com.mmetem55.vardimi.ui.components.MapChip
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SmallButton
import com.mmetem55.vardimi.ui.theme.LocalDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.layers.PropertyFactory

/** One place on the clean map. [action] (e.g. "rail:20") makes the info card show a "details" button. */
class Poi(val id: String, val lat: Double, val lon: Double, val title: String, val sub: String?, val color: Int, val action: String? = null, val kind: String = "dot")
/** [line] = optional polyline in [lineColor]; [focus] = id of the place to centre on. */
class PoiSet(val title: String, val points: List<Poi>, val line: List<Pair<Double, Double>>? = null, val lineColor: Int? = null, val focus: String? = null, val parts: List<com.mmetem55.vardimi.data.RouteGeometry.Part>? = null)

/** Compact stop callout shown anchored above a tapped stop marker on the map. */
data class StopBubble(val code: Int, val name: String, val sub: String, val lat: Double, val lon: Double)

class MapState {
    var focusLine by mutableStateOf<String?>(null)
    var focusDir by mutableStateOf("G")
    var focusVariant by mutableStateOf<String?>(null) // route variant code (extra service) or null = main
    var fleet by mutableStateOf(false)
    var traffic by mutableStateOf(false)
    var live by mutableStateOf(LiveResult(emptyList(), -1, false))
    var route by mutableStateOf<Route?>(null)
    var selected by mutableStateOf<Vehicle?>(null)
    var stopSelected by mutableStateOf<StopBubble?>(null)
    var only by mutableStateOf<String?>(null) // door of the single bus to follow
    var center by mutableStateOf<LatLng?>(null) // one-shot camera request
    var user by mutableStateOf<LatLng?>(null)
    var loading by mutableStateOf(false)
    var poi by mutableStateOf<PoiSet?>(null) // "clean map" mode: only these places (car parks
    var poiSelected by mutableStateOf<String?>(null)
    var poiTick by mutableIntStateOf(0)
    var locating by mutableStateOf(false)
    var place by mutableStateOf<com.mmetem55.vardimi.data.Places.Place?>(null) // searched place shown as a marker
    var searching by mutableStateOf(false)
    var showPlaces by mutableStateOf(true) // shops, schools, sights … drawn on the map
    var fix by mutableStateOf<Fix?>(null) // latest live position sample
    var track by mutableIntStateOf(0) // 0 free map, 1 follow my position, 2 follow with the map turning to my heading
    var heading by mutableFloatStateOf(Float.NaN) // compass heading, degrees from true north
    var trafficLoading by mutableStateOf(false)
    var fetchTick by mutableIntStateOf(0) // bump = fetch now (respecting cache age)
    var forceTick by mutableIntStateOf(0) // bump = user pressed refresh
    var viewTick by mutableIntStateOf(0) // bump = a line view was (re)opened: load and draw its route again
    var extras by mutableStateOf<List<Variants.Info>>(emptyList()) // extra routes of the shown line and direction

    /** Clears every filter and mode (line, fleet, traffic, places, search marker, location tracking) before a new view is applied. */
    fun reset() {
        clear(); focusVariant = null; fleet = false; traffic = false; poi = null; poiSelected = null; place = null; searching = false; center = null
        track = 0; locating = false
    }

    fun showLine(code: String, dir: String? = null, door: String? = null, variant: String? = null) {
        reset(); focusVariant = variant; focusLine = code; only = door; dir?.let { focusDir = it }
        Repo.liveCached(code)?.let { live = it } ?: run { live = LiveResult(emptyList(), -1, false) }
        fetchTick++; viewTick++
    }
    /** Switches to the clean map: bus lines, fleet, traffic and live vehicles are reset, only [set] is shown. */
    fun showPoi(set: PoiSet) {
        reset(); poi = set; poiSelected = set.focus; poiTick++
    }
    fun clear() { focusLine = null; focusVariant = null; selected = null; stopSelected = null; only = null; route = null; extras = emptyList(); live = LiveResult(emptyList(), -1, false) }
    /** Choosing the other direction (or another route) drops what belonged to the old one. */
    fun pickDirection(d: String) { if (d != focusDir) { focusDir = d; focusVariant = null; only = null; selected = null; stopSelected = null } }
    fun pickVariant(v: String?) { focusVariant = v; only = null; selected = null; stopSelected = null }
    /** What is drawn: a followed bus, else the buses of the shown direction and route (the whole fleet is not filtered). */
    val vehicles: List<Vehicle> get() {
        val all = live.vehicles
        only?.let { d -> return all.filter { it.door == d } }
        return if (focusLine == null) all else Variants.onRoute(Variants.inDirection(all, focusDir), focusVariant, extras)
    }
}

fun lastLocation(ctx: Context): LatLng? = Locator.last(ctx)

private val prevPos = HashMap<String, Pair<Double, Double>>()

@Composable
fun MapScreen(ms: MapState, visible: Boolean, onOpenStop: (Int) -> Unit, onOpenLine: (String) -> Unit, onPoiAction: (String) -> Unit = {}, onRoute: (com.mmetem55.vardimi.data.Places.Place) -> Unit = {}) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    val cs = MaterialTheme.colorScheme
    val density = ctx.resources.displayMetrics.density
    val db by Repo.stops.collectAsState()
    val quota by Repo.quota.collectAsState()
    val tIndex by Traffic.index.collectAsState()
    val tStatus by Traffic.status.collectAsState()
    val scope = rememberCoroutineScope()
    val colors = mapColors(dark)

    val mapView = rememberMapView(textureMode = true)
    var mapPainted by remember { mutableStateOf(false) }
    var routeSwitching by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var camTick by remember { mutableIntStateOf(0) }
    var bearingNow by remember { mutableFloatStateOf(0f) }
    var stopScreenX by remember { mutableFloatStateOf(Float.NaN) }
    var stopScreenY by remember { mutableFloatStateOf(Float.NaN) }
    val onStop by rememberUpdatedState(onOpenStop)
    val dbRef by rememberUpdatedState(db)
    var shownLat by remember { mutableDoubleStateOf(Double.NaN) }; var shownLon by remember { mutableDoubleStateOf(Double.NaN) }; var shownBear by remember { mutableFloatStateOf(Float.NaN) }
    val msRef by rememberUpdatedState(ms)
    fun syncStopScreen(m: MapLibreMap?) {
        val s = msRef.stopSelected
        if (m == null || s == null) { stopScreenX = Float.NaN; stopScreenY = Float.NaN; return }
        val pt = m.projection.toScreenLocation(LatLng(s.lat, s.lon))
        stopScreenX = pt.x; stopScreenY = pt.y
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.setMinZoomPreference(9.5); m.setMaxZoomPreference(19.0)
            m.setLatLngBoundsForCameraTarget(MapKit.ISTANBUL)
            m.setPrefetchZoomDelta(if (Net.isSaver) 0 else 1) // less tile prefetch = lighter on CPU/network
            m.uiSettings.isRotateGesturesEnabled = true; m.uiSettings.isTiltGesturesEnabled = false
            m.uiSettings.isCompassEnabled = false; m.uiSettings.isLogoEnabled = false; m.uiSettings.isAttributionEnabled = false
            m.cameraPosition = CameraPosition.Builder().target(LatLng(41.0136, 28.9550)).zoom(11.5).build()
            m.addOnCameraIdleListener { camTick++; bearingNow = m.cameraPosition.bearing.toFloat(); syncStopScreen(m) }
            m.addOnCameraMoveListener { syncStopScreen(m) }
            // Managed in DisposableEffect below to prevent listener leaks
            // a pan hands the map back to the user (like Google Maps); a manual rotation leaves compass mode
            m.addOnMoveListener(object : MapLibreMap.OnMoveListener { override fun onMoveBegin(d: org.maplibre.android.gestures.MoveGestureDetector) { msRef.track = 0 }; override fun onMove(d: org.maplibre.android.gestures.MoveGestureDetector) {}; override fun onMoveEnd(d: org.maplibre.android.gestures.MoveGestureDetector) {} })
            m.addOnRotateListener(object : MapLibreMap.OnRotateListener { override fun onRotateBegin(d: org.maplibre.android.gestures.RotateGestureDetector) { if (msRef.track == 2) msRef.track = 1 }; override fun onRotate(d: org.maplibre.android.gestures.RotateGestureDetector) {}; override fun onRotateEnd(d: org.maplibre.android.gestures.RotateGestureDetector) {} })
            // a long press picks any spot: named after the closest place, ready for "how do I get there"
            m.addOnMapLongClickListener { ll ->
                scope.launch {
                    val hit = withContext(Dispatchers.Default) { com.mmetem55.vardimi.data.PlaceIndex.at(ctx, ll.latitude, ll.longitude) }
                    msRef.selected = null; msRef.stopSelected = null
                    msRef.place = com.mmetem55.vardimi.data.Places.Place(hit?.name ?: ctx.getString(R.string.picked_point), ll.latitude, ll.longitude, hit?.sub.orEmpty(), hit?.kind ?: "point")
                }
                true
            }
            m.addOnMapClickListener { ll ->
                val p = m.projection.toScreenLocation(ll); val r = 24 * density
                val box = RectF(p.x - r, p.y - r, p.x + r, p.y + r)
                val v = m.queryRenderedFeatures(box, "veh-bus", "veh-dot").firstOrNull()?.getStringProperty("door")
                if (v != null) { msRef.stopSelected = null; msRef.place = null; msRef.selected = msRef.live.vehicles.firstOrNull { it.door == v }; return@addOnMapClickListener true }
                val poiId = m.queryRenderedFeatures(box, "poi-pt").firstOrNull()?.getStringProperty("id")
                if (poiId != null) { msRef.stopSelected = null; msRef.poiSelected = poiId; return@addOnMapClickListener true }
                val s = m.queryRenderedFeatures(box, "stops", "rstops").firstOrNull()?.getNumberProperty("c")?.toInt()
                if (s != null) {
                    val curRoute = msRef.route
                    val rs = curRoute?.dirs?.get(msRef.focusDir)?.firstOrNull { it.code == s }
                        ?: curRoute?.dirs?.values?.asSequence()?.flatten()?.firstOrNull { it.code == s }
                    val d = dbRef
                    val idx = d?.indexOf(s) ?: -1
                    val name = rs?.name ?: if (idx >= 0) d!!.names[idx] else "$s"
                    val lat = rs?.lat ?: if (idx >= 0) d!!.lat[idx] else ll.latitude
                    val lon = rs?.lon ?: if (idx >= 0) d!!.lon[idx] else ll.longitude
                    val dirDest = curRoute?.dirs?.get(msRef.focusDir)?.lastOrNull()?.name
                    val sub = when {
                        msRef.focusLine != null && !dirDest.isNullOrBlank() -> ctx.getString(R.string.stop_direction_to, dirDest)
                        idx >= 0 && d!!.yon[idx].isNotBlank() -> ctx.getString(R.string.stop_direction_to, d.yon[idx])
                        rs?.ilce?.isNotBlank() == true -> rs.ilce
                        idx >= 0 && d!!.ilce[idx].isNotBlank() -> d.ilce[idx]
                        else -> ""
                    }
                    msRef.selected = null; msRef.place = null; msRef.poiSelected = null
                    val sb = StopBubble(s, name, sub, lat, lon)
                    msRef.stopSelected = sb
                    val pt = m.projection.toScreenLocation(LatLng(lat, lon))
                    stopScreenX = pt.x; stopScreenY = pt.y
                    camTick++
                    return@addOnMapClickListener true
                }
                m.queryRenderedFeatures(box, "places").firstOrNull()?.let { f ->
                    msRef.selected = null; msRef.stopSelected = null
                    msRef.place = com.mmetem55.vardimi.data.Places.Place(f.getStringProperty("n"), f.getNumberProperty("la").toDouble(), f.getNumberProperty("lo").toDouble(), f.getStringProperty("s"), f.getStringProperty("k"))
                    return@addOnMapClickListener true
                }
                msRef.selected = null; msRef.stopSelected = null; false
            }
        }
    }

    DisposableEffect(mapView, map) {
        val m = map ?: return@DisposableEffect onDispose { }
        val changing = org.maplibre.android.maps.MapView.OnCameraIsChangingListener { syncStopScreen(m) }
        val changed = org.maplibre.android.maps.MapView.OnCameraDidChangeListener { syncStopScreen(m) }
        val painted = org.maplibre.android.maps.MapView.OnDidFinishRenderingMapListener { if (!mapPainted) mapPainted = true }
        val rendered = org.maplibre.android.maps.MapView.OnDidFinishRenderingFrameListener { _, _, _ -> if (style != null && !mapPainted) mapPainted = true }
        mapView.addOnCameraIsChangingListener(changing)
        mapView.addOnCameraDidChangeListener(changed)
        mapView.addOnDidFinishRenderingMapListener(painted)
        mapView.addOnDidFinishRenderingFrameListener(rendered)
        onDispose {
            mapView.removeOnCameraIsChangingListener(changing)
            mapView.removeOnCameraDidChangeListener(changed)
            mapView.removeOnDidFinishRenderingMapListener(painted)
            mapView.removeOnDidFinishRenderingFrameListener(rendered)
        }
    }

    LaunchedEffect(ms.focusLine) { prevPos.clear() }

    LaunchedEffect(map, dark) {
        val m = map ?: return@LaunchedEffect
        style = null
        mapPainted = false
        m.setStyle(Style.Builder().fromUri(if (dark) MapKit.STYLE_DARK else MapKit.STYLE_LIGHT)) { st -> MapKit.install(ctx, st, colors, density, mini = false); style = st }
    }
    LaunchedEffect(style) {
        if (style != null && !mapPainted) {
            delay(1400)
            mapPainted = true
        }
    }

    // all stops: JSON is built off the main thread, once per database load
    val stopsGeo by produceState<String?>(null, db) {
        value = db?.let { d ->
            withContext(Dispatchers.Default) {
                runCatching { com.mmetem55.vardimi.Native.stopsGeoJson(d.lat, d.lon, d.codes) }.getOrElse {
                    MapKit.fc(StringBuilder(d.size * 80).also { sb ->
                        for (i in 0 until d.size) { if (i > 0) sb.append(','); sb.append(MapKit.pt(d.lat[i], d.lon[i], "\"c\":${d.codes[i]}")) }
                    }.toString())
                }
            }
        }
    }
    LaunchedEffect(style, stopsGeo) { stopsGeo?.let { style?.src("stops")?.setGeoJson(it) } }
    // fallback marker for a one-off fix (no live tracking): static point with its accuracy unknown
    LaunchedEffect(style, ms.user, ms.heading) { if (ms.fix == null) style?.src("user")?.setGeoJson(ms.user?.let { MapKit.userPoint(it.latitude, it.longitude, 20f, ms.heading) } ?: MapKit.fc("")) }

    // live position: GPS samples while tracking, compass for the viewing cone
    DisposableEffect(ms.track, visible) {
        if (!visible || ms.track == 0 || !Locator.allowed(ctx)) return@DisposableEffect onDispose { }
        val stopGps = Locator.updates(ctx) { f -> val old = msRef.fix; msRef.fix = f; msRef.user = LatLng(f.lat, f.lon); if (old == null) msRef.center = null }
        val stopCompass = Compass.start(ctx, { msRef.fix?.let { Compass.declination(it.lat, it.lon) } ?: 0f }) { h -> msRef.heading = h }
        onDispose { stopGps(); stopCompass() }
    }
    // In compass-follow mode (track == 2), lock the viewing cone straight up in viewport space so it never lags behind camera rotation.
    LaunchedEffect(style, ms.track) {
        val st = style ?: return@LaunchedEffect
        st.getLayer("user-dir")?.let { layer ->
            if (ms.track == 2) {
                layer.setProperties(
                    PropertyFactory.iconRotationAlignment("viewport"),
                    PropertyFactory.iconRotate(0f)
                )
            } else {
                layer.setProperties(
                    PropertyFactory.iconRotationAlignment("map"),
                    PropertyFactory.iconRotate(org.maplibre.android.style.expressions.Expression.get("b"))
                )
            }
        }
    }
    // the marker and the camera glide toward the newest fix every frame (dead-reckoned a little between samples)
    LaunchedEffect(map, style, visible, ms.track) {
        val m = map ?: return@LaunchedEffect; val st = style ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        var dLat = shownLat
        var dLon = shownLon
        var dBear = if (shownBear.isNaN()) (if (ms.heading.isNaN()) 0f else ms.heading) else shownBear
        var camBear = m.cameraPosition.bearing.toFloat()
        var last = 0L; var lastSet = 0L; var idle = 0
        var lastAcc = -1f
        fun diff(a: Float, b: Float): Float = ((b - a + 540f) % 360f) - 180f
        while (true) {
            delay(16); val now = android.os.SystemClock.uptimeMillis()
            val dt = if (last == 0L) 16L else (now - last).coerceIn(1L, 100L); last = now
            val f = ms.fix
            val u = ms.user
            if (f == null && u == null) continue
            if (dLat.isNaN() || dLon.isNaN()) {
                dLat = f?.lat ?: u!!.latitude
                dLon = f?.lon ?: u!!.longitude
                lastAcc = -1f
            }
            val k = 1.0 - Math.exp(-dt / 260.0)
            val moving = f != null && f.speed > 1.2f && f.hasBearing
            val tLat = if (f != null) {
                val age = ((System.currentTimeMillis() - f.time).coerceIn(0L, 2500L)) / 1000.0
                f.lat + if (moving) Math.cos(Math.toRadians(f.bearing.toDouble())) * f.speed * age / 111_000.0 else 0.0
            } else u!!.latitude
            val tLon = if (f != null) {
                val age = ((System.currentTimeMillis() - f.time).coerceIn(0L, 2500L)) / 1000.0
                f.lon + if (moving) Math.sin(Math.toRadians(f.bearing.toDouble())) * f.speed * age / (111_000.0 * Math.cos(Math.toRadians(f.lat))) else 0.0
            } else u!!.longitude
            val acc = f?.acc ?: 20f
            val dx = (tLon - dLon) * 83_000; val dy = (tLat - dLat) * 111_000
            dLat += (tLat - dLat) * k; dLon += (tLon - dLon) * k
            val wantBear = if (moving && f != null) f.bearing else ms.heading
            val bearK = (1.0 - Math.exp(-dt / 120.0)).toFloat()
            val posMoved = dx * dx + dy * dy > 0.01 || lastAcc < 0f || Math.abs(acc - lastAcc) > 1f
            var coneChanged = false
            if (ms.track != 2 && !wantBear.isNaN()) {
                val bearDelta = Math.abs(diff(dBear, wantBear))
                if (bearDelta > 0.5f) {
                    dBear = (dBear + diff(dBear, wantBear) * bearK + 360f) % 360f
                    coneChanged = true
                }
            }
            var camMoved = false
            if (ms.track > 0) {
                val cb = if (ms.track == 2) (if (wantBear.isNaN()) camBear else wantBear) else 0f
                val camDelta = Math.abs(diff(camBear, cb))
                if (camDelta > 0.6f) {
                    camBear = (camBear + diff(camBear, cb) * bearK + 360f) % 360f
                    camMoved = true
                }
                val z = m.cameraPosition.zoom
                val nz = if (z < 15.2) z + (16.2 - z) * k else z
                if (posMoved || camMoved || Math.abs(nz - z) > 0.01) {
                    m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(LatLng(dLat, dLon)).bearing(camBear.toDouble()).zoom(nz).tilt(0.0).build()))
                }
            }
            // In track == 2 the cone is viewport-locked straight up, so skip GeoJSON churn on pure rotations!
            val needGeo = posMoved || (ms.track != 2 && coneChanged) || (ms.track == 2 && !wantBear.isNaN() && shownBear.isNaN())
            if (needGeo && now - lastSet >= 33) {
                lastSet = now; lastAcc = acc; shownLat = dLat; shownLon = dLon
                shownBear = if (ms.track == 2) camBear else dBear
                val bOut = when {
                    wantBear.isNaN() && ms.heading.isNaN() -> Float.NaN
                    ms.track == 2 -> camBear
                    else -> dBear
                }
                st.src("user")?.setGeoJson(MapKit.userPoint(dLat, dLon, acc, bOut))
            }
            idle = if (posMoved || camMoved || coneChanged) 0 else idle + 1
            if (ms.track == 0 && idle > 30) break
        }
    }

    val shapesReady by Shapes.ready.collectAsState()
    LaunchedEffect(style, ms.route, ms.focusDir, ms.focusVariant, shapesReady) {
        val (l, s) = MapKit.routeJson(ms.route, ms.focusDir, ms.focusVariant)
        style?.src("route")?.setGeoJson(l); style?.src("rstops")?.setGeoJson(s)
    }
    LaunchedEffect(ms.focusLine, ms.focusDir, ms.focusVariant, ms.viewTick) {
        val l = ms.focusLine ?: return@LaunchedEffect
        routeSwitching = true
        val r = Repo.route(l); ms.route = r
        if (r != null) {
            ms.focusDir = r.dirs.keys.firstOrNull { it == ms.focusDir } ?: r.dirs.keys.first()
            val pts = MapKit.routePoints(r, ms.focusDir, ms.focusVariant) ?: emptyList()
            if (pts.size > 1) map?.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(pts).build(), (70 * density).toInt()))
        }
        delay(420)
        routeSwitching = false
    }
    val extraName = stringResource(R.string.variant_other)
    LaunchedEffect(ms.focusLine, ms.focusDir, ms.viewTick) {
        val l = ms.focusLine ?: return@LaunchedEffect
        ms.extras = Variants.of(Repo.timetable(l), l, ms.focusDir) { extraName.format(it) }
    }
    LaunchedEffect(style, ms.place) {
        val pl = ms.place
        style?.src("place")?.setGeoJson(MapKit.fc(pl?.let { MapKit.pt(it.lat, it.lon, "\"t\":\"" + it.name.replace("\\", "").replace("\"", "'") + "\"") } ?: ""))
        if (pl != null) { ms.track = 0; map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pl.lat, pl.lon), 15.5), 700) }
    }
    LaunchedEffect(ms.center) { ms.center?.let { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(it, 16.0), 600); ms.center = null } }

    // vehicles glide between samples (line mode), plain dots for the whole fleet
    LaunchedEffect(style, ms.live, ms.selected, ms.focusLine, ms.only, ms.focusDir, ms.focusVariant, ms.extras, shapesReady) {
        val focus = ms.focusLine != null; val st = style ?: return@LaunchedEffect
        val road = ms.focusLine?.let { Shapes.pick(it, ms.focusDir, ms.focusVariant) }?.let { Shapes.points(it) }
        val vs = road?.let { (la, lo) -> Variants.headed(ms.vehicles, la, lo) } ?: ms.vehicles
        val sb = StringBuilder(vs.size * 140 + 48)
        val selDoor = ms.selected?.door
        fun buildJson(e: Double, from: Map<String, Pair<Double, Double>>?): String {
            sb.setLength(0)
            sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
            for (i in vs.indices) {
                if (i > 0) sb.append(',')
                val v = vs[i]
                val f = from?.get(v.door)
                val la = if (f != null) f.first + (v.lat - f.first) * e else v.lat
                val lo = if (f != null) f.second + (v.lon - f.second) * e else v.lon
                sb.append(MapKit.vehicleFeature(v, la, lo, focus, v.door == selDoor))
            }
            sb.append("]}")
            return sb.toString()
        }
        if (!focus || vs.size > 80) { st.src("veh")?.setGeoJson(buildJson(1.0, null)); vs.forEach { prevPos[it.door] = it.lat to it.lon }; return@LaunchedEffect }
        val from = vs.associate { it.door to (prevPos[it.door] ?: (it.lat to it.lon)) }
        val t0 = System.currentTimeMillis(); val dur = 2200L
        while (true) {
            val t = ((System.currentTimeMillis() - t0).toDouble() / dur).coerceAtMost(1.0); val e = t * t * (3 - 2 * t) // smoothstep
            st.src("veh")?.setGeoJson(buildJson(e, from))
            if (t >= 1.0) break; delay(66)
        }
        vs.forEach { prevPos[it.door] = it.lat to it.lon }
    }

    // clean-map mode: hide every bus layer, draw only the chosen places
    LaunchedEffect(style, ms.poi, ms.poiSelected, ms.poiTick, dark) {
        val st = style ?: return@LaunchedEffect; val set = ms.poi
        listOf("stops", "rstops", "route", "traffic", "traffic-major", "veh-dot", "veh-wedge", "veh-bus").forEach { st.getLayer(it)?.setProperties(org.maplibre.android.style.layers.PropertyFactory.visibility(if (set != null) "none" else "visible")) }
        if (set != null) MapKit.ensurePoiImages(ctx, st, set, colors, density)
        val (l, p) = MapKit.poiJson(set, ms.poiSelected)
        st.src("poi-line")?.setGeoJson(l); st.src("poi-pt")?.setGeoJson(p)
    }
    LaunchedEffect(map, ms.poiTick) {
        val m = map ?: return@LaunchedEffect; val set = ms.poi ?: return@LaunchedEffect
        val f = set.points.firstOrNull { it.id == set.focus }
        if (f != null) m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(f.lat, f.lon), 15.5), 600)
        else if (set.points.size > 1) m.easeCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(set.points.map { LatLng(it.lat, it.lon) } + set.parts.orEmpty().flatMap { p -> p.points.map { LatLng(it.first, it.second) } }).build(), (60 * density).toInt()), 600)
        else set.points.firstOrNull()?.let { m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lon), 15.0), 600) }
    }

    LaunchedEffect(Unit) { ms.showPlaces = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("map_places", true) }
    LaunchedEffect(style, ms.showPlaces, ms.poi != null, camTick, visible) {
        val m = map ?: return@LaunchedEffect; val st = style ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        val zoom = m.cameraPosition.zoom
        if (!ms.showPlaces || ms.poi != null || zoom < 13.8) { st.src("places")?.setGeoJson(MapKit.fc("")); return@LaunchedEffect }
        delay(120) // a further camera move cancels this before any work is done
        val b = m.projection.visibleRegion.latLngBounds
        val json = withContext(Dispatchers.Default) {
            val features = com.mmetem55.vardimi.data.PlaceIndex.inView(ctx, b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast, zoom).map { p ->
                val type = p.kind.substringAfter(':').toIntOrNull() ?: 20
                val icon = if (type == 6 && (p.name.contains("Kilise") || p.name.contains("Church"))) "pl-church" else if (type == 6 && p.name.contains("Sinagog")) "pl-synagogue" else "pl-$type"
                org.json.JSONObject().put("type", "Feature")
                    .put("geometry", org.json.JSONObject().put("type", "Point").put("coordinates", org.json.JSONArray().put(p.lon).put(p.lat)))
                    .put("properties", org.json.JSONObject().put("n", p.name).put("s", p.sub).put("k", p.kind).put("i", icon).put("c", "#%06X".format(com.mmetem55.vardimi.ui.screens.placeColor(p.kind) and 0xFFFFFF))
                        .put("r", com.mmetem55.vardimi.data.PlaceIndex.rank(type)).put("la", p.lat).put("lo", p.lon))
            }
            // parsed here, so the main thread receives ready objects
            org.maplibre.geojson.FeatureCollection.fromJson("{\"type\":\"FeatureCollection\",\"features\":[" + features.joinToString(",") + "]}")
        }
        st.src("places")?.setGeoJson(json)
    }

    // traffic overlay: only the visible area (plus a margin) is built; panning inside it costs nothing, leaving it builds the next area
    var shown by remember { mutableStateOf<DoubleArray?>(null) } // south, west, north, east, zoom bucket, data stamp
    /** [v] 0..1 of the appearance: main roads sharpen first, side streets follow. */
    fun reveal(st: Style, v: Float) {
        for ((id, from) in listOf("traffic-major" to 0f, "traffic" to 0.4f)) (st.getLayer(id) as? org.maplibre.android.style.layers.LineLayer)?.let {
            val t = ((v - from) / 0.6f).coerceIn(0f, 1f)
            it.setLineOpacityTransition(TransitionOptions(0, 0)); it.setLineBlurTransition(TransitionOptions(0, 0))
            it.setProperties(PropertyFactory.lineOpacity(0.95f * t), PropertyFactory.lineBlur(8f * (1f - t)))
        }
    }
    /** Streets that appear when zooming in: they start faint and sharpen, the roads already shown do not blink. */
    fun sharpen(st: Style, v: Float) {
        (st.getLayer("traffic") as? org.maplibre.android.style.layers.LineLayer)?.let {
            it.setLineOpacityTransition(TransitionOptions(0, 0)); it.setLineBlurTransition(TransitionOptions(0, 0))
            it.setProperties(PropertyFactory.lineOpacity(0.95f * (0.2f + 0.8f * v)), PropertyFactory.lineBlur(7f * (1f - v)))
        }
    }
    LaunchedEffect(style, ms.traffic, camTick) {
        val m = map ?: return@LaunchedEffect; val st = style ?: return@LaunchedEffect
        if (!ms.traffic || ms.poi != null || m.cameraPosition.zoom < 8.0) { st.src("traffic")?.setGeoJson(MapKit.fc("")); shown = null; return@LaunchedEffect }
        if (!Traffic.hasData() && !Traffic.ready) Traffic.ensureGeometry(userRequested = true) // the user asked for traffic: download even on mobile data
        suspend fun build(force: Boolean) {
            val b = m.projection.visibleRegion.latLngBounds; val z = m.cameraPosition.zoom
            val bucket = when { z < 10.5 -> 0.0; z < 12.0 -> 1.0; z < 13.5 -> 2.0; else -> 3.0 }
            val sh = shown
            val inside = sh != null && sh[4] == bucket && sh[5] == Traffic.stamp().toDouble() && b.latitudeSouth >= sh[0] && b.longitudeWest >= sh[1] && b.latitudeNorth <= sh[2] && b.longitudeEast <= sh[3]
            if (inside && !force) return
            val padLat = (b.latitudeNorth - b.latitudeSouth) * (if (z < 12) 0.2 else 0.5); val padLon = (b.longitudeEast - b.longitudeWest) * (if (z < 12) 0.2 else 0.5)
            val box = doubleArrayOf(b.latitudeSouth - padLat, b.longitudeWest - padLon, b.latitudeNorth + padLat, b.longitudeEast + padLon)
            if (sh == null) ms.trafficLoading = true // the spinner marks the first load, not every redraw while panning
            val json = Traffic.geoJson(box[0], box[1], box[2], box[3], z)
            val first = sh == null
            val closer = sh != null && bucket > sh[4]
            if (first) reveal(st, 0f) else if (closer) sharpen(st, 0f)
            st.src("traffic")?.setGeoJson(json)
            shown = doubleArrayOf(box[0], box[1], box[2], box[3], bucket, Traffic.stamp().toDouble())
            ms.trafficLoading = false
            if (first) {
                delay(90)
                // finally: a camera move cancels this effect, the roads must not stay half drawn
                try { androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(1100)) { v, _ -> reveal(st, v) } } finally { reveal(st, 1f) }
            } else if (closer) {
                delay(90)
                try { androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(800)) { v, _ -> sharpen(st, v) } } finally { sharpen(st, 1f) }
            }
        }
        if (Traffic.hasData()) build(false)
        val stamp = Traffic.stamp()
        Traffic.speeds(); Traffic.refreshIndex()
        if (Traffic.stamp() != stamp || !Traffic.hasData() || stamp == 0L) build(true)
        ms.trafficLoading = false
    }

    // live data: ONLY on open / refresh press. Cached copies younger than the TTL cost no API call.
    LaunchedEffect(ms.fetchTick, ms.forceTick, ms.focusLine, ms.fleet, visible) {
        if (!visible) return@LaunchedEffect
        val l = ms.focusLine
        if (l == null && !ms.fleet) return@LaunchedEffect
        ms.loading = true
        val force = ms.forceTick > 0
        val r = if (l != null) Repo.live(l, if (force) Repo.REFRESH_MIN else Repo.LINE_TTL) else Repo.fleet(if (force) Repo.REFRESH_MIN else Repo.FLEET_TTL)
        ms.live = r; Repo.quotaRefresh(); ms.loading = false
    }

    fun locate() {
        scope.launch {
            ms.locating = true
            Locator.last(ctx)?.let { ms.user = it; if (ms.fix == null) map?.animateCamera(CameraUpdateFactory.newLatLngZoom(it, 16.0), 500) } // instant answer from the cached fix
            ms.track = 1 // starts the live updates; the frame loop follows from here
            Locator.fresh(ctx)?.let { f -> ms.user = f; if (ms.fix == null) map?.animateCamera(CameraUpdateFactory.newLatLngZoom(f, 16.0), 500) }
            ms.locating = false
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (Locator.allowed(ctx)) locate() }
    fun requestLocate() {
        if (!Locator.allowed(ctx)) { permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)); return }
        when (ms.track) { 0 -> locate(); 1 -> ms.track = 2; else -> { ms.track = 1; map?.animateCamera(CameraUpdateFactory.bearingTo(0.0), 500) } } // idle -> follow -> compass -> follow
    }

    val mapReady = mapPainted && style != null && !routeSwitching
    val mapAlpha by animateFloatAsState(
        targetValue = if (mapReady && visible) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "mapAlpha",
    )
    val mapReveal by animateFloatAsState(
        targetValue = if (visible && !routeSwitching) 1f else 0.95f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "mapReveal",
    )
    val mapLift by animateFloatAsState(
        targetValue = if (visible) 0f else 22f * density,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "mapLift",
    )
    Box(Modifier.fillMaxSize().background(cs.surface)) {
        AndroidView(
            { mapView },
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = mapAlpha
                    scaleX = mapReveal
                    scaleY = mapReveal
                    translationY = mapLift
                },
        )
        AnimatedVisibility(
            visible = !mapReady,
            enter = fadeIn(tween(durationMillis = 160, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(durationMillis = 420, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val pulse = rememberInfiniteTransition(label = "mapVeilPulse")
            val scale by pulse.animateFloat(
                initialValue = 0.92f,
                targetValue = 1.08f,
                animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "mapVeilScale",
            )
            val iconAlpha by pulse.animateFloat(
                initialValue = 0.45f,
                targetValue = 0.95f,
                animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "mapVeilAlpha",
            )
            Box(Modifier.fillMaxSize().background(cs.surface), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = iconAlpha }
                            .background(cs.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(28.dp))
                    }
                    Surface(color = cs.surfaceContainerHigh, shape = CircleShape) {
                        Text(
                            "Harita hazırlanıyor…",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
        Text("© OpenStreetMap · OpenFreeMap · İBB", Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 8.dp + navPad), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)

        Column(Modifier.statusBarsPadding().padding(12.dp).widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ms.poi != null) MapChip(ms.poi!!.title, {}, Icons.Filled.Place, selected = true, onClose = { ms.poi = null; ms.poiSelected = null }) else {
            // two rows. Top: search, traffic, live status, quota. Bottom: the line and its direction.
            val live = ms.focusLine != null || ms.fleet
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MapChip(if (live) "" else stringResource(R.string.place_search), { ms.searching = true }, Icons.Filled.Search, modifier = if (live) Modifier else Modifier.weight(1f))
                MapChip(tIndex?.let { "%$it" } ?: "—", { ms.traffic = !ms.traffic }, Icons.Filled.Traffic, selected = ms.traffic, busy = ms.trafficLoading, caption = stringResource(R.string.chip_traffic))
                if (live) {
                    val l = ms.live
                    val rest = Modifier.weight(1f)
                    when {
                        l.throttled -> MapChip(stringResource(R.string.throttled), {}, modifier = rest)
                        l.error != null -> MapChip(stringResource(R.string.live_down, l.error), {}, modifier = rest)
                        l.ageMs >= 0 -> MapChip(stringResource(R.string.vehicle_count, ms.vehicles.size), {}, caption = stringResource(R.string.updated_ago, (l.ageMs / 1000).toInt()), modifier = rest)
                        else -> MapChip("…", {}, modifier = rest)
                    }
                }
                MapChip("$quota/${Repo.limiter.limit}", {}, caption = stringResource(R.string.chip_quota))
            }
            if (live || ms.only != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ms.fleet) MapChip(stringResource(R.string.all_fleet), { }, Icons.Filled.DirectionsBus, selected = true, onClose = { ms.fleet = false; ms.clear() })
                ms.focusLine?.let { l -> LineChip(ms, l, onOpenLine) }
                val only = ms.only
                val r = ms.route
                if (only != null) MapChip(only, { ms.only = null }, Icons.Filled.FilterAlt, selected = true, onClose = { ms.only = null }, caption = stringResource(R.string.chip_filter))
                else if (ms.focusLine != null && r != null && r.dirs.size > 1)
                    DirectionSwitch(r.dirs.keys.map { d -> DirOption(d, r.dirs[d]?.lastOrNull()?.name ?: d, null, r.dirs[d]?.firstOrNull()?.name.orEmpty()) }, ms.focusDir, { ms.pickDirection(it) }, Modifier.weight(1f), solid = true)
            }
            if (tStatus.isNotBlank()) MapChip(tStatus, {})
            }
        }

        val activeMap = map
        var lastStop by remember { mutableStateOf<StopBubble?>(null) }
        ms.stopSelected?.let { lastStop = it }
        if (lastStop != null && activeMap != null && !ms.searching) {
            val s = lastStop!!
            LaunchedEffect(s, activeMap) { syncStopScreen(activeMap) }
            StopCalloutBubble(
                stop = s,
                visible = ms.stopSelected != null && !stopScreenX.isNaN() && !stopScreenY.isNaN(),
                anchorX = stopScreenX,
                anchorY = stopScreenY,
                onDetails = { ms.stopSelected = null; onStop(s.code) },
                onDirections = {
                    ms.stopSelected = null
                    onRoute(com.mmetem55.vardimi.data.Places.Place(s.name, s.lat, s.lon, s.sub, "stop"))
                },
            )
        }
        androidx.compose.animation.AnimatedVisibility(ms.searching, Modifier.zIndex(1f), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it / 8 }, exit = androidx.compose.animation.fadeOut()) { PlaceSearch(ms, onClose = { ms.searching = false }) }
        if (showLayers) LayerSheet(ms) { showLayers = false }
        ms.place?.let { pl ->
            SectionCard(extraLarge = true, modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, top = 12.dp, end = 96.dp, bottom = 14.dp + navPad).widthIn(max = 420.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        if (pl.sub.isNotBlank()) Text(pl.sub, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    IconAction(Icons.Filled.Close, null, { ms.place = null })
                }
                SmallButton(stringResource(R.string.tile_plan), { onRoute(pl) }, Icons.Filled.Directions, filled = true)
            }
        }
        val spd = ms.fix?.takeIf { ms.track > 0 && it.speed >= 0f }?.let { (it.speed * 3.6f).let { v -> if (v < 2f) 0 else Math.round(v) } }
        androidx.compose.animation.AnimatedVisibility(spd != null, Modifier.align(Alignment.BottomEnd).padding(end = 76.dp, bottom = 14.dp + navPad), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.8f)) {
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = cs.surface, tonalElevation = 3.dp, shadowElevation = 4.dp, modifier = Modifier.size(58.dp)) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("${spd ?: 0}", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                    Text(stringResource(R.string.unit_kmh), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 14.dp + navPad), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ms.focusLine != null || ms.fleet) MapButton(Icons.Filled.Refresh, stringResource(R.string.refresh), { if (!ms.loading) ms.forceTick++ }, accent = true, busy = ms.loading)
            if (Math.abs(bearingNow) > 1f && ms.track != 2) MapButton(Icons.Filled.Explore, stringResource(R.string.north_up), { map?.animateCamera(CameraUpdateFactory.bearingTo(0.0), 400) })
            MapButton(Icons.Filled.Layers, stringResource(R.string.map_layers), { showLayers = true })
            MapButton(if (ms.track == 2) Icons.Filled.Navigation else Icons.Filled.MyLocation, stringResource(R.string.my_location), { if (!ms.locating) requestLocate() }, accent = ms.track > 0, busy = ms.locating)
            ms.poi?.let { set -> set.points.firstOrNull { it.id == ms.poiSelected }?.let { p ->
                SectionCard(extraLarge = true, modifier = Modifier.widthIn(max = 420.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                            p.sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) }
                        }
                        if (p.kind == "vehicle") {
                            var vehRefreshing by remember(p.id) { mutableStateOf(false) }
                            IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), {
                                if (!vehRefreshing) scope.launch {
                                    vehRefreshing = true
                                    val fresh = runCatching { Repo.fleet(maxAgeMs = 0L).vehicles.firstOrNull { it.door.equals(p.title, ignoreCase = true) } }.getOrNull()
                                    if (fresh != null) {
                                        val h = fresh.hat?.takeIf { it.isNotBlank() }
                                        if (h != null) {
                                            ms.showLine(h, fresh.yon, fresh.door, fresh.guzergah)
                                        } else {
                                            val dirTxt = listOfNotNull(
                                                fresh.plate?.takeIf { it.isNotBlank() },
                                                fresh.yon?.takeIf { it.isNotBlank() }?.let { if (it == "G") "Gidiş" else if (it == "D") "Dönüş" else it },
                                                fresh.dest?.takeIf { it.isNotBlank() }?.let { "→ $it" },
                                                fresh.time.takeIf { it.isNotBlank() }
                                            ).joinToString(" · ").ifBlank { null }
                                            val np = Poi(p.id, fresh.lat, fresh.lon, fresh.door, dirTxt, p.color, kind = "vehicle")
                                            ms.showPoi(PoiSet(fresh.door, listOf(np), focus = np.id))
                                        }
                                    }
                                    vehRefreshing = false
                                }
                            }, busy = vehRefreshing)
                        }
                        IconAction(Icons.Filled.Close, null, { ms.poiSelected = null })
                    }
                    if (p.kind == "vehicle") {
                        SmallButton(stringResource(R.string.tile_plan), {
                            onRoute(com.mmetem55.vardimi.data.Places.Place(p.title, p.lat, p.lon, p.sub.orEmpty(), "vehicle"))
                        }, Icons.Filled.Directions, filled = true)
                    } else {
                        p.action?.let { a -> SmallButton(stringResource(R.string.details), { onPoiAction(a) }, Icons.Filled.Info, filled = true) }
                    }
                }
            } }
            var lastBus by remember { mutableStateOf<Vehicle?>(null) }
            ms.selected?.let { lastBus = it }
            androidx.compose.animation.AnimatedVisibility(ms.selected != null, enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 }, exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 3 }) { lastBus?.let { v ->
                SectionCard(extraLarge = true, modifier = Modifier.widthIn(max = 420.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Monogram(v.door)
                        Column(Modifier.weight(1f)) {
                            Text(listOfNotNull(v.hat, v.dest?.let { "→ $it" }).joinToString(" ").ifBlank { v.door }, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(if (v.speed >= 0) "${v.speed.toInt()} ${stringResource(R.string.unit_kmh)}" else "— ${stringResource(R.string.unit_kmh)}", v.time.takeIf { it.isNotBlank() }, v.plate, v.operator).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        IconAction(Icons.Filled.Close, null, { ms.selected = null })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton(stringResource(R.string.only_this), { ms.only = v.door; ms.selected = null }, Icons.Filled.FilterAlt, filled = true)
                        v.hat?.takeIf { ms.focusLine == null }?.let { h -> SmallButton(h, { onOpenLine(h) }) }
                    }
                }
            } }
        }
    }
}

/** Full-width search panel: bundled well-known places first, the Photon geocoder for the rest. */
@Composable
private fun PlaceSearch(ms: MapState, onClose: () -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    var q by remember { mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    androidx.activity.compose.BackHandler { onClose() }
    Surface(Modifier.fillMaxSize(), color = cs.surface) {
        Column(Modifier.statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconAction(Icons.AutoMirrored.Filled.ArrowBack, null, onClose)
                SearchField(q, { q = it }, stringResource(R.string.place_search), Modifier.weight(1f).focusRequester(focus))
            }
            com.mmetem55.vardimi.ui.screens.PlaceFinder(ms, q, { ms.place = it; ms.searching = false }, Modifier.weight(1f))
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun LayerSheet(ms: MapState, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<Layer?>(null) }; var failed by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.map_layers), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.layer_places)) },
                supportingContent = { Text(stringResource(R.string.layer_places_sub)) },
                leadingContent = { Icon(Icons.Filled.Place, null) },
                trailingContent = { androidx.compose.material3.Switch(ms.showPlaces, null) },
                modifier = Modifier.clickable { ms.showPlaces = !ms.showPlaces; ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("map_places", ms.showPlaces).apply() },
            )
            Layer.values().forEach { l ->
                ListItem(
                    headlineContent = { Text(stringResource(l.title)) },
                    leadingContent = { if (busy == l) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else Icon(l.icon, null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable(enabled = busy == null) {
                        failed = false
                        busy = l
                        scope.launch { val set = runCatching { l.build(ctx) }.getOrNull(); busy = null; if (set != null) { ms.showPoi(set); onClose() } else failed = true }
                    },
                )
            }
            if (failed) Text(stringResource(R.string.layer_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** The focused line. With extra routes its menu picks one of them; otherwise it opens the line page. */
@Composable
private fun LineChip(ms: MapState, line: String, onOpenLine: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val extras = ms.extras
    val picked = extras.firstOrNull { it.code == ms.focusVariant }
    fun count(code: String?) = if (ms.live.ageMs < 0) "" else Variants.onRoute(Variants.inDirection(ms.live.vehicles, ms.focusDir), code, extras).size.takeIf { it > 0 }?.let { " · $it" }.orEmpty()
    Box {
        MapChip(if (extras.isEmpty()) line else "$line ▾", { if (extras.isEmpty()) onOpenLine(line) else menu = true }, Icons.Filled.DirectionsBus, selected = true, onClose = { ms.clear() },
            caption = picked?.label ?: stringResource(R.string.chip_line), modifier = Modifier.widthIn(max = 170.dp))
        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
            @Composable
            fun item(text: String, on: Boolean, click: () -> Unit) = androidx.compose.material3.DropdownMenuItem(
                { Text(text, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else null) }, { menu = false; click() })
            item(stringResource(R.string.main_route) + count(null), picked == null) { ms.pickVariant(null) }
            extras.forEach { v -> item(v.label + count(v.code), picked?.code == v.code) { ms.pickVariant(v.code) } }
            androidx.compose.material3.HorizontalDivider()
            item(stringResource(R.string.line_page), false) { onOpenLine(line) }
        }
    }
}


/** Fixed-width compact stop callout anchored above the tapped stop pin with zero first-frame ghost and smooth pop animation. */
@Composable
private fun StopCalloutBubble(
    stop: StopBubble,
    visible: Boolean,
    anchorX: Float,
    anchorY: Float,
    onDetails: () -> Unit,
    onDirections: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val screenW = with(density) { cfg.screenWidthDp.dp.toPx() }
    val screenH = with(density) { cfg.screenHeightDp.dp.toPx() }
    val bubbleWidthDp = 248.dp
    val bubbleW = with(density) { bubbleWidthDp.toPx() }
    var bubbleH by remember(stop.code) { mutableIntStateOf(0) }
    val measured = bubbleH > 0
    val marginPx = with(density) { 12.dp.toPx() }
    val arrowH = with(density) { 8.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }

    val onScreen = !anchorX.isNaN() && !anchorY.isNaN() &&
        anchorX >= -12f && anchorX <= screenW + 12f &&
        anchorY >= 64f && anchorY <= screenH - 12f
    val animProgress by animateFloatAsState(
        targetValue = if (visible && measured && onScreen) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 180 else 120, easing = FastOutSlowInEasing),
        label = "stopBubble",
    )
    if (!visible && animProgress <= 0.01f) return

    val leftPx = (anchorX - bubbleW / 2f).coerceIn(marginPx, (screenW - bubbleW - marginPx).coerceAtLeast(marginPx))
    val topPx = (anchorY - bubbleH - arrowH - gapPx).coerceIn(marginPx, (screenH - bubbleH - arrowH - marginPx).coerceAtLeast(marginPx))
    val pointerEdge = with(density) { 18.dp.toPx() }
    val pointerOffset = (anchorX - leftPx).coerceIn(pointerEdge, (bubbleW - pointerEdge).coerceAtLeast(pointerEdge))
    val pivotX = (pointerOffset / bubbleW).coerceIn(0.08f, 0.92f)
    val scale = 0.88f + 0.12f * animProgress
    val slideY = (1f - animProgress) * with(density) { 8.dp.toPx() }

    Column(
        modifier = Modifier
            .offset { androidx.compose.ui.unit.IntOffset(leftPx.toInt(), topPx.toInt()) }
            .graphicsLayer {
                alpha = if (measured) animProgress else 0f
                scaleX = scale
                scaleY = scale
                translationY = slideY
                transformOrigin = TransformOrigin(pivotX, 1f)
            }
            .zIndex(2f),
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            color = if (com.mmetem55.vardimi.ui.components.LocalHazeState.current != null) cs.surfaceContainerHigh.copy(alpha = 0.84f) else cs.surfaceContainerHigh,
            contentColor = cs.onSurface,
            shadowElevation = 6.dp,
            tonalElevation = 4.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier
                .width(bubbleWidthDp)
                .onGloballyPositioned { c -> bubbleH = c.size.height },
        ) {
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = visible, onClick = onDetails)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = stop.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (stop.sub.isNotBlank()) {
                        Text(
                            text = stop.sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .width(68.dp)
                        .fillMaxHeight()
                        .background(cs.primary)
                        .clickable(enabled = visible, onClick = onDirections)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Directions,
                        contentDescription = stringResource(R.string.stop_directions),
                        tint = cs.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.stop_directions),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .width(bubbleWidthDp)
                .height(8.dp),
        ) {
            val half = 7.dp.toPx()
            val edge = half + 4.dp.toPx()
            if (size.width <= edge * 2f) return@Canvas
            val px = pointerOffset.coerceIn(edge, (size.width - edge).coerceAtLeast(edge))
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(px - half, 0f)
                lineTo(px + half, 0f)
                lineTo(px, size.height)
                close()
            }
            drawPath(path, color = cs.surfaceContainerHigh)
        }
    }
}
