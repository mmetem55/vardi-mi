package com.mmetem55.vardimi.ui.map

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
class PoiSet(val title: String, val points: List<Poi>, val line: List<Pair<Double, Double>>? = null, val lineColor: Int? = null, val focus: String? = null)

class MapState {
    var focusLine by mutableStateOf<String?>(null)
    var focusDir by mutableStateOf("G")
    var focusVariant by mutableStateOf<String?>(null) // route variant code (extra service) or null = main
    var fleet by mutableStateOf(false)
    var traffic by mutableStateOf(false)
    var live by mutableStateOf(LiveResult(emptyList(), -1, false))
    var route by mutableStateOf<Route?>(null)
    var selected by mutableStateOf<Vehicle?>(null)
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
    var fix by mutableStateOf<Fix?>(null) // latest live position sample
    var track by mutableIntStateOf(0) // 0 free map, 1 follow my position, 2 follow with the map turning to my heading
    var heading by mutableFloatStateOf(Float.NaN) // compass heading, degrees from true north
    var trafficLoading by mutableStateOf(false)
    var fetchTick by mutableIntStateOf(0) // bump = fetch now (respecting cache age)
    var forceTick by mutableIntStateOf(0) // bump = user pressed refresh

    /** Clears every filter and mode (line, fleet, traffic, places, search marker, location tracking) before a new view is applied. */
    fun reset() {
        clear(); focusVariant = null; fleet = false; traffic = false; poi = null; poiSelected = null; place = null; searching = false; center = null
        track = 0; locating = false
    }

    fun showLine(code: String, dir: String? = null, door: String? = null, variant: String? = null) {
        reset(); focusVariant = variant; focusLine = code; only = door; dir?.let { focusDir = it }
        Repo.liveCached(code)?.let { live = it } ?: run { live = LiveResult(emptyList(), -1, false) }
        fetchTick++
    }
    /** Switches to the clean map: bus lines, fleet, traffic and live vehicles are reset, only [set] is shown. */
    fun showPoi(set: PoiSet) {
        reset(); poi = set; poiSelected = set.focus; poiTick++
    }
    fun clear() { focusLine = null; selected = null; only = null; route = null; live = LiveResult(emptyList(), -1, false) }
    val vehicles get() = live.vehicles.let { v -> only?.let { d -> v.filter { it.door == d } } ?: v }
}

fun lastLocation(ctx: Context): LatLng? = Locator.last(ctx)

private val prevPos = HashMap<String, Pair<Double, Double>>()

