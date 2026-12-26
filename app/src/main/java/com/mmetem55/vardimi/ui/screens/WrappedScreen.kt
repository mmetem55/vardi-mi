package com.mmetem55.vardimi.ui.screens
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.ui.res.stringResource
import com.mmetem55.vardimi.R

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.compose.rememberKonfettiState
import nl.dionsegijn.konfetti.compose.rememberReduceMotion
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.emitter.Emitter
import java.util.concurrent.TimeUnit
import com.mmetem55.vardimi.data.UsageTracker
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard

private val DAY_LABELS = arrayOf("Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz")

private data class ModeMeta(val key: String, val label: String, val color: Color, val icon: ImageVector)

private fun modeMeta(key: String, primary: Color): ModeMeta = when (key) {
    "bus" -> ModeMeta(key, "İETT Otobüs", primary, Icons.Filled.DirectionsBus)
    "metrobus" -> ModeMeta(key, "Metrobüs", Color(0xFFE53935), Icons.Filled.Train)
    "rail" -> ModeMeta(key, "Raylı Sistem", Color(0xFF3D6FE0), Icons.Filled.Subway)
    "minibus" -> ModeMeta(key, "Minibüs", Color(0xFFB26A00), Icons.Filled.AirportShuttle)
    "ferry" -> ModeMeta(key, "Deniz / Vapur", Color(0xFF00838F), Icons.Filled.DirectionsBoat)
    "stop" -> ModeMeta(key, "Durak", Color(0xFF607D8B), Icons.Filled.Place)
    else -> ModeMeta(key, key, primary, Icons.Filled.Commute)
}

