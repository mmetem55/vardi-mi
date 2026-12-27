package com.mmetem55.vardimi.ui

import androidx.compose.ui.draw.drawWithContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import com.mmetem55.vardimi.ui.components.LocalHazeState
import com.mmetem55.vardimi.ui.components.LocalNavBarHeight
import com.mmetem55.vardimi.ui.components.glassSurface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.City
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.map.MapScreen
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.PoiSet
import com.mmetem55.vardimi.ui.screens.AboutScreen
import com.mmetem55.vardimi.ui.screens.CityLayersScreen
import com.mmetem55.vardimi.ui.screens.CityScreen
import com.mmetem55.vardimi.ui.screens.ConsentScreen
import com.mmetem55.vardimi.ui.screens.FavoritesScreen
import com.mmetem55.vardimi.ui.screens.GarageScreen
import com.mmetem55.vardimi.ui.screens.HomeScreen
import com.mmetem55.vardimi.ui.screens.Legal
import com.mmetem55.vardimi.ui.screens.LineScreen
import com.mmetem55.vardimi.ui.screens.LinesScreen
import com.mmetem55.vardimi.ui.screens.LogsScreen
import com.mmetem55.vardimi.ui.screens.ApiStatusScreen
import com.mmetem55.vardimi.ui.screens.PerfScreen
import com.mmetem55.vardimi.ui.screens.WrappedScreen
import com.mmetem55.vardimi.ui.screens.MetrobusScreen
import com.mmetem55.vardimi.ui.screens.MoreScreen
import com.mmetem55.vardimi.ui.screens.NewsScreen
import com.mmetem55.vardimi.ui.screens.ParkScreen
import com.mmetem55.vardimi.ui.screens.PlanScreen
import com.mmetem55.vardimi.ui.screens.RailLineScreen
import com.mmetem55.vardimi.ui.screens.RailScreen
import com.mmetem55.vardimi.ui.screens.RailStationScreen
import com.mmetem55.vardimi.ui.screens.SettingsScreen
import com.mmetem55.vardimi.ui.screens.StopScreen
import com.mmetem55.vardimi.ui.screens.StopsScreen
import com.mmetem55.vardimi.ui.screens.TransitLineScreen
import com.mmetem55.vardimi.ui.screens.TransitScreen
import com.mmetem55.vardimi.ui.screens.TransitStopScreen

sealed interface Page {
    data class Line(val code: String, val stop: Int? = null) : Page
    data class Stop(val code: Int, val only: Set<String>? = null) : Page
    data object Lines : Page
    data object Stops : Page
    data object Plan : Page
    data object Settings : Page
    data object Logs : Page
    data object Perf : Page
    data object ApiStatus : Page
    data object Wrapped : Page
    data object About : Page
    data object City : Page
    data object CityLayers : Page
    data class TransitHome(val mode: String) : Page
    data class TransitLine(val id: String) : Page
    data class TransitStop(val id: String) : Page
    data object Rail : Page
    data class RailLine(val id: Int) : Page
    data object Park : Page
    data object Garage : Page
    data object Metrobus : Page
    data class RailStation(val id: Int) : Page
}

private const val HOME = 0
private const val MAP = 1
private const val FAV = 2
private const val NEWS = 3
private const val MORE = 4

