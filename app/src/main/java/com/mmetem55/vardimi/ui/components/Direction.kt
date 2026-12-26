package com.mmetem55.vardimi.ui.components

import com.mmetem55.vardimi.ui.components.glassPill
import com.mmetem55.vardimi.ui.components.glassCard
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Variants

/** One travel direction: [dest] is the last stop, [count] the live vehicles going there (null while unknown). */
class DirOption(val key: String, val dest: String, val count: Int?, val origin: String = "")

/**
 * The direction switch used for every kind of line: one compact card with "from → to" and a swap button.
 * With more than two directions the card opens a list instead.
 */
@Composable
fun DirectionSwitch(options: List<DirOption>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, solid: Boolean = false) {
    if (options.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val at = options.indexOfFirst { it.key == selected }.coerceAtLeast(0)
    val cur = options[at]
    var menu by remember { mutableStateOf(false) }
    var turns by remember { mutableStateOf(0) }
    val angle by animateFloatAsState(turns * 180f, label = "swap")
    val change = { if (options.size > 2) menu = true else { turns++; onSelect(options[(at + 1) % options.size].key) } }
    Surface(modifier.fillMaxWidth().then(if (solid) Modifier.glassPill(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerHigh) else Modifier.glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow)), shape = RoundedCornerShape(18.dp), color = Color.Transparent, contentColor = cs.onSurface, shadowElevation = 0.dp) {
        Box {
            Row(
                Modifier.then(if (options.size > 1) Modifier.clickable(onClickLabel = stringResource(R.string.change_direction), onClick = change) else Modifier).then(if (solid) Modifier.heightIn(min = 50.dp) else Modifier).padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp).heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(cur, Modifier.weight(1f), transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() }, contentKey = { it.key }, label = "dir") { o ->
                    Column(Modifier.fillMaxWidth()) {
                        if (o.origin.isNotBlank()) Text(o.origin, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.towards, o.dest), Modifier.size(17.dp), tint = cs.primary)
                            Text(o.dest, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                cur.count?.let { Text(stringResource(R.string.vehicle_count, it), Modifier.clip(RoundedCornerShape(9.dp)).background(cs.secondaryContainer).padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer) }
                if (options.size > 1) Box(Modifier.size(36.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(if (options.size > 2) Icons.Filled.UnfoldMore else Icons.Filled.SwapVert, null, Modifier.size(20.dp).rotate(angle), tint = cs.onPrimaryContainer)
                }
            }
            DropdownMenu(menu, { menu = false }) {
                options.forEach { o ->
                    DropdownMenuItem(
                        text = { Column { Text("→ " + o.dest, fontWeight = if (o.key == cur.key) FontWeight.Bold else FontWeight.Normal); if (o.origin.isNotBlank()) Text(o.origin, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) } },
                        onClick = { menu = false; onSelect(o.key) },
                        trailingIcon = o.count?.let { n -> { Text(stringResource(R.string.vehicle_count, n), style = MaterialTheme.typography.labelMedium) } },
                    )
                }
            }
        }
    }
}

/** Main route and the extra routes of a direction; [count] = live vehicles on each (null key = main). */
@Composable
fun VariantChips(variants: List<Variants.Info>, selected: String?, count: (String?) -> Int?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier, solid: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val colors = FilterChipDefaults.filterChipColors()
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            val n = count(null)
            FilterChip(selected == null, { onSelect(null) }, { Text(stringResource(R.string.main_route) + (n?.takeIf { it > 0 }?.let { " · $it" } ?: "")) }, colors = colors)
        }
        items(variants, key = { it.code }) { v ->
            val n = count(v.code)
            FilterChip(selected == v.code, { onSelect(if (selected == v.code) null else v.code) }, { Text(v.label + (n?.takeIf { it > 0 }?.let { " · $it" } ?: "")) }, colors = colors)
        }
    }
}

/** Shown when a live service fails: says what is missing and what is still available. */
@Composable
fun ServiceAlert(title: String, detail: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth().animateContentSize(), shape = RoundedCornerShape(18.dp), color = cs.errorContainer, contentColor = cs.onErrorContainer) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.CloudOff, null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(detail, style = MaterialTheme.typography.bodySmall)
                if (action != null) TextButton(onAction, contentPadding = PaddingValues(0.dp)) { Text(action, color = cs.onErrorContainer, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
