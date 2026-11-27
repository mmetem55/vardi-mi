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
import org.maplibre.android.geometry.LatLng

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

    @SuppressLint("MissingPermission")
    suspend fun fresh(ctx: Context, timeoutMs: Long = 7000): LatLng? {
        if (!allowed(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val cleanups = ArrayList<() -> Unit>()
                fun done(l: Location?) { if (cont.isActive && l != null) { cleanups.forEach { runCatching { it() } }; cont.resume(LatLng(l.latitude, l.longitude)) } }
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
