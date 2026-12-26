package com.mmetem55.vardimi.ui.screens

import android.os.Build
import android.os.Debug
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.Native
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.PlaceIndex
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Traffic
import com.mmetem55.vardimi.data.WayGraph
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SmallButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BenchResult(
    val nearestMs: Double,
    val nearestHits: Int,
    val inBoxMs: Double,
    val inBoxHits: Int,
    val placeMs: Double,
    val placeHits: Int,
    val geoJsonMs: Double,
    val geoJsonKb: Int,
    val trafficMs: Double?,
    val trafficKb: Int,
    val wayRouteMs: Double,
    val wayRoutePts: Int,
    val liveParseMs: Double,
)

private data class MemSnap(
    val jvmUsedMb: Float,
    val jvmMaxMb: Float,
    val nativeMb: Float,
)

private fun readMem(): MemSnap {
    val rt = Runtime.getRuntime()
    val used = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
    val max = rt.maxMemory() / (1024f * 1024f)
    val native = Debug.getNativeHeapAllocatedSize() / (1024f * 1024f)
    return MemSnap(used, max.coerceAtLeast(1f), native)
}

/** Diagnostic screen mirroring LogsScreen: live memory usage, Rust core info, and one-tap local benchmarks. */
@Composable
fun PerfScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val db by Repo.stops.collectAsState()
    var mem by remember { mutableStateOf(readMem()) }
    var bench by remember { mutableStateOf<BenchResult?>(null) }
    var running by remember { mutableStateOf(false) }
    val abi = remember { Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" } }

    fun runBench() {
        if (running) return
        running = true
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                // Warm-up call
                val n0 = Native.nearest(41.0082, 28.9784, 10)
                val t0 = System.nanoTime()
                var lastN = n0
                repeat(100) { lastN = Native.nearest(41.0082 + (it % 7) * 0.002, 28.9784 + (it % 5) * 0.002, 10) }
                val nearestMs = (System.nanoTime() - t0) / 1e6 / 100.0

                val t1 = System.nanoTime()
                var lastB = IntArray(0)
                repeat(20) { lastB = Native.inBox(40.98, 28.92, 41.05, 29.04, 500) }
                val inBoxMs = (System.nanoTime() - t1) / 1e6 / 20.0

                val t2 = System.nanoTime()
                val places = PlaceIndex.search(ctx, "taksim", limit = 20)
                val placeMs = (System.nanoTime() - t2) / 1e6

                val d = db
                val t3 = System.nanoTime()
                val geoJsonKb = if (d != null) Native.stopsGeoJson(d.lat, d.lon, d.codes).length / 1024 else 0
                val geoJsonMs = (System.nanoTime() - t3) / 1e6

                val (trafficMs, trafficKb) = if (Traffic.hasData() && Traffic.ready) {
                    val t4 = System.nanoTime()
                    val tgj = Traffic.benchGeoJson(40.98, 28.92, 41.05, 29.04, 12.5)
                    ((System.nanoTime() - t4) / 1e6) to (tgj.length / 1024)
                } else {
                    null to 0
                }

                val t5 = System.nanoTime()
                val wr = WayGraph.route(ctx, WayGraph.ROADS, 41.0369 to 28.9851, 41.0256 to 28.9744)
                val wayRouteMs = (System.nanoTime() - t5) / 1e6

                // Synthetic 100-bus payload benchmark (zero network)
                val sampleBus = buildString {
                    append('[')
                    repeat(100) { i ->
                        if (i > 0) append(',')
                        append("{\"kapino\":\"B$i\",\"enlem\":\"41.0${i % 10}82\",\"boylam\":\"28.9${i % 10}84\",\"son_konum_saati\":\"2026-12-19 01:40:00\",\"hatkodu\":\"142B\",\"yon\":\"G\",\"yakindurakkodu\":\"123456\"}")
                    }
                    append(']')
                }
                val t6 = System.nanoTime()
                Native.parseVehicles(sampleBus, "142B", System.currentTimeMillis())
                val liveParseMs = (System.nanoTime() - t6) / 1e6

                BenchResult(
                    nearestMs, lastN.size,
                    inBoxMs, lastB.size,
                    placeMs, places.size,
                    geoJsonMs, geoJsonKb,
                    trafficMs, trafficKb,
                    wayRouteMs, wr?.size ?: 0,
                    liveParseMs,
                )
            }
            bench = res
            mem = readMem()
            running = false
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(
            stringResource(R.string.perf_title),
            stringResource(R.string.perf_sub),
            Modifier.padding(top = 8.dp),
            onBack,
            trailing = {
                IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), { mem = readMem() })
            },
        )
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionCard(stringResource(R.string.perf_core_title)) {
                    PerfRow(stringResource(R.string.perf_engine), "Rust (libvardi.so)")
                    PerfRow(stringResource(R.string.perf_abi), abi)
                    PerfRow(stringResource(R.string.perf_stops), "${db?.size ?: 0}")
                    PerfRow(stringResource(R.string.perf_page_size), "16 KB (max-page-size)")
                }
            }
            item {
                SectionCard(stringResource(R.string.perf_mem_title)) {
                    val ratio = (mem.jvmUsedMb / mem.jvmMaxMb).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                    PerfRow("JVM Heap", String.format("%.1f / %.0f MB", mem.jvmUsedMb, mem.jvmMaxMb))
                    PerfRow("Native Heap", String.format("%.1f MB", mem.nativeMb))
                }
            }
            item {
                SectionCard(stringResource(R.string.perf_bench_title)) {
                    Hint(stringResource(R.string.perf_bench_hint))
                    val b = bench
                    if (b != null) {
                        PerfRow("Native.nearest (×100)", String.format("%.3f ms · %d", b.nearestMs, b.nearestHits))
                        PerfRow("Native.inBox (×20)", String.format("%.3f ms · %d", b.inBoxMs, b.inBoxHits))
                        PerfRow("PlaceIndex (\"taksim\")", String.format("%.2f ms · %d", b.placeMs, b.placeHits))
                        PerfRow("Rust stopsGeoJson", String.format("%.1f ms · %d KB", b.geoJsonMs, b.geoJsonKb))
                        PerfRow("Rust trafficGeoJson", b.trafficMs?.let { String.format("%.1f ms · %d KB", it, b.trafficKb) } ?: "Veri yok")
                        PerfRow("Rust wayRoute (A*)", String.format("%.2f ms · %d nokta", b.wayRouteMs, b.wayRoutePts))
                        PerfRow("Rust parseVehicles (×100)", String.format("%.2f ms", b.liveParseMs))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallButton(
                            stringResource(if (running) R.string.perf_bench_running else R.string.perf_bench_run),
                            { if (!running) runBench() },
                            Icons.Filled.Speed,
                            filled = true,
                        )
                        if (running) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.perf_opt_title)) {
                    Hint("• FxHashMap + RwLock (Rust geo & RAPTOR)")
                    Hint("• LTO fat + opt-level=3 + panic=abort + strip")
                    Hint("• Rust wayRoute (yerel zigzag çözücü + A*)")
                    Hint("• Rust trafficGeoJson (JVM kopyasız + O(N) seçim)")
                    Hint("• PlaceIndex ön-katlanmış ASCII bayt arama")
                    Hint("• Rust parseVehicles + SOAP çıkarıcı (eski iz temizliği)")
                    Hint("• Rust resident shapes.bin (6.1 MB JVM'den kaldırıldı)")
                    Hint("• PlaceIndex UTF-8 ByteArray (~%50 daha az heap)")
                    Hint("• Rust stopsGeoJson + decodeShapeAt (LRU 48)")
                    Hint("• DisposableEffect kamera dinleyici temizliği")
                }
            }
        }
    }
}

@Composable
private fun PerfRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurface)
    }
}