@Composable
fun MapScreen(ms: MapState, visible: Boolean, onOpenStop: (Int) -> Unit, onOpenLine: (String) -> Unit, onPoiAction: (String) -> Unit = {}) {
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

    val mapView = rememberMapView()
    var showLayers by remember { mutableStateOf(false) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var camTick by remember { mutableIntStateOf(0) }
    var bearingNow by remember { mutableFloatStateOf(0f) }
    val onStop by rememberUpdatedState(onOpenStop)
    var shownLat by remember { mutableDoubleStateOf(Double.NaN) }; var shownLon by remember { mutableDoubleStateOf(Double.NaN) }; var shownBear by remember { mutableFloatStateOf(Float.NaN) }
    val msRef by rememberUpdatedState(ms)

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.setMinZoomPreference(9.5); m.setMaxZoomPreference(19.0)
            m.setLatLngBoundsForCameraTarget(MapKit.ISTANBUL)
            m.setPrefetchZoomDelta(if (Net.isSaver) 0 else 1) // less tile prefetch = lighter on CPU/network
            m.uiSettings.isRotateGesturesEnabled = true; m.uiSettings.isTiltGesturesEnabled = false
            m.uiSettings.isCompassEnabled = false; m.uiSettings.isLogoEnabled = false; m.uiSettings.isAttributionEnabled = false
            m.cameraPosition = CameraPosition.Builder().target(LatLng(41.0136, 28.9550)).zoom(11.5).build()
            m.addOnCameraIdleListener { camTick++; bearingNow = m.cameraPosition.bearing.toFloat() }
            // a pan hands the map back to the user (like Google Maps); a manual rotation leaves compass mode
            m.addOnMoveListener(object : MapLibreMap.OnMoveListener { override fun onMoveBegin(d: org.maplibre.android.gestures.MoveGestureDetector) { msRef.track = 0 }; override fun onMove(d: org.maplibre.android.gestures.MoveGestureDetector) {}; override fun onMoveEnd(d: org.maplibre.android.gestures.MoveGestureDetector) {} })
            m.addOnRotateListener(object : MapLibreMap.OnRotateListener { override fun onRotateBegin(d: org.maplibre.android.gestures.RotateGestureDetector) { if (msRef.track == 2) msRef.track = 1 }; override fun onRotate(d: org.maplibre.android.gestures.RotateGestureDetector) {}; override fun onRotateEnd(d: org.maplibre.android.gestures.RotateGestureDetector) {} })
            m.addOnMapClickListener { ll ->
                val p = m.projection.toScreenLocation(ll); val r = 24 * density
                val box = RectF(p.x - r, p.y - r, p.x + r, p.y + r)
                val v = m.queryRenderedFeatures(box, "veh-bus", "veh-dot").firstOrNull()?.getStringProperty("door")
                if (v != null) { msRef.selected = msRef.live.vehicles.firstOrNull { it.door == v }; return@addOnMapClickListener true }
                val poiId = m.queryRenderedFeatures(box, "poi-pt").firstOrNull()?.getStringProperty("id")
                if (poiId != null) { msRef.poiSelected = poiId; return@addOnMapClickListener true }
                val s = m.queryRenderedFeatures(box, "stops", "rstops").firstOrNull()?.getNumberProperty("c")?.toInt()
                if (s != null) { onStop(s); return@addOnMapClickListener true }
                msRef.selected = null; false
            }
        }
    }

    LaunchedEffect(map, dark) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setStyle(Style.Builder().fromUri(if (dark) MapKit.STYLE_DARK else MapKit.STYLE_LIGHT)) { st -> MapKit.install(ctx, st, colors, density, mini = false); style = st }
    }

    // all stops: JSON is built off the main thread, once per database load
    val stopsJson by produceState<String?>(null, db) { value = db?.let { d -> withContext(Dispatchers.Default) { StringBuilder().also { sb -> for (i in 0 until d.size) { if (i > 0) sb.append(','); sb.append(MapKit.pt(d.lat[i], d.lon[i], "\"c\":${d.codes[i]}")) } }.toString() } } }
    LaunchedEffect(style, stopsJson) { stopsJson?.let { style?.src("stops")?.setGeoJson(MapKit.fc(it)) } }
    // fallback marker for a one-off fix (no live tracking): static point with its accuracy unknown
    LaunchedEffect(style, ms.user) { if (ms.fix == null) style?.src("user")?.setGeoJson(ms.user?.let { MapKit.userPoint(it.latitude, it.longitude, 20f, Float.NaN) } ?: MapKit.fc("")) }

    // live position: GPS samples while tracking, compass for the viewing cone
    DisposableEffect(ms.track, visible) {
        if (!visible || ms.track == 0 || !Locator.allowed(ctx)) return@DisposableEffect onDispose { }
        val stopGps = Locator.updates(ctx) { f -> val old = msRef.fix; msRef.fix = f; msRef.user = LatLng(f.lat, f.lon); if (old == null) msRef.center = null }
        val stopCompass = Compass.start(ctx, { msRef.fix?.let { Compass.declination(it.lat, it.lon) } ?: 0f }) { h -> msRef.heading = h }
        onDispose { stopGps(); stopCompass() }
    }
    // the marker and the camera glide toward the newest fix every frame (dead-reckoned a little between samples)
    LaunchedEffect(map, style, visible, ms.track, ms.fix?.time) {
        val m = map ?: return@LaunchedEffect; val st = style ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        var f = ms.fix ?: return@LaunchedEffect
        var dLat = (if (shownLat.isNaN()) f.lat else shownLat); var dLon = (if (shownLon.isNaN()) f.lon else shownLon)
        var dBear = if (shownBear.isNaN()) (if (ms.heading.isNaN()) 0f else ms.heading) else shownBear
        var camBear = m.cameraPosition.bearing.toFloat(); var last = 0L; var lastSet = 0L; var idle = 0
        fun diff(a: Float, b: Float): Float = ((b - a + 540f) % 360f) - 180f
        while (true) {
            delay(16); val now = android.os.SystemClock.uptimeMillis()
            val dt = if (last == 0L) 16L else (now - last).coerceIn(1L, 100L); last = now
            f = ms.fix ?: break
            val k = 1.0 - Math.exp(-dt / 260.0)
            val age = ((System.currentTimeMillis() - f.time).coerceIn(0L, 2500L)) / 1000.0
            val moving = f.speed > 1.2f && f.hasBearing
            val tLat = f.lat + if (moving) Math.cos(Math.toRadians(f.bearing.toDouble())) * f.speed * age / 111_000.0 else 0.0
            val tLon = f.lon + if (moving) Math.sin(Math.toRadians(f.bearing.toDouble())) * f.speed * age / (111_000.0 * Math.cos(Math.toRadians(f.lat))) else 0.0
            val dx = (tLon - dLon) * 83_000; val dy = (tLat - dLat) * 111_000
            dLat += (tLat - dLat) * k; dLon += (tLon - dLon) * k
            val wantBear = if (moving) f.bearing else ms.heading
            if (!wantBear.isNaN()) dBear = (dBear + diff(dBear, wantBear) * k.toFloat() + 360f) % 360f
            var changed = dx * dx + dy * dy > 0.01 || (!wantBear.isNaN() && Math.abs(diff(dBear, wantBear)) > 0.4f)
            if (ms.track > 0) {
                val cb = if (ms.track == 2) (if (wantBear.isNaN()) camBear else wantBear) else 0f
                camBear = (camBear + diff(camBear, cb) * (1.0 - Math.exp(-dt / 320.0)).toFloat() + 360f) % 360f
                val z = m.cameraPosition.zoom; val nz = if (z < 15.2) z + (16.2 - z) * k else z
                m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(LatLng(dLat, dLon)).bearing(camBear.toDouble()).zoom(nz).tilt(0.0).build()))
                changed = true
            }
            if (changed && now - lastSet >= 33) {
                lastSet = now; shownLat = dLat; shownLon = dLon; shownBear = dBear
                val uj = MapKit.userPoint(dLat, dLon, f.acc, if (wantBear.isNaN() && ms.heading.isNaN()) Float.NaN else dBear)
                st.src("user")?.setGeoJson(uj)
            }
            idle = if (changed) 0 else idle + 1
            if (ms.track == 0 && idle > 30) break
        }
    }

    val shapesReady by Shapes.ready.collectAsState()
    LaunchedEffect(style, ms.route, ms.focusDir, ms.focusVariant, shapesReady) {
        val (l, s) = MapKit.routeJson(ms.route, ms.focusDir, ms.focusVariant)
        style?.src("route")?.setGeoJson(l); style?.src("rstops")?.setGeoJson(s)
    }
    LaunchedEffect(ms.focusLine, ms.focusDir, ms.focusVariant) {
        val l = ms.focusLine ?: return@LaunchedEffect
        val r = Repo.route(l); ms.route = r
        if (r != null) {
            ms.focusDir = r.dirs.keys.firstOrNull { it == ms.focusDir } ?: r.dirs.keys.first()
            val pts = MapKit.routePoints(r, ms.focusDir, ms.focusVariant) ?: emptyList()
            if (pts.size > 1) map?.easeCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(pts).build(), (70 * density).toInt()), 700)
        }
    }
    LaunchedEffect(style, ms.place) {
        val pl = ms.place
        style?.src("place")?.setGeoJson(MapKit.fc(pl?.let { MapKit.pt(it.lat, it.lon, "\"t\":\"" + it.name.replace("\\", "").replace("\"", "'") + "\"") } ?: ""))
        if (pl != null) { ms.track = 0; map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pl.lat, pl.lon), 15.5), 700) }
    }
    LaunchedEffect(ms.center) { ms.center?.let { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(it, 16.0), 600); ms.center = null } }

    // vehicles glide between samples (line mode), plain dots for the whole fleet
    LaunchedEffect(style, ms.live, ms.selected, ms.focusLine, ms.only) {
        val vs = ms.vehicles; val focus = ms.focusLine != null; val st = style ?: return@LaunchedEffect
        fun json(pos: (Vehicle) -> Pair<Double, Double>) = MapKit.fc(vs.joinToString(",") { v -> val p = pos(v); MapKit.vehicleFeature(v, p.first, p.second, focus, v.door == ms.selected?.door) })
        if (!focus || vs.size > 80) { st.src("veh")?.setGeoJson(json { it.lat to it.lon }); vs.forEach { prevPos[it.door] = it.lat to it.lon }; return@LaunchedEffect }
        val from = vs.associate { it.door to (prevPos[it.door] ?: (it.lat to it.lon)) }
        val t0 = System.currentTimeMillis(); val dur = 2200L
        while (true) {
            val t = ((System.currentTimeMillis() - t0).toDouble() / dur).coerceAtMost(1.0); val e = t * t * (3 - 2 * t) // smoothstep
            st.src("veh")?.setGeoJson(json { v -> val f = from[v.door]!!; (f.first + (v.lat - f.first) * e) to (f.second + (v.lon - f.second) * e) })
            if (t >= 1.0) break; delay(50)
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
        else if (set.points.size > 1) m.easeCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(set.points.map { LatLng(it.lat, it.lon) }).build(), (60 * density).toInt()), 600)
        else set.points.firstOrNull()?.let { m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lon), 15.0), 600) }
    }

    // traffic overlay: only the visible area (plus a margin) is built; panning inside it costs nothing, leaving it builds the next area
    var shown by remember { mutableStateOf<DoubleArray?>(null) } // south, west, north, east, zoom bucket, data stamp
    fun fade(st: Style, to: Float, ms: Long) {
        for (id in listOf("traffic", "traffic-major")) (st.getLayer(id) as? org.maplibre.android.style.layers.LineLayer)?.let { it.setLineOpacityTransition(TransitionOptions(ms, 0)); it.setProperties(PropertyFactory.lineOpacity(to)) }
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
            ms.trafficLoading = true
            val json = Traffic.geoJson(box[0], box[1], box[2], box[3], z)
            val first = sh == null
            if (first) fade(st, 0f, 0)
            st.src("traffic")?.setGeoJson(json)
            shown = doubleArrayOf(box[0], box[1], box[2], box[3], bucket, Traffic.stamp().toDouble())
            if (first) { delay(80); fade(st, 0.95f, 600) }
            ms.trafficLoading = false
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

    Box(Modifier.fillMaxSize()) {
        AndroidView({ mapView }, Modifier.fillMaxSize())
        Text("© OpenStreetMap · OpenFreeMap · İBB", Modifier.align(Alignment.BottomStart).padding(8.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)

        Column(Modifier.statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ms.poi != null) MapChip(ms.poi!!.title, {}, Icons.Filled.Place, selected = true, onClose = { ms.poi = null; ms.poiSelected = null }) else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (ms.fleet) MapChip(stringResource(R.string.all_fleet), { }, Icons.Filled.DirectionsBus, selected = true, onClose = { ms.fleet = false; ms.clear() })
                MapChip(stringResource(R.string.place_search), { ms.searching = true }, Icons.Filled.Search)
                MapChip(tIndex?.let { stringResource(R.string.traffic) + " %$it" } ?: stringResource(R.string.traffic), { ms.traffic = !ms.traffic }, Icons.Filled.Traffic, selected = ms.traffic, pulse = ms.traffic && ms.trafficLoading)
                Spacer(Modifier.weight(1f))
                MapChip("$quota/${Repo.limiter.limit}", {}, Icons.Filled.Speed)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ms.focusLine?.let { l -> MapChip(l, { onOpenLine(l) }, selected = true, onClose = { ms.clear() }) }
                ms.only?.let { d -> MapChip(d, { ms.only = null }, Icons.Filled.FilterAlt, selected = true, onClose = { ms.only = null }) }
                val l = ms.live
                if (ms.focusLine != null || ms.fleet) {
                    val txt = when {
                        l.throttled -> stringResource(R.string.throttled)
                        l.error != null -> l.error
                        l.ageMs >= 0 -> "${ms.vehicles.size} · " + stringResource(R.string.updated_ago, (l.ageMs / 1000).toInt())
                        else -> "…"
                    }
                    MapChip(txt ?: "", {})
                }
                if (tStatus.isNotBlank()) MapChip(tStatus, {})
            }
            }
        }

        if (ms.searching) PlaceSearch(ms, onClose = { ms.searching = false })
        if (showLayers) LayerSheet(ms) { showLayers = false }
        ms.place?.let { pl ->
            val nearest = remember(pl, db) { db?.let { d -> var b = -1; var bd = Double.MAX_VALUE; for (i in 0 until d.size) { val dy = (d.lat[i] - pl.lat) * 111_000; val dx = (d.lon[i] - pl.lon) * 83_000; val q = dy * dy + dx * dx; if (q < bd) { bd = q; b = i } }; if (b >= 0) Triple(d.codes[b], d.names[b], Math.sqrt(bd).toInt()) else null } }
            SectionCard(extraLarge = true, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp, 12.dp, 96.dp, 28.dp).widthIn(max = 420.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        if (pl.sub.isNotBlank()) Text(pl.sub, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    IconAction(Icons.Filled.Close, null, { ms.place = null })
                }
                nearest?.let { (code, name, dist) -> SmallButton(stringResource(R.string.place_nearest_stop, name, dist), { onStop(code) }, Icons.Filled.DirectionsBus, filled = true) }
            }
        }
        val spd = ms.fix?.takeIf { ms.track > 0 && it.speed >= 0f }?.let { (it.speed * 3.6f).let { v -> if (v < 2f) 0 else Math.round(v) } }
        androidx.compose.animation.AnimatedVisibility(spd != null, Modifier.align(Alignment.BottomEnd).padding(end = 76.dp, bottom = 28.dp), enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.8f)) {
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = cs.surface, tonalElevation = 3.dp, shadowElevation = 4.dp, modifier = Modifier.size(58.dp)) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("${spd ?: 0}", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                    Text(stringResource(R.string.unit_kmh), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(12.dp, 12.dp, 12.dp, 28.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        IconAction(Icons.Filled.Close, null, { ms.poiSelected = null })
                    }
                    p.action?.let { a -> SmallButton(stringResource(R.string.details), { onPoiAction(a) }, Icons.Filled.Info, filled = true) }
                }
            } }
            ms.selected?.let { v ->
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
            }
        }
    }
}

