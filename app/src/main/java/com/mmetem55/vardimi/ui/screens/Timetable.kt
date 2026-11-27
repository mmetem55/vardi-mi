package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Departure
import com.mmetem55.vardimi.data.Extra
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.Segmented

private fun toMin(t: String): Int { val p = t.split(':'); return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0) }

/** One planned trip with its marks: [mark] = extra-route label (M, K, -1 …), [tag] = non-standard service type (Gareli …). */
private class Trip(val time: String, val min: Int, val mark: String?, val tag: String?)

/** Extra-route legend entry. */
class VariantInfo(val code: String, val mark: String, val name: String, val km: Double)

/** Labels for the extra (non-main) routes found in a line's timetable: the İETT mark letter if it has one, else -1, -2 … */
fun variantMarks(plan: List<Departure>, dir: String): List<VariantInfo> {
    val codes = plan.filter { it.yon == dir }.map { it.guzergah }.distinct().filter { !it.endsWith("_D0") }.sortedBy { c -> c.substringAfterLast("_D").toIntOrNull() ?: 0 }
    val used = HashSet<String>(); var n = 0
    return codes.map { c ->
        val sym = plan.firstOrNull { it.guzergah == c && it.isaret.isNotBlank() }?.isaret?.trim()?.uppercase()
        var mark = if (!sym.isNullOrBlank()) sym else { n++; "-$n" }
        if (!used.add(mark)) { var k = 2; while (!used.add(mark + k)) k++; mark += k }
        val v = Shapes.variant(c)
        VariantInfo(c, mark, v?.name?.ifBlank { null } ?: c, (v?.length ?: 0) / 1000.0)
    }
}

/** Compact timetable: summary line, day segments, hour rows with marked extra trips, legend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimetableCard(plan: List<Departure>, dir: String, dayType: String, onDayType: (String) -> Unit, variant: String?) {
    val cs = MaterialTheme.colorScheme
    var all by remember { mutableStateOf(false) }
    val variants = remember(plan, dir) { variantMarks(plan, dir) }
    val trips = remember(plan, dir, dayType, variant, variants) {
        val rows = plan.filter { it.yon == dir && it.gunTipi == dayType && (variant == null || it.guzergah == variant || it.guzergah.endsWith("_D0")) }
        val dominant = rows.groupingBy { it.servis }.eachCount().maxByOrNull { it.value }?.key
        rows.map { d ->
            Trip(d.time, toMin(d.time), variants.firstOrNull { it.code == d.guzergah }?.mark, d.servis.takeIf { it.isNotBlank() && it != dominant })
        }.distinctBy { it.time + it.mark }.sortedBy { it.min }
    }
    val today = dayType == Repo.dayType()
    val now = Repo.nowMinutes()
    val next = if (today) trips.firstOrNull { it.min >= now } else null

    SectionCard(stringResource(R.string.timetable_title)) {
        Segmented(listOf("I" to stringResource(R.string.day_weekday), "C" to stringResource(R.string.day_sat), "P" to stringResource(R.string.day_sun)), dayType, onDayType)
        if (trips.isEmpty()) { Hint("—"); return@SectionCard }

        // summary: next trip, typical interval, first / last
        val main = trips.filter { it.mark == null }.ifEmpty { trips }
        val gaps = main.zipWithNext { a, b -> b.min - a.min }.filter { it in 1..180 }.sorted()
        val headway = gaps.getOrNull(gaps.size / 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Stat(stringResource(R.string.next_trip), next?.let { if (it.min - now <= 0) stringResource(R.string.arriving) else "${it.time}  ·  ${it.min - now} ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1.5f), highlight = true)
            Stat(stringResource(R.string.every), headway?.let { "~$it ${stringResource(R.string.min_short)}" } ?: "—", Modifier.weight(1f))
            Stat(stringResource(R.string.first_last), "${trips.first().time}–${trips.last().time}", Modifier.weight(1.3f))
        }

        // hour rows
        val byHour = trips.groupBy { it.min / 60 }.toSortedMap()
        val startHour = if (today && !all) (next?.min?.div(60) ?: byHour.keys.first()) else byHour.keys.first()
        val rows = byHour.entries.filter { all || it.key >= startHour }.let { if (all) it else it.take(5) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (h, list) ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.width(36.dp).clip(RoundedCornerShape(10.dp)).background(cs.surfaceContainerHigh).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                        Text("%02d".format(h % 24), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        list.forEach { t ->
                            val isNext = next != null && t === next
                            val past = today && t.min < now
                            val label = t.time.substringAfter(':')
                            Row(
                                Modifier.clip(RoundedCornerShape(9.dp)).background(if (isNext) cs.primary else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(label, fontSize = 15.sp, fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                                    color = when { isNext -> cs.onPrimary; past -> cs.outline; t.tag != null -> cs.tertiary else -> cs.onSurface },
                                    textDecoration = if (past) TextDecoration.None else null)
                                if (t.mark != null) Text(t.mark, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isNext) cs.onPrimary else cs.primary, modifier = Modifier.padding(start = 1.dp))
                                if (t.tag != null) Text("•", fontSize = 12.sp, color = if (isNext) cs.onPrimary else cs.tertiary, modifier = Modifier.padding(start = 1.dp))
                            }
                        }
                    }
                }
            }
        }
        if (byHour.size > 5) TextButton({ all = !all }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Icon(if (all) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
            Text(stringResource(if (all) R.string.show_less else R.string.show_all, trips.size), style = MaterialTheme.typography.labelLarge)
        }

        // legend: what each mark means
        val usedMarks = trips.mapNotNull { it.mark }.toSet(); val usedTags = trips.mapNotNull { it.tag }.distinct()
        if (usedMarks.isNotEmpty() || usedTags.isNotEmpty()) {
            HorizontalDivider(color = cs.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                variants.filter { it.mark in usedMarks }.forEach { v ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(CircleShape).background(cs.primaryContainer).padding(horizontal = 7.dp, vertical = 1.dp)) { Text(v.mark, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer) }
                        Text(v.name + if (v.km > 0) "  ·  %.1f km".format(v.km) else "", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                usedTags.forEach { tag ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("•", color = cs.tertiary, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(tag + " " + stringResource(R.string.service_suffix), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, highlight: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(if (highlight) cs.primaryContainer else cs.surfaceContainerHigh).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (highlight) cs.onPrimaryContainer.copy(alpha = .8f) else cs.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleSmall, color = if (highlight) cs.onPrimaryContainer else cs.onSurface, maxLines = 1)
    }
}
