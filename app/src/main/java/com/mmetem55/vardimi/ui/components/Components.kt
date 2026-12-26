package com.mmetem55.vardimi.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.valentinilk.shimmer.shimmer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.ui.theme.LocalDark

/** Tonal card, no elevation, no border (Prytinq SectionCard). */
/** Tiny spring scale while a control is pressed. */
@Composable
fun Modifier.pressScale(src: androidx.compose.foundation.interaction.MutableInteractionSource, to: Float = 0.94f): Modifier {
    val pressed by src.collectIsPressedAsState()
    val sc by androidx.compose.animation.core.animateFloatAsState(if (pressed) to else 1f, androidx.compose.animation.core.spring(stiffness = 700f), label = "press")
    return this.graphicsLayer { scaleX = sc; scaleY = sc }
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, extraLarge: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val enter = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        enter.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow))
    }
    val glassOn = LocalHazeState.current != null
    val cardShape = if (extraLarge) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large
    val cardBorder = if (glassOn) {
        androidx.compose.foundation.BorderStroke(
            1.dp,
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                )
            ),
        )
    } else {
        androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f))
    }
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow)).graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationY = (1f - enter.value) * 12.dp.toPx() },
        shape = cardShape,
        border = cardBorder,
        colors = CardDefaults.cardColors(
            containerColor = if (glassOn) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
@Composable fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        trailing?.invoke()
    }
}

/** Colour from a hash of the text (no brand logos): hue-shifted for light/dark. */
@Composable
fun badgeColors(text: String): Pair<Color, Color> {
    val dark = LocalDark.current
    val hue = ((text.hashCode() and 0x7fffffff) % 360).toFloat()
    return Color.hsv(hue, if (dark) 0.35f else 0.25f, if (dark) 0.35f else 0.95f) to Color.hsv(hue, if (dark) 0.25f else 0.75f, if (dark) 0.95f else 0.30f)
}

/** Monogram badge. Compact variant (default) is 56x34; large is the old 72x46. */
@Composable
fun Monogram(text: String, modifier: Modifier = Modifier, large: Boolean = true) {
    val (bg, fg) = badgeColors(text)
    val w: Dp = if (large) 72.dp else 56.dp; val h: Dp = if (large) 46.dp else 34.dp
    Box(modifier.size(w, h).clip(RoundedCornerShape(if (large) 14.dp else 11.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = if (text.length > 4) (if (large) 14.sp else 12.sp) else (if (large) 18.sp else 15.sp), maxLines = 1)
    }
}

/** Compact 36 dp rounded-square icon button: tonal when [active] (or [filled]), quiet otherwise. */
@Composable
fun IconAction(icon: ImageVector, desc: String?, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, busy: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(if (active) cs.tertiaryContainer else cs.surfaceContainerHigh, androidx.compose.animation.core.tween(180), label = "iaBg")
    val fg by androidx.compose.animation.animateColorAsState(if (active) cs.onTertiaryContainer else cs.onSurfaceVariant, androidx.compose.animation.core.tween(180), label = "iaFg")
    Box(
        modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, cs.outlineVariant.copy(alpha = if (active) 0.45f else 0.22f), RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Icon(icon, desc, Modifier.size(20.dp), tint = fg)
    }
}
@Composable
fun StarButton(on: Boolean, onToggle: () -> Unit) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { IconAction(if (on) Icons.Filled.Star else Icons.Outlined.StarBorder, null, onToggle, active = on) }
}

/** Compact pill segmented control: one filled "thumb" on a tonal track. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().glassPill(RoundedCornerShape(14.dp), containerColor = cs.surfaceContainerHigh).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (k, label) ->
            val on = k == selected
            val sBg by androidx.compose.animation.animateColorAsState(if (on) cs.primary else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.animation.core.tween(180), label = "segBg")
            val sFg by androidx.compose.animation.animateColorAsState(if (on) cs.onPrimary else cs.onSurfaceVariant, androidx.compose.animation.core.tween(180), label = "segFg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(sBg).clickable { onSelect(k) }.padding(vertical = 8.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = sFg, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Small round-square badge for a stop (the stop code is shown as small text next to the name, not as a huge badge). */
@Composable
fun StopBadge(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Place, null, Modifier.size(18.dp), tint = cs.onSecondaryContainer)
    }
}

/** "Beyoğlu · MECİDİYEKÖY yönü · 117353" — district, travel direction, code (kept small and last). */
fun stopMeta(ilce: String, yon: String, code: Int?): String =
    listOfNotNull(ilce.takeIf { it.isNotBlank() }, yon.takeIf { it.isNotBlank() }?.let { com.mmetem55.vardimi.system.S(com.mmetem55.vardimi.R.string.toward, it) }, code?.toString()).joinToString(" · ")