@Composable
fun App() {
    val accepted by Legal.accepted.collectAsState()
    val glass by com.mmetem55.vardimi.data.UiPrefs.glass.collectAsState()
    val hazeState = rememberHazeState()
    if (!accepted) {
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            LocalHazeState provides if (glass) hazeState else null,
        ) {
            ConsentScreen { Legal.accept() }
        }
        return
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val ms = remember { MapState() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var plan by remember { mutableStateOf(com.mmetem55.vardimi.ui.screens.PlanState()) }
    val stack = remember { mutableStateListOf<Page>() }
    var lastDepth by remember { mutableIntStateOf(0) }
    // where the map was opened from, so Back returns to that page instead of jumping to the home tab
    var cameFrom by remember { mutableStateOf<Pair<Int, List<Page>>?>(null) }
    // the map shows a view another page asked for (a line, places, traffic): the Map tab itself starts from a clean map again
    var borrowedMap by remember { mutableStateOf(false) }
    BackHandler(stack.isNotEmpty() || tab != HOME) {
        val from = cameFrom
        when {
            stack.isNotEmpty() -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
            tab == MAP && from != null -> { cameFrom = null; tab = from.first; stack.addAll(from.second) }
            else -> tab = HOME
        }
    }

    fun toMap() { if (!(tab == MAP && stack.isEmpty())) cameFrom = tab to stack.toList(); stack.clear(); tab = MAP; borrowedMap = true }
    fun poi(set: PoiSet) { ms.showPoi(set); toMap() }
    // from a found place straight to the journey from where the user is
    fun routeTo(p: com.mmetem55.vardimi.data.Places.Place) {
        com.mmetem55.vardimi.data.TripHistory.addPlace(ctx, com.mmetem55.vardimi.data.TripHistory.Spot(p.name, p.lat, p.lon))
        plan = com.mmetem55.vardimi.ui.screens.PlanState().apply { to.value = com.mmetem55.vardimi.ui.screens.Place(p.name, p.lat, p.lon); useMyLocation = true }
        stack.add(Page.Plan)
    }
    fun mapAt(lat: Double, lon: Double) { ms.reset(); ms.center = org.maplibre.android.geometry.LatLng(lat, lon); toMap() }
    val pending by com.mmetem55.vardimi.system.Nav.openLine.collectAsState()
    LaunchedEffect(pending) { pending?.let { stack.add(Page.Line(it)); com.mmetem55.vardimi.system.Nav.openLine.value = null } }
    val pendingWrapped by com.mmetem55.vardimi.system.Nav.openWrapped.collectAsState()
    LaunchedEffect(pendingWrapped) { if (pendingWrapped) { stack.add(Page.Wrapped); com.mmetem55.vardimi.system.Nav.openWrapped.value = false } }
    val lockEnabled by com.mmetem55.vardimi.data.UiPrefs.lockEnabled.collectAsState()
    val lockLocked by com.mmetem55.vardimi.system.LockScreen.locked.collectAsState()
    val lockPreview by com.mmetem55.vardimi.system.LockScreen.preview.collectAsState()
    val lockInfo by com.mmetem55.vardimi.system.LockScreen.current.collectAsState()
    val lockLastLine by com.mmetem55.vardimi.system.LockScreen.lastLine.collectAsState()
    val lockLastStop by com.mmetem55.vardimi.system.LockScreen.lastStop.collectAsState()
    val topPageForLock = stack.lastOrNull()
    LaunchedEffect(tab, topPageForLock, lockEnabled, lockLocked, lockPreview) {
        val next = when {
            topPageForLock is Page.Line -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.LINE, "Hat ${topPageForLock.code}", lineCode = topPageForLock.code)
            topPageForLock is Page.Stop -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.STOP, "Durak #${topPageForLock.code}", stopCode = topPageForLock.code)
            topPageForLock is Page.Plan -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.PLAN, "Nasıl Giderim?")
            topPageForLock is Page.Lines -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.LINES, "Hatlar")
            topPageForLock is Page.Stops -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.STOPS, "Duraklar")
            topPageForLock is Page.Metrobus -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.METROBUS, "Metrobüs")
            topPageForLock is Page.Rail || topPageForLock is Page.RailLine || topPageForLock is Page.RailStation -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.RAIL, "Raylı sistemler")
            topPageForLock is Page.City -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.CITY, "Şehir verileri")
            topPageForLock is Page.Park || topPageForLock is Page.Garage -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.PARK, "Otopark")
            topPageForLock == null && tab == HOME -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.HOME, "Ana sayfa")
            topPageForLock == null && tab == MAP -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.MAP, "Canlı harita")
            topPageForLock == null && tab == FAV -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.FAVORITES, "Favoriler")
            topPageForLock == null && tab == NEWS -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.NEWS, "Duyurular")
            else -> com.mmetem55.vardimi.system.LockScreen.ContextInfo(com.mmetem55.vardimi.system.LockScreen.Surface.NONE, "")
        }
        com.mmetem55.vardimi.system.LockScreen.updateContext(next.surface, next.label, next.lineCode, next.stopCode)
        (ctx as? android.app.Activity)?.let { com.mmetem55.vardimi.system.LockScreen.apply(it) }
    }
    val showLockHud = lockPreview || (lockLocked && com.mmetem55.vardimi.system.LockScreen.isEligible(lockInfo))
    val navShape = RoundedCornerShape(28.dp)
    val sysNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val navBarReserve = if (showLockHud) sysNavBottom else (if (glass) 96.dp else 80.dp) + sysNavBottom
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        LocalHazeState provides if (glass) hazeState else null,
        LocalNavBarHeight provides navBarReserve,
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (glass) Modifier.hazeSource(hazeState) else Modifier)
            ) {
            // the map stays composed (keeps position and tiles) and the other screens sit on top of it
            MapScreen(ms, visible = tab == MAP && stack.isEmpty(), onOpenStop = { stack.add(Page.Stop(it)) }, onOpenLine = { stack.add(Page.Line(it)) }, onRoute = ::routeTo,
                onPoiAction = { a -> when {
                    a.startsWith("rail:") -> a.removePrefix("rail:").toIntOrNull()?.let { stack.add(Page.RailStation(it)) }
                    a.startsWith("mstop:") -> a.removePrefix("mstop:").toIntOrNull()?.let { stack.add(Page.Stop(it, Repo.metrobusLines().toSet())) }
                    a.startsWith("stop:") -> a.removePrefix("stop:").toIntOrNull()?.let { stack.add(Page.Stop(it)) }
                    a.startsWith("tstop:") -> stack.add(Page.TransitStop(a.removePrefix("tstop:")))
                } })
            val top = stack.lastOrNull()
            val push = stack.size > lastDepth; SideEffect { lastDepth = stack.size }
            if (top != null || tab != MAP) Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                androidx.compose.animation.AnimatedContent(Pair(top, tab), transitionSpec = {
                    val dir = if (push) 1 else -1
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, 60)) + androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(260)) { it / 12 * dir }).togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
                }, label = "page") { (top, tabNow) ->
                when (top) {
                    is Page.Line -> LineScreen(top.code, top.stop, onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, onOpenStop = { stack.add(Page.Stop(it)) },
                        onShowMap = { dir, door, v -> ms.showLine(top.code, dir, door, v); toMap() }, onSwitch = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex); stack.add(Page.Line(it, top.stop)) })
                    is Page.Stop -> StopScreen(top.code, top.only, onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, onOpenLine = { stack.add(Page.Line(it, top.code)) }, onOpenStop = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex); stack.add(Page.Stop(it, top.only)) }, onShowMap = { db, i ->
                        val stopName = com.mmetem55.vardimi.data.Tr.nice(db.names[i])
                        val stopSub = listOf(db.ilce[i], db.yon[i]).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
                        val stopColor = if (top.only != null) 0xFFE53935.toInt() else 0xFF2563EB.toInt()
                        val p = com.mmetem55.vardimi.ui.map.Poi(
                            "s${db.codes[i]}",
                            db.lat[i],
                            db.lon[i],
                            stopName,
                            stopSub,
                            stopColor,
                            "stop:${db.codes[i]}",
                            kind = "stop",
                        )
                        ms.showPoi(PoiSet(stopName, listOf(p), focus = p.id))
                        toMap()
                    })
                    Page.Lines -> LinesScreen(onOpen = { stack.add(Page.Line(it)) }, onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) })
                    Page.Stops -> StopsScreen(ms, onOpen = { stack.add(Page.Stop(it)) }, onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) })
                    Page.Plan -> PlanScreen(ms, plan, onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, onOpenLine = { c, s -> stack.add(Page.Line(c, s)) }, onOpenTransit = { stack.add(Page.TransitLine(it)) }, onOpenRail = { stack.add(Page.RailLine(it)) }, onPoi = ::poi)
                    Page.Settings -> SettingsScreen(onBack = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, onLogs = { stack.add(Page.Logs) }, onPerf = { stack.add(Page.Perf) }, onApiStatus = { stack.add(Page.ApiStatus) }, onAbout = { stack.add(Page.About) })
                    Page.Logs -> LogsScreen { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                    Page.Perf -> PerfScreen { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                    Page.ApiStatus -> ApiStatusScreen { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                    Page.Wrapped -> WrappedScreen { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                    Page.About -> AboutScreen { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
                    Page.City -> CityScreen(ms, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi)
                    Page.CityLayers -> CityLayersScreen(ms, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi, { p -> routeTo(com.mmetem55.vardimi.data.Places.Place(p.title, p.lat, p.lon, p.sub ?: "", p.kind)) })
                    is Page.TransitHome -> TransitScreen(ms, top.mode, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, { stack.add(Page.TransitLine(it)) }, { stack.add(Page.TransitStop(it)) })
                    is Page.TransitLine -> TransitLineScreen(ms, top.id, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, { stack.add(Page.TransitStop(it)) }, ::poi)
                    is Page.TransitStop -> TransitStopScreen(top.id, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, { stack.add(Page.TransitLine(it)) }, ::poi)
                    Page.Rail -> RailScreen({ if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, { stack.add(Page.RailLine(it)) }, { stack.add(Page.TransitLine(it)) })
                    is Page.RailLine -> RailLineScreen(top.id, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi, { stack.add(Page.RailStation(it)) }, ms)
                    is Page.RailStation -> RailStationScreen(top.id, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi)
                    Page.Park -> ParkScreen(ms, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi)
                    Page.Garage -> GarageScreen(ms, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, ::poi)
                    Page.Metrobus -> MetrobusScreen(ms, { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, { c -> stack.add(Page.Stop(c, Repo.metrobusLines().toSet())) }, { ms.showLine("34G"); toMap() }, ::poi)
                    null -> when (tabNow) {
                        HOME -> HomeScreen(ms, onRoute = ::routeTo, onPlace = { ms.reset(); ms.place = it; toMap() }, onLine = { stack.add(Page.Line(it)) }, onStop = { stack.add(Page.Stop(it)) }, onPlan = { plan = com.mmetem55.vardimi.ui.screens.PlanState(); stack.add(Page.Plan) },
                            onLines = { stack.add(Page.Lines) }, onStops = { stack.add(Page.Stops) }, onTraffic = { ms.reset(); ms.traffic = true; toMap() }, onNews = { tab = NEWS },
                            onMetrobus = { stack.add(Page.Metrobus) }, onRail = { stack.add(Page.Rail) }, onMinibus = { stack.add(Page.TransitHome("b")) }, onFerry = { stack.add(Page.TransitHome("f")) }, onPark = { stack.add(Page.Park) }, onCity = { stack.add(Page.City) }, onPoi = ::poi, onRailLine = { stack.add(Page.RailLine(it)) }, onRailStation = { stack.add(Page.RailStation(it)) }, onTransitLine = { stack.add(Page.TransitLine(it)) }, onTransitStop = { stack.add(Page.TransitStop(it)) })
                        FAV -> FavoritesScreen(onLine = { stack.add(Page.Line(it)) }, onStop = { stack.add(Page.Stop(it)) }, onRailLine = { stack.add(Page.RailLine(it)) }, onRailStation = { stack.add(Page.RailStation(it)) }, onMinibusLine = { stack.add(Page.TransitLine(it)) }, onMinibusStop = { stack.add(Page.TransitStop(it)) })
                        NEWS -> NewsScreen(onOpen = { stack.add(Page.Line(it)) })
                        MORE -> MoreScreen({ ms.reset(); ms.fleet = true; ms.fetchTick++; toMap() }, { stack.add(Page.TransitHome("b")) }, { stack.add(Page.TransitHome("f")) }, { stack.add(Page.City) }, { stack.add(Page.CityLayers) }, { stack.add(Page.Rail) }, { stack.add(Page.Park) }, { stack.add(Page.Metrobus) }, { stack.add(Page.Garage) }, { stack.add(Page.Wrapped) }, { stack.add(Page.Settings) })
                    }
                }
                }
            }
            }
            val navModifier = if (glass) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .glassSurface(navShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, blurDp = 28.dp, tintAlpha = 0.44f)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .drawWithContent {
                        drawContent()
                        drawLine(
                            Color.Gray.copy(alpha = 0.25f),
                            androidx.compose.ui.geometry.Offset(0f, 0f),
                            androidx.compose.ui.geometry.Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
            }
            if (!showLockHud) {
            NavigationBar(
                containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                windowInsets = if (glass) WindowInsets(0, 0, 0, 0) else NavigationBarDefaults.windowInsets,
                modifier = navModifier,
            ) {
                listOf(
                    Triple(R.string.tab_home, Icons.Filled.Home, HOME),
                    Triple(R.string.tab_map, Icons.Filled.Map, MAP),
                    Triple(R.string.favorites, Icons.Filled.Star, FAV),
                    Triple(R.string.tab_news, Icons.Filled.Campaign, NEWS),
                    Triple(R.string.tab_more, Icons.Filled.Apps, MORE),
                ).forEach { (label, icon, i) ->
                    NavigationBarItem(
                        selected = tab == i && stack.isEmpty(),
                        onClick = {
                            if (i == MAP && borrowedMap && !(tab == MAP && stack.isEmpty())) {
                                ms.reset()
                                borrowedMap = false
                            }
                            tab = i
                            stack.clear()
                            cameFrom = null
                        },
                        icon = { Icon(icon, null) },
                        label = { Text(stringResource(label), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = if (glass) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.secondaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
            }
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                com.mmetem55.vardimi.ui.screens.LockScreenHud(
                    visible = showLockHud,
                    info = lockInfo,
                    lastLine = lockLastLine,
                    lastStop = lockLastStop,
                    isPreview = lockPreview && !lockLocked,
                    onHome = { stack.clear(); tab = HOME },
                    onMap = { stack.clear(); tab = MAP },
                    onLine = { code -> stack.clear(); stack.add(Page.Line(code)) },
                    onStop = { code -> stack.clear(); stack.add(Page.Stop(code)) },
                    onPlan = { stack.clear(); stack.add(Page.Plan) },
                    onFavorites = { stack.clear(); tab = FAV },
                    onNews = { stack.clear(); tab = NEWS },
                    onLines = { stack.clear(); stack.add(Page.Lines) },
                    onStops = { stack.clear(); stack.add(Page.Stops) },
                    onMetrobus = { stack.clear(); stack.add(Page.Metrobus) },
                    onRail = { stack.clear(); stack.add(Page.Rail) },
                    onCity = { stack.clear(); stack.add(Page.City) },
                    onPark = { stack.clear(); stack.add(Page.Park) },
                    onUnlock = {
                        if (lockPreview && !lockLocked) {
                            com.mmetem55.vardimi.system.LockScreen.preview.value = false
                        } else {
                            (ctx as? android.app.Activity)?.let { com.mmetem55.vardimi.system.LockScreen.requestUnlock(it) }
                        }
                    },
                )
            }
        }
    }
}