package com.mmetem55.vardimi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.system.LockScreen
import com.mmetem55.vardimi.ui.components.glassSurface

/**
 * Clean, redesigned floating control bar shown directly on the lock screen
 * (replaces the bottom navigation bar while lock-screen mode is active).
 */
@Composable
fun LockScreenHud(
    visible: Boolean,
    info: LockScreen.ContextInfo,
    lastLine: String?,
    lastStop: Int?,
    isPreview: Boolean,
    onMap: () -> Unit,
    onLine: (String) -> Unit,
    onStop: (Int) -> Unit,
    onPlan: () -> Unit,
    onFavorites: () -> Unit,
    onUnlock: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .glassSurface(
                    shape = shape,
                    containerColor = cs.surfaceContainerHighest,
                    blurDp = 30.dp,
                    tintAlpha = 0.78f,
                )
                .border(1.dp, cs.outlineVariant.copy(alpha = 0.4f), shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Vardı mı?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1,
                    )
                    if (info.label.isNotBlank()) {
                        Text(
                            "·",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            info.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primary.copy(alpha = 0.16f))
                        .clickable(onClick = onUnlock)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        if (isPreview) Icons.Filled.Close else Icons.Filled.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HudChip("Harita", Icons.Filled.Map, info.surface == LockScreen.Surface.MAP, onMap)
                if (!lastLine.isNullOrBlank()) {
                    HudChip(lastLine, Icons.Filled.DirectionsBus, info.surface == LockScreen.Surface.LINE) { onLine(lastLine) }
                }
                if (lastStop != null) {
                    HudChip("Durak", Icons.Filled.LocationOn, info.surface == LockScreen.Surface.STOP) { onStop(lastStop) }
                }
                HudChip("Nasıl giderim", Icons.Filled.Directions, info.surface == LockScreen.Surface.PLAN, onPlan)
                HudChip("Favoriler", Icons.Filled.Star, info.surface == LockScreen.Surface.FAVORITES, onFavorites)
            }
        }
    }
}

@Composable
private fun HudChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primary else cs.surfaceContainerHigh.copy(alpha = 0.72f)
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, cs.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}