@Composable
fun WrappedScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val enabled by UsageTracker.enabled.collectAsState()
    var version by remember { mutableIntStateOf(0) }
    var yearly by rememberSaveable { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }

    val years = remember(version) { UsageTracker.availableYears() }
    val months = remember(version) { UsageTracker.availableMonths() }

    var selYear by rememberSaveable { mutableIntStateOf(years.firstOrNull() ?: 2026) }
    var selMonthIdx by rememberSaveable { mutableIntStateOf(0) }

    if (selYear !in years && years.isNotEmpty()) selYear = years.first()
    val safeMonthIdx = selMonthIdx.coerceIn(0, (months.size - 1).coerceAtLeast(0))

    val summary = remember(yearly, selYear, safeMonthIdx, version) {
        if (yearly) {
            UsageTracker.summaryYear(selYear)
        } else {
            val m = months.getOrNull(safeMonthIdx)
            if (m != null) UsageTracker.summaryMonth(m.year, m.month)
            else UsageTracker.summaryYear(selYear)
        }
    }

    val topModeEntry = summary.modes.maxByOrNull { it.value }
    val peakHour = summary.hours.indices.maxByOrNull { summary.hours[it] } ?: 0
    val peakHourCount = summary.hours.getOrElse(peakHour) { 0 }
    val peakDay = summary.days.indices.maxByOrNull { summary.days[it] } ?: 0
    val peakDayCount = summary.days.getOrElse(peakDay) { 0 }

    val konfetti = rememberKonfettiState()
    val reduceMotion = rememberReduceMotion()
    var celebrated by rememberSaveable { mutableStateOf(false) }
    val pColor = cs.primary.toArgb()
    val tColor = cs.tertiary.toArgb()
    val pcColor = cs.primaryContainer.toArgb()
    LaunchedEffect(summary.total, reduceMotion) {
        if (!celebrated && !reduceMotion && summary.total > 0) {
            celebrated = true
            konfetti.start(
                Party(
                    speed = 0f,
                    maxSpeed = 28f,
                    damping = 0.9f,
                    spread = 360,
                    colors = listOf(pColor, tColor, pcColor),
                    position = Position.Relative(0.5, 0.25),
                    emitter = Emitter(duration = 120, TimeUnit.MILLISECONDS).max(70),
                ),
            )
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(
            title = stringResource(R.string.wrapped_title),
            subtitle = stringResource(R.string.wrapped_subtitle),
            onBack = onBack,
            trailing = {
                if (summary.total > 0 || years.size > 1 || months.size > 1) {
                    IconButton(onClick = { showClear = true }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.clear), tint = cs.onSurfaceVariant)
                    }
                }
            },
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!enabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerLow,
                    contentColor = cs.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.Info, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Hint(stringResource(R.string.wrapped_disabled_hint))
                    }
                }
            }

            // Compact segmented toggle: Aylık / Yıllık
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(cs.surfaceContainerLow)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SegmentPill(stringResource(R.string.wrapped_monthly), !yearly, Modifier.weight(1f)) { yearly = false }
                SegmentPill(stringResource(R.string.wrapped_yearly), yearly, Modifier.weight(1f)) { yearly = true }
            }

            // Scrollable past periods strip
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (yearly) {
                    years.forEach { y ->
                        PeriodPill("$y", y == selYear) { selYear = y }
                    }
                } else {
                    months.forEachIndexed { idx, m ->
                        PeriodPill(m.shortLabel, idx == safeMonthIdx) { selMonthIdx = idx }
                    }
                }
            }

            // Hero header card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(18.dp))
                        Text(
                            summary.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onPrimaryContainer,
                        )
                    }
                    Text(
                        "${summary.total}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onPrimaryContainer,
                    )
                    Text(
                        stringResource(R.string.wrapped_total_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            if (summary.total == 0) {
                SectionCard(stringResource(R.string.wrapped_empty_title)) {
                    Hint(stringResource(R.string.wrapped_empty_body))
                }
            } else {
                // Compact 2x2 KPI grid
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMiniCard(
                        title = stringResource(R.string.wrapped_top_mode),
                        value = topModeEntry?.let { modeMeta(it.key, cs.primary).label } ?: "-",
                        sub = topModeEntry?.let { stringResource(R.string.wrapped_opens, it.value) } ?: "",
                        icon = topModeEntry?.let { modeMeta(it.key, cs.primary).icon } ?: Icons.Filled.Commute,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMiniCard(
                        title = stringResource(R.string.wrapped_peak_hour),
                        value = if (peakHourCount > 0) "%02d:00".format(peakHour) else "-",
                        sub = if (peakHourCount > 0) stringResource(R.string.wrapped_times, peakHourCount) else "",
                        icon = Icons.Filled.Schedule,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMiniCard(
                        title = stringResource(R.string.wrapped_peak_day),
                        value = if (peakDayCount > 0) DAY_LABELS[peakDay] else "-",
                        sub = if (peakDayCount > 0) "$peakDayCount kez" else "",
                        icon = Icons.Filled.CalendarToday,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMiniCard(
                        title = stringResource(R.string.wrapped_distinct_lines),
                        value = "${summary.topLines.size}",
                        sub = stringResource(R.string.wrapped_distinct_stops, summary.topStops.size),
                        icon = Icons.AutoMirrored.Filled.AltRoute,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Mode distribution bars
                if (summary.modes.isNotEmpty()) {
                    val sortedModes = summary.modes.entries.sortedByDescending { it.value }
                    val maxMode = sortedModes.first().value.coerceAtLeast(1)
                    SectionCard(stringResource(R.string.wrapped_mode_dist)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sortedModes.forEach { (k, count) ->
                                val meta = modeMeta(k, cs.primary)
                                val frac = (count.toFloat() / maxMode.toFloat()).coerceIn(0.06f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(meta.icon, null, tint = meta.color, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(meta.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        Text("$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.onSurfaceVariant)
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(cs.surfaceContainerHigh),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(frac)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(50))
                                                .background(meta.color),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Top lines
                if (summary.topLines.isNotEmpty()) {
                    SectionCard(stringResource(R.string.wrapped_top_lines)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            summary.topLines.take(10).forEachIndexed { idx, item ->
                                val modeKey = item.key.substringBefore(':')
                                val meta = modeMeta(modeKey, cs.primary)
                                RankedRow(rank = idx + 1, label = item.label, badge = meta.label, color = meta.color, count = item.count)
                            }
                        }
                    }
                }

                // Top stops
                if (summary.topStops.isNotEmpty()) {
                    SectionCard(stringResource(R.string.wrapped_top_stops)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            summary.topStops.take(10).forEachIndexed { idx, item ->
                                RankedRow(rank = idx + 1, label = item.label, badge = item.key, color = Color(0xFF607D8B), count = item.count)
                            }
                        }
                    }
                }

                // Hourly distribution mini chart
                val maxH = (summary.hours.maxOrNull() ?: 0).coerceAtLeast(1)
                SectionCard(stringResource(R.string.wrapped_hourly)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            summary.hours.forEachIndexed { h, v ->
                                val frac = if (v > 0) (v.toFloat() / maxH.toFloat()).coerceAtLeast(0.12f) else 0.04f
                                val barColor = if (h == peakHour && v > 0) cs.primary else if (v > 0) cs.primary.copy(alpha = 0.45f) else cs.surfaceContainerHigh
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight(frac)
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                        .background(barColor),
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("00", "06", "12", "18", "23").forEach { lbl ->
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text(stringResource(R.string.wrapped_clear_title)) },
            text = { Text(stringResource(R.string.wrapped_clear_body)) },
            confirmButton = {
                TextButton(onClick = {
                    UsageTracker.clear()
                    version++
                    showClear = false
                }) { Text(stringResource(R.string.action_delete), color = cs.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    KonfettiView(state = konfetti, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun SegmentPill(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.primary else Color.Transparent, tween(180), label = "segBg")
    val fg by animateColorAsState(if (selected) cs.onPrimary else cs.onSurfaceVariant, tween(180), label = "segFg")
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun PeriodPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) cs.secondaryContainer else cs.surfaceContainerLow, tween(160), label = "pBg")
    val fg by animateColorAsState(if (selected) cs.onSecondaryContainer else cs.onSurface, tween(160), label = "pFg")
    val border by animateColorAsState(if (selected) cs.primary.copy(alpha = 0.5f) else cs.outlineVariant.copy(alpha = 0.45f), tween(160), label = "pBorder")
    Box(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun KpiMiniCard(title: String, value: String, sub: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(14.dp))
                Text(title, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun RankedRow(rank: Int, label: String, badge: String, color: Color, count: Int) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (rank <= 3) color.copy(alpha = 0.16f) else cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) color else cs.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(badge, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
        }
        Text(
            stringResource(R.string.wrapped_times, count),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurfaceVariant,
        )
    }
}
