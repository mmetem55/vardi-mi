package com.mmetem55.vardimi.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.system.LockScreen
import com.mmetem55.vardimi.ui.components.glassSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Floating top HUD shown directly over the live Map / Line / Stop / Plan screen
 * when displayed on the lock screen (or during lock-screen preview).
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
    var clock by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            delay(15_000L)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .glassSurface(
                    shape = shape,
                    containerColor = cs.surfaceContainerHighest,
                    blurDp = 28.dp,
                    tintAlpha = 0.72f,
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPreview) Icons.Filled.Visibility else Icons.Filled.Lock,
                        null,
                        Modifier.size(16.dp),
                        tint = cs.primary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            clock,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                        )
                        Text(
                            if (isPreview) "Önizleme" else "Kilit ekranı",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (info.label.isNotBlank()) {
                        Text(
                            info.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = onUnlock,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = cs.primary.copy(alpha = 0.18f),
                        contentColor = cs.primary,
                    ),
                ) {
                    Icon(
                        if (isPreview) Icons.Filled.Close else Icons.Filled.LockOpen,
                        contentDescription = if (isPreview) "Önizlemeyi kapat" else "Kilidi aç",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HudChip("Harita", Icons.Filled.Map, info.surface == LockScreen.Surface.MAP, onMap)
                if (!lastLine.isNullOrBlank()) {
                    HudChip(lastLine, Icons.Filled.DirectionsBus, info.surface == LockScreen.Surface.LINE) { onLine(lastLine) }
                }
                if (lastStop != null) {
                    HudChip("Durak", Icons.Filled.LocationOn, info.surface == LockScreen.Surface.STOP) { onStop(lastStop) }
                }
                HudChip("Rota", Icons.Filled.Directions, info.surface == LockScreen.Surface.PLAN, onPlan)
                HudChip("Favoriler", Icons.Filled.Star, false, onFavorites)
            }
        }
    }
}

@Composable
private fun HudChip(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.primary else cs.surfaceContainerHigh.copy(alpha = 0.85f)
    val fg = if (selected) cs.onPrimary else cs.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = fg)
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}
