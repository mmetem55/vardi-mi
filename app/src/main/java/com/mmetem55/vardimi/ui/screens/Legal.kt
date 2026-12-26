package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.glassCard
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SmallButton
import kotlinx.coroutines.flow.MutableStateFlow

/** Acceptance of the privacy policy / terms. Kept in its own preference file (not backed up), so a new device asks again. */
object Legal {
    const val VERSION = 2
    val accepted = MutableStateFlow(true)
    private lateinit var p: android.content.SharedPreferences
    fun init(ctx: Context) { p = ctx.getSharedPreferences("legal", Context.MODE_PRIVATE); accepted.value = p.getInt("accepted", 0) >= VERSION }
    fun accept() { p.edit().putInt("accepted", VERSION).putLong("at", System.currentTimeMillis()).apply(); accepted.value = true }
}

fun appVersion(ctx: Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

/** Parsed legal text: "# " lines are headings (the first is the document title), other lines are paragraphs. */
private class Doc(val title: String, val intro: List<String>, val sections: List<Pair<String, List<String>>>)

private fun parseDoc(text: String): Doc {
    var title = ""; val intro = mutableListOf<String>()
    val secs = mutableListOf<Pair<String, MutableList<String>>>()
    text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { l ->
        when {
            l.startsWith("# ") && title.isEmpty() -> title = l.removePrefix("# ")
            l.startsWith("# ") -> secs.add(l.removePrefix("# ") to mutableListOf())
            secs.isEmpty() -> intro.add(l)
            else -> secs.last().second.add(l)
        }
    }
    return Doc(title, intro, secs)
}

@Composable
private fun DocText(text: String) {
    val cs = MaterialTheme.colorScheme
    val d = remember(text) { parseDoc(text) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(24.dp), containerColor = cs.secondaryContainer).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(d.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = cs.onSecondaryContainer)
            d.intro.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSecondaryContainer.copy(alpha = 0.85f), lineHeight = 22.sp) }
            Text(stringResource(R.string.legal_version, Legal.VERSION), style = MaterialTheme.typography.labelMedium, color = cs.onSecondaryContainer.copy(alpha = 0.7f))
        }
        d.sections.forEachIndexed { i, (h, body) ->
            Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp), containerColor = cs.surfaceContainerLow).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onPrimaryContainer)
                    }
                    Text(h, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                body.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, lineHeight = 22.sp) }
            }
        }
    }
}

/** Full-screen reader for one legal text, drawn as an overlay inside the app window so it respects the system bars. */
@Composable
fun LegalDialog(title: Int, text: Int, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            ScreenHeader(stringResource(title), null, Modifier.padding(top = 8.dp), onClose)
            val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { DocText(stringResource(text)) }
            Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp + navPad)) { SmallButton(stringResource(R.string.close), onClose, filled = true) }
        }
    }
}

/** Shown once, on first launch (and again if the legal version is raised). */
@Composable
fun ConsentScreen(onAccept: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var checked by remember { mutableStateOf(false) }
    var doc by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    Box(Modifier.fillMaxSize()) {
    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(Modifier.height(12.dp))
                Icon(painterResource(R.drawable.ic_bus_mono), null, Modifier.size(64.dp), tint = cs.primary)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.consent_title), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = cs.primary)
                    Hint(stringResource(R.string.consent_sub))
                }
                SectionCard {
                    listOf(R.string.consent_point1, R.string.consent_point2, R.string.consent_point3).forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(20.dp), tint = cs.primary); Text(stringResource(r), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                DocRow(R.string.privacy_title) { doc = R.string.privacy_title to R.string.privacy_text }
                DocRow(R.string.terms_title) { doc = R.string.terms_title to R.string.terms_text }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { checked = !checked }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked, { checked = it })
                Text(stringResource(R.string.consent_check), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            Button(onAccept, Modifier.fillMaxWidth().height(48.dp), enabled = checked, shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.consent_go)) }
        }
    }
    doc?.let { (t, x) -> LegalDialog(t, x) { doc = null } }
    }
}

@Composable
private fun DocRow(title: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp), containerColor = cs.surfaceContainerLow).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Filled.Description, null, tint = cs.primary)
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.read), style = MaterialTheme.typography.labelLarge, color = cs.primary)
    }
}

/** About: developer, version, licence, not-official notice, data and map sources, legal texts. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current; var doc by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.about_title), null, Modifier.padding(top = 8.dp), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_bus_mono), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                }
                InfoLine(R.string.about_developer, "mmetem55")
                InfoLine(R.string.about_version, appVersion(ctx))
                InfoLine(R.string.about_license, "GPL-3.0-or-later")
                Hint(stringResource(R.string.about_not_official))
            }
            SectionCard(stringResource(R.string.about_sources)) {
                listOf(R.string.src_ibb, R.string.src_gtfs, R.string.src_iett, R.string.src_metro, R.string.src_ispark, R.string.src_traffic, R.string.src_city, R.string.src_dams, R.string.src_layers, R.string.src_pharmacy, R.string.src_photon).forEach { Bullet(stringResource(it)) }
            }
            SectionCard(stringResource(R.string.about_maps)) { listOf(R.string.src_osm, R.string.src_ofm, R.string.src_maplibre).forEach { Bullet(stringResource(it)) } }
            SectionCard(stringResource(R.string.about_libs)) { Bullet(stringResource(R.string.src_libs)) }
            SectionCard(stringResource(R.string.about_legal)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(stringResource(R.string.privacy_title), { doc = R.string.privacy_title to R.string.privacy_text }, Icons.Filled.PrivacyTip)
                    SmallButton(stringResource(R.string.terms_title), { doc = R.string.terms_title to R.string.terms_text }, Icons.Filled.Description)
                }
            }
        }
    }
    doc?.let { (t, x) -> LegalDialog(t, x) { doc = null } }
    }
}

@Composable private fun InfoLine(label: Int, value: String) {
    Row { Text(stringResource(label), Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium) }
}
@Composable private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•", color = MaterialTheme.colorScheme.primary); Text(text, style = MaterialTheme.typography.bodySmall) }
}