/** Full-width search panel: bundled well-known places first, the Photon geocoder for the rest. */
@Composable
private fun PlaceSearch(ms: MapState, onClose: () -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    var q by remember { mutableStateOf("") }
    val local by produceState<List<com.mmetem55.vardimi.data.Places.Place>>(com.mmetem55.vardimi.data.Places.popular(ctx).take(12), q) { value = com.mmetem55.vardimi.data.Places.localAll(ctx, q) }
    val remote by produceState<List<com.mmetem55.vardimi.data.Places.Place>>(emptyList(), q) { value = if (q.trim().length < 3) emptyList() else { delay(450); com.mmetem55.vardimi.data.Places.search(q) } }
    val all = (local + remote.filter { r -> local.none { it.name == r.name } })
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    androidx.activity.compose.BackHandler { onClose() }
    Surface(Modifier.fillMaxSize(), color = cs.surface) {
        Column(Modifier.statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconAction(Icons.Filled.ArrowBack, null, onClose)
                SearchField(q, { q = it }, stringResource(R.string.place_search), Modifier.weight(1f).focusRequester(focus))
            }
            if (q.isBlank()) Hint(stringResource(R.string.place_popular))
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(all.size) { i -> val p = all[i]
                    Row(Modifier.fillMaxWidth().clickable { ms.place = p; ms.searching = false }.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(when (p.kind) { "rail" -> Icons.Filled.Subway; "park" -> Icons.Filled.LocalParking; "garage" -> Icons.Filled.Warehouse; "stop" -> Icons.Filled.DirectionsBus; "ferry" -> Icons.Filled.DirectionsBoat; "minibus" -> Icons.Filled.AirportShuttle; else -> Icons.Filled.Place }, null, tint = cs.tertiary)
                        Column { Text(p.name, style = MaterialTheme.typography.bodyLarge); if (p.sub.isNotBlank()) Text(p.sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                    }
                }
                if (all.isEmpty() && q.trim().length >= 3) item { Hint(stringResource(R.string.place_none)) }
                item { Hint(stringResource(R.string.place_attr)) }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun LayerSheet(ms: MapState, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<Layer?>(null) }; var failed by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.map_layers), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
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
