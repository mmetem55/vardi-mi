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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.WindowManager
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

/**
 * Android 7–17 (API 24–37) resilient compass with automatic hardware fallback chain:
 *  1. TYPE_ROTATION_VECTOR (9-axis fused: accel + mag + gyro)
 *  2. TYPE_GEOMAGNETIC_ROTATION_VECTOR (6-axis fused: accel + mag, no gyro)
 *  3. TYPE_ACCELEROMETER + TYPE_MAGNETIC_FIELD (classic raw fusion via getRotationMatrix)
 *
 * Includes a 1.2s watchdog for devices like Meizu Note 8 (Flyme / Android 8.1) whose
 * virtual rotation-vector HAL registers cleanly yet emits no valid events.
 */
object Compass {
    private const val MODE_ROTATION = 0
    private const val MODE_GEOMAG = 1
    private const val MODE_ACCEL_MAG = 2

    fun start(ctx: Context, declination: () -> Float, onHeading: (Float) -> Unit): () -> Unit {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return {}
        val handler = Handler(Looper.getMainLooper())
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

        val rm = FloatArray(9)
        val rm2 = FloatArray(9)
        val orientation = FloatArray(3)
        val rv4 = FloatArray(4)

        val accel = FloatArray(3)
        val mag = FloatArray(3)
        var hasAccel = false
        var hasMag = false

        var sx = 0.0
        var sy = 0.0
        var initHeading = false
        var lastEmitMs = 0L
        var stopped = false
        var mode = -1
        var gotValidEvent = false

        fun displayRotation(): Int {
            return if (Build.VERSION.SDK_INT >= 30) {
                runCatching { ctx.display?.rotation }.getOrNull() ?: Surface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                runCatching { wm?.defaultDisplay?.rotation }.getOrNull() ?: Surface.ROTATION_0
            }
        }

        fun emitFromMatrix(matrix: FloatArray) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmitMs < 20L) return
            val (ax, ay) = when (displayRotation()) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            if (!SensorManager.remapCoordinateSystem(matrix, ax, ay, rm2)) return
            SensorManager.getOrientation(rm2, orientation)
            val rad = orientation[0].toDouble()
            if (!rad.isFinite()) return

            lastEmitMs = now
            gotValidEvent = true
            val c = Math.cos(rad)
            val s = Math.sin(rad)
            if (!initHeading) {
                sx = c
                sy = s
                initHeading = true
            } else {
                sx += 0.22 * (c - sx)
                sy += 0.22 * (s - sy)
            }
            val decl = runCatching { declination() }.getOrDefault(0f)
            val deg = ((Math.toDegrees(Math.atan2(sy, sx)) + decl + 360.0) % 360.0).toFloat()
            if (deg.isFinite()) onHeading(deg)
        }

        var listener: SensorEventListener? = null
        var watchdog: Runnable? = null

        fun unregisterCurrent() {
            watchdog?.let { handler.removeCallbacks(it) }
            watchdog = null
            listener?.let { runCatching { sm.unregisterListener(it) }.let {} }
            listener = null
        }

        fun activate(nextMode: Int) {
            if (stopped || nextMode > MODE_ACCEL_MAG) return
            unregisterCurrent()
            mode = nextMode
            gotValidEvent = false

            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    if (stopped) return
                    when (e.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                            val vals = e.values
                            if (vals.size < 3) return
                            if (vals[0] == 0f && vals[1] == 0f && vals[2] == 0f) return
                            if (vals.size > 4) {
                                System.arraycopy(vals, 0, rv4, 0, 4)
                                runCatching { SensorManager.getRotationMatrixFromVector(rm, rv4) }.getOrNull() ?: return
                            } else {
                                runCatching { SensorManager.getRotationMatrixFromVector(rm, vals) }.getOrNull() ?: return
                            }
                            emitFromMatrix(rm)
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            if (e.values.size < 3) return
                            if (!hasAccel) {
                                accel[0] = e.values[0]; accel[1] = e.values[1]; accel[2] = e.values[2]
                                hasAccel = true
                            } else {
                                val alpha = 0.25f
                                accel[0] += alpha * (e.values[0] - accel[0])
                                accel[1] += alpha * (e.values[1] - accel[1])
                                accel[2] += alpha * (e.values[2] - accel[2])
                            }
                            if (hasMag && SensorManager.getRotationMatrix(rm, null, accel, mag)) {
                                emitFromMatrix(rm)
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            if (e.values.size < 3) return
                            if (!hasMag) {
                                mag[0] = e.values[0]; mag[1] = e.values[1]; mag[2] = e.values[2]
                                hasMag = true
                            } else {
                                val alpha = 0.25f
                                mag[0] += alpha * (e.values[0] - mag[0])
                                mag[1] += alpha * (e.values[1] - mag[1])
                                mag[2] += alpha * (e.values[2] - mag[2])
                            }
                            if (hasAccel && SensorManager.getRotationMatrix(rm, null, accel, mag)) {
                                emitFromMatrix(rm)
                            }
                        }
                    }
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            listener = l

            val registered = when (nextMode) {
                MODE_ROTATION -> {
                    val s = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                    s != null && sm.registerListener(l, s, SensorManager.SENSOR_DELAY_GAME, handler)
                }
                MODE_GEOMAG -> {
                    val s = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
                    s != null && sm.registerListener(l, s, SensorManager.SENSOR_DELAY_GAME, handler)
                }
                else -> {
                    val a = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                    val m = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
                    if (a != null && m != null) {
                        val ra = sm.registerListener(l, a, SensorManager.SENSOR_DELAY_GAME, handler)
                        val rmOk = sm.registerListener(l, m, SensorManager.SENSOR_DELAY_GAME, handler)
                        ra && rmOk
                    } else {
                        false
                    }
                }
            }

            if (!registered) {
                activate(nextMode + 1)
                return
            }

            // Watchdog: if a virtual rotation sensor silently emits no valid readings, drop down automatically.
            if (nextMode < MODE_ACCEL_MAG) {
                val r = Runnable {
                    if (!stopped && !gotValidEvent && mode == nextMode) {
                        activate(nextMode + 1)
                    }
                }
                watchdog = r
                handler.postDelayed(r, 1200L)
            }
        }

        activate(MODE_ROTATION)

        return {
            stopped = true
            unregisterCurrent()
        }
    }

    fun declination(lat: Double, lon: Double): Float =
        runCatching { GeomagneticField(lat.toFloat(), lon.toFloat(), 50f, System.currentTimeMillis()).declination }.getOrDefault(0f)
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
                fun done(l: Location?) { if (cont.isActive && l != null) { cleanups.forEach { runCatching { it() }.let {} }; cont.resume(LatLng(l.latitude, l.longitude)) } }
                for (p in providers) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val sig = CancellationSignal(); cleanups += { sig.cancel() }
                        lm.getCurrentLocation(p, sig, ctx.mainExecutor) { l -> done(l) }
                    } else {
                        val ls = LocationListener { l -> done(l) }; cleanups += { lm.removeUpdates(ls) }
                        @Suppress("DEPRECATION") lm.requestSingleUpdate(p, ls, Looper.getMainLooper())
                    }
                }
                cont.invokeOnCancellation { cleanups.forEach { runCatching { it() }.let {} } }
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
