package com.mmetem55.vardimi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.system.LockScreen
import com.mmetem55.vardimi.ui.components.glassSurface

/**
 * Rich, collapsible floating glass HUD for Lock Screen Mode.
 * Gives one-tap access to all useful public transit & city screens directly
 * on the lock screen (with no clock and no bottom navigation bar).
 */
@Composable
fun LockScreenHud(
    visible: Boolean,
    info: LockScreen.ContextInfo,
    lastLine: String?,
    lastStop: Int?,
    isPreview: Boolean,
    onHome: () -> Unit,
    onMap: () -> Unit,
    onLine: (String) -> Unit,
    onStop: (Int) -> Unit,
    onPlan: () -> Unit,
    onFavorites: () -> Unit,
    onNews: () -> Unit,
    onLines: () -> Unit,
    onStops: () -> Unit,
    onMetrobus: () -> Unit,
    onRail: () -> Unit,
    onCity: () -> Unit,
    onPark: () -> Unit,
    onUnlock: () -> Unit,
) {
    var expanded by remember { mutableStateOf(true) }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(24.dp)
        val borderBrush = Brush.horizontalGradient(
            listOf(
                cs.primary.copy(alpha = 0.55f),
                cs.outlineVariant.copy(alpha = 0.35f),
                cs.tertiary.copy(alpha = 0.45f),
            )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .glassSurface(
                    shape = shape,
                    containerColor = cs.surfaceContainerHighest,
                    blurDp = 32.dp,
                    tintAlpha = 0.80f,
                )
                .border(1.dp, borderBrush, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row: bus emblem + Vardı mı? + active screen badge + collapse + unlock/close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(cs.primary.copy(alpha = 0.28f), cs.tertiary.copy(alpha = 0.18f))
                            )
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_bus_mono),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = cs.primary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Vardı mı?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                    if (info.label.isNotBlank()) {
                        Text(
                            info.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh.copy(alpha = 0.72f))
                        .clickable { expanded = !expanded },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Küçült" else "Genişlet",
                        modifier = Modifier.size(18.dp),
                        tint = cs.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primary.copy(alpha = 0.18f))
                        .clickable(onClick = onUnlock)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        if (isPreview) Icons.Filled.Close else Icons.Filled.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = cs.primary,
                    )
                    Text(
                        if (isPreview) "Kapat" else "Kilidi aç",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                        maxLines = 1,
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    // Primary strip: core everyday screens
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        PrimaryChip("Ana sayfa", Icons.Filled.Home, info.surface == LockScreen.Surface.HOME, onHome)
                        PrimaryChip("Harita", Icons.Filled.Map, info.surface == LockScreen.Surface.MAP, onMap)
                        PrimaryChip("Nasıl Giderim?", Icons.Filled.Directions, info.surface == LockScreen.Surface.PLAN, onPlan)
                        PrimaryChip("Favoriler", Icons.Filled.Star, info.surface == LockScreen.Surface.FAVORITES, onFavorites)
                        PrimaryChip("Duyurular", Icons.Filled.Campaign, info.surface == LockScreen.Surface.NEWS, onNews)
                    }
                    // Secondary strip: live transit shortcuts & city tools
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!lastLine.isNullOrBlank()) {
                            SecondaryChip(lastLine, Icons.Filled.DirectionsBus, info.surface == LockScreen.Surface.LINE) { onLine(lastLine) }
                        }
                        if (lastStop != null) {
                            SecondaryChip("Durak", Icons.Filled.LocationOn, info.surface == LockScreen.Surface.STOP) { onStop(lastStop) }
                        }
                        SecondaryChip("Hatlar", Icons.Filled.Route, info.surface == LockScreen.Surface.LINES, onLines)
                        SecondaryChip("Duraklar", Icons.Filled.MyLocation, info.surface == LockScreen.Surface.STOPS, onStops)
                        SecondaryChip("Metrobüs", Icons.Filled.Commute, info.surface == LockScreen.Surface.METROBUS, onMetrobus)
                        SecondaryChip("Raylı", Icons.Filled.Train, info.surface == LockScreen.Surface.RAIL, onRail)
                        SecondaryChip("Şehir", Icons.Filled.Cloud, info.surface == LockScreen.Surface.CITY, onCity)
                        SecondaryChip("Otopark", Icons.Filled.LocalParking, info.surface == LockScreen.Surface.PARK, onPark)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primary else cs.surfaceContainerHigh.copy(alpha = 0.85f)
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, Modifier.size(15.dp), tint = fg)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun SecondaryChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.secondaryContainer else cs.surfaceContainer.copy(alpha = 0.62f)
    val fg = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .then(
                if (selected) Modifier.border(1.dp, cs.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                else Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, Modifier.size(13.dp), tint = fg)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}