/** Compact list row: small badge, one-line title, one-line subtitle, trailing slot. ~56 dp tall. */
@Composable
fun CompactRow(badge: String?, title: String, subtitle: String?, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, stop: Boolean = false, badgeContent: @Composable (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().then(
                if (selected) Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
                else Modifier.glassCard(RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
            .clickable(onClick = onClick).padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (badgeContent != null) badgeContent() else if (stop) StopBadge() else if (badge != null) Monogram(badge, large = false)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

/** Pill-shaped filled search field (no outline). */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val glassOn = LocalHazeState.current != null
    TextField(
        value, onChange, modifier.fillMaxWidth().then(
            if (glassOn) Modifier.glassPill(CircleShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            else Modifier
        ), singleLine = true, shape = CircleShape,
        placeholder = { Text(hint) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Filled.Close, null) } },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = if (glassOn) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = if (glassOn) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
    )
}

/** Big screen title row used by the tab screens; [onBack] adds a back button for pushed pages. */
@Composable
fun ScreenHeader(title: String, subtitle: String?, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
        Column(Modifier.weight(1f)) {
            Text(title, style = if (title.length > 24) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Hint(subtitle)
        }
        trailing?.invoke()
    }
}

/** Quick-action tile: tonal icon disc over a one-line label. */
@Composable
fun Tile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier.pressScale(src).glassCard(RoundedCornerShape(22.dp), containerColor = cs.surfaceContainerLow).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(vertical = 13.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (accent) cs.primary else cs.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = if (accent) cs.onPrimary else cs.onPrimaryContainer)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, letterSpacing = (-0.25).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Small pill chip with optional leading badge (recent searches, favourites). */
@Composable
fun PillChip(text: String, onClick: () -> Unit, badge: String? = null) {
    Row(
        Modifier.glassPill(CircleShape, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(start = if (badge != null) 4.dp else 14.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (badge != null) Monogram(badge, large = false)
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp).padding(vertical = 4.dp))
    }
}

/**
 * Map filter in the style of the direction switch: a raised card with a round icon badge and, optionally, a small [caption] above the value.
 * [busy] turns the badge into a progress ring.
 */
@Composable
fun MapChip(label: String, onClick: () -> Unit, icon: ImageVector? = null, selected: Boolean = false, onClose: (() -> Unit)? = null, busy: Boolean = false, caption: String? = null, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val badge by androidx.compose.animation.animateColorAsState(if (selected) cs.primary else cs.primaryContainer, label = "badge")
    val tint = if (selected) cs.onPrimary else cs.onPrimaryContainer
    Surface(modifier.glassPill(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerHigh), shape = RoundedCornerShape(18.dp), color = Color.Transparent, contentColor = cs.onSurface, shadowElevation = 0.dp) {
        Row(
            Modifier.clickable(onClick = onClick).heightIn(min = 50.dp).animateContentSize().padding(start = if (icon != null) 7.dp else 12.dp, end = if (onClose != null || label.isEmpty()) 7.dp else 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) Box(Modifier.size(30.dp).clip(CircleShape).background(badge), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = tint, strokeWidth = 2.dp) else Icon(icon, null, Modifier.size(17.dp), tint = tint)
            }
            if (label.isNotEmpty()) Column(Modifier.weight(1f, fill = false)) { // an empty label leaves just the round button
                if (caption != null) Text(caption, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (onClose != null) Box(Modifier.size(28.dp).clip(CircleShape).background(cs.surfaceContainerHigh).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Close, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant) }
        }
    }
}

/** 44 dp rounded map control button. */
@Composable
fun MapButton(icon: ImageVector, desc: String?, onClick: () -> Unit, accent: Boolean = false, busy: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val btnShape = RoundedCornerShape(15.dp)
    Box(
        Modifier.pressScale(src).size(44.dp).shadow(if (accent) 6.dp else 4.dp, btnShape).then(
            if (accent) Modifier.clip(btnShape).background(cs.primary)
            else Modifier.glassPill(btnShape, containerColor = cs.surfaceContainerHigh)
        ).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = if (accent) cs.onPrimary else cs.primary)
        else Icon(icon, desc, Modifier.size(22.dp), tint = if (accent) cs.onPrimary else cs.onSurface)
    }
}

/** Compact 36 dp pill button (text + optional icon): filled or tonal. */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, filled: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier.pressScale(src).height(36.dp).clip(CircleShape).background(if (filled) cs.primary else cs.secondaryContainer).clickable(interactionSource = src, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = if (filled) cs.onPrimary else cs.onSecondaryContainer)
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (filled) cs.onPrimary else cs.onSecondaryContainer, maxLines = 1)
    }
}


/** Small summary box: tiny label over a value; [highlight] tints it with the primary container. */
@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.then(if (highlight) Modifier.clip(RoundedCornerShape(12.dp)).background(cs.primaryContainer) else Modifier.glassPill(RoundedCornerShape(12.dp), containerColor = cs.surfaceContainerHigh)).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (highlight) cs.onPrimaryContainer.copy(alpha = .8f) else cs.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (highlight) cs.onPrimaryContainer else cs.onSurface, maxLines = 1)
    }
}

/** Skeleton loading placeholder powered by compose-shimmer. */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp),
) {
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .shimmer(),
    )
}

/** Odometer-style vertical rolling integer counter for KPIs, ETAs, and live counts. */
@Composable
fun AnimatedCounter(
    value: Int,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(tween(180)) { if (up) it else -it } + fadeIn(tween(140)))
                .togetherWith(slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(120)))
        },
        modifier = modifier,
        label = "counter",
    ) { target ->
        Text("$target", style = style, color = color, maxLines = 1)
    }
}

/** Vertical transit timeline / stepper row for route legs and stop sequences. */
@Composable
fun TimelineStep(
    title: String,
    subtitle: String? = null,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    isLast: Boolean = false,
    badge: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(16.dp).fillMaxHeight()) {
            Box(Modifier.padding(top = 4.dp).size(10.dp).clip(CircleShape).background(color))
            if (!isLast) {
                Box(Modifier.width(2.dp).weight(1f).padding(top = 4.dp).background(color.copy(alpha = 0.35f)))
            }
        }
        Column(Modifier.weight(1f).padding(bottom = if (isLast) 0.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!badge.isNullOrBlank()) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
