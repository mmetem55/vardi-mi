package com.mmetem55.vardimi.ui.map

import android.Manifest
import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import org.maplibre.android.geometry.LatLng

/** One position sample with the extras a moving marker needs. [speed] is m/s, [bearing] degrees from north. */
class Fix(val lat: Double, val lon: Double, val speed: Float, val bearing: Float, val hasBearing: Boolean, val acc: Float, val time: Long)

/** Rotation-vector compass, low-pass filtered, corrected to true north. */
object Compass {
    @Suppress("DEPRECATION")
    fun start(ctx: Context, declination: () -> Float, onHeading: (Float) -> Unit): () -> Unit {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return {}
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val rm = FloatArray(9); val rm2 = FloatArray(9); val o = FloatArray(3)
        var sx = 0.0; var sy = 0.0; var last = 0L; var init = false
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val now = e.timestamp / 1_000_000; if (now - last < 66) return; last = now
                SensorManager.getRotationMatrixFromVector(rm, e.values)
                val (ax, ay) = when (wm.defaultDisplay.rotation) { android.view.Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X; android.view.Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y; android.view.Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X; else -> SensorManager.AXIS_X to SensorManager.AXIS_Y }
                SensorManager.remapCoordinateSystem(rm, ax, ay, rm2); SensorManager.getOrientation(rm2, o)
                val a = o[0].toDouble()
                if (!init) { sx = Math.cos(a); sy = Math.sin(a); init = true } else { sx += 0.3 * (Math.cos(a) - sx); sy += 0.3 * (Math.sin(a) - sy) }
                onHeading(((Math.toDegrees(Math.atan2(sy, sx)) + declination() + 360) % 360).toFloat())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        return { sm.unregisterListener(l) }
    }
    fun declination(lat: Double, lon: Double): Float = GeomagneticField(lat.toFloat(), lon.toFloat(), 50f, System.currentTimeMillis()).declination
}

/** Location without a Google dependency. */
object Locator {
    fun allowed(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun last(ctx: Context): LatLng? {
        if (!allowed(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            val l = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            if (best == null || l.time > best.time) best = l
        }
        return best?.let { LatLng(it.latitude, it.longitude) }
    }

    /** Continuous fixes (GPS, with the network provider as a fallback while GPS is silent). Returns the stop function. */
    @SuppressLint("MissingPermission")
    fun updates(ctx: Context, onFix: (Fix) -> Unit): () -> Unit {
        if (!allowed(ctx)) return {}
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var lastGps = 0L
        val ls = LocationListener { l ->
            val now = System.currentTimeMillis()
            if (l.provider == LocationManager.GPS_PROVIDER) lastGps = now
            else if (now - lastGps < 10_000) return@LocationListener // GPS is working: ignore the coarser fix
            onFix(Fix(l.latitude, l.longitude, if (l.hasSpeed()) l.speed else -1f, l.bearing, l.hasBearing(), if (l.hasAccuracy()) l.accuracy else 50f, l.time))
        }
        val started = ArrayList<String>()
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (runCatching { lm.isProviderEnabled(p) }.getOrDefault(false)) runCatching { lm.requestLocationUpdates(p, 1000L, 0f, ls, Looper.getMainLooper()); started += p }.let {}
        }
        return { runCatching { lm.removeUpdates(ls) }.let {} }
    }
    @SuppressLint("MissingPermission")
    suspend fun fresh(ctx: Context, timeoutMs: Long = 7000): LatLng? {
        if (!allowed(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val cleanups = ArrayList<() -> Unit>()
                fun done(l: Location?) { if (cont.isActive && l != null) { cleanups.forEach { runCatching { it() }.let {}.let {} }; cont.resume(LatLng(l.latitude, l.longitude)) } }
                for (p in providers) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val sig = CancellationSignal(); cleanups += { sig.cancel() }
                        lm.getCurrentLocation(p, sig, ctx.mainExecutor) { l -> done(l) }
                    } else {
                        val ls = LocationListener { l -> done(l) }; cleanups += { lm.removeUpdates(ls) }
                        @Suppress("DEPRECATION") lm.requestSingleUpdate(p, ls, Looper.getMainLooper())
                    }
                }
                cont.invokeOnCancellation { cleanups.forEach { runCatching { it() } } }
            }
        }
    }
}

/** Current position as state: cached fix first, then a fresh one; asks for the permission once. */
@Composable
fun rememberLocation(ms: MapState): State<Pair<Double, Double>?> {
    val ctx = LocalContext.current
    val st = remember { mutableStateOf((ms.user ?: Locator.last(ctx))?.let { it.latitude to it.longitude }) }
    var tick by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    LaunchedEffect(Unit) { if (!Locator.allowed(ctx)) launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(tick) {
        if (!Locator.allowed(ctx)) return@LaunchedEffect
        Locator.last(ctx)?.let { st.value = it.latitude to it.longitude }
        Locator.fresh(ctx)?.let { st.value = it.latitude to it.longitude; ms.user = it }
    }
    return st
}
