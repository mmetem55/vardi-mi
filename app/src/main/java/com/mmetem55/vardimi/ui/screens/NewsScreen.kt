package com.mmetem55.vardimi.ui.screens

import com.mmetem55.vardimi.ui.components.Segmented
import com.mmetem55.vardimi.data.Extra
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Announcement
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.Monogram
import com.mmetem55.vardimi.ui.components.SectionCard
import kotlinx.coroutines.launch

/** İETT live announcements (GetDuyurular_json): detours, closures, delays per line. */
@Composable
fun NewsScreen(onOpen: (String) -> Unit) {
    var all by remember { mutableStateOf<List<Announcement>?>(null) }
    var q by rememberSaveable { mutableStateOf("") }
    var metro by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { all = Repo.announcements() }
    val list = remember(all, q) { val k = trLower(q.trim()); all?.filter { k.isEmpty() || trLower(it.hat).contains(k) || trLower(it.name).contains(k) || trLower(it.msg).contains(k) } ?: emptyList() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(stringResource(R.string.search_lines)) })
            IconButton({ refresh++; scope.launch { all = null; all = Repo.announcements(true) } }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
        }
        Segmented(listOf(false to stringResource(R.string.news_iett), true to stringResource(R.string.news_metro)), metro, { metro = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
        if (metro) { MetroNews(q, refresh, Modifier.weight(1f)); return@Column }
        if (all == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (list.isEmpty()) Text(stringResource(R.string.news_empty), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var selected by remember { mutableStateOf<com.mmetem55.vardimi.data.Announcement?>(null) }
        var detailText by remember { mutableStateOf<String?>(null) }
        var detailLoading by remember { mutableStateOf(false) }
        LaunchedEffect(selected) {
            val cur = selected ?: run { detailText = null; detailLoading = false; return@LaunchedEffect }
            val id = Regex("""#(\d+)""").find(cur.time)?.groupValues?.get(1)
            if (id != null) {
                detailLoading = true
                val full = Repo.announcementDetailWeb(id)
                detailText = full.takeIf { it.isNotBlank() } ?: cur.msg
                detailLoading = false
            } else {
                detailText = cur.msg
                detailLoading = false
            }
        }
        selected?.let { cur ->
            val id = Regex("""#(\d+)""").find(cur.time)?.groupValues?.get(1)
            AlertDialog(
                onDismissRequest = { selected = null },
                title = {
                    Column {
                        Text(cur.name.ifBlank { "İETT Duyurusu" }, style = MaterialTheme.typography.titleMedium)
                        if (cur.time.isNotBlank()) Hint(cur.time)
                    }
                },
                text = {
                    if (detailLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Detaylar yükleniyor…", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Text(detailText.orEmpty().ifBlank { cur.msg }, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    if (cur.hat.isNotBlank()) {
                        TextButton({ val h = cur.hat; selected = null; onOpen(h) }) { Text("${cur.hat} hattını aç") }
                    } else {
                        TextButton({ selected = null }) { Text(stringResource(R.string.close)) }
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (id != null) {
                            TextButton({
                                val url = "https://iett.istanbul/Announcement/Detail/$id"
                                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }.let {}
                            }) { Text("Web'de aç") }
                        }
                        if (cur.hat.isNotBlank()) {
                            TextButton({ selected = null }) { Text(stringResource(R.string.close)) }
                        }
                    }
                }
            )
        }
        val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp + navPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(list, key = { i, a -> "$i-${a.hat}-${a.time}" }) { _, a ->
                SectionCard(modifier = Modifier.clickable { selected = a }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Monogram(a.hat)
                        Column(Modifier.weight(1f)) { Text(a.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); Hint(if (a.tip.isNotBlank()) "${a.time} · ${a.tip}" else a.time) }
                        if (a.hat.isNotBlank()) TextButton({ onOpen(a.hat) }) { Text("${a.hat} ›") }
                    }
                    Text(a.msg, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Metro İstanbul: current service notices and announcements, refreshed like the İETT list. */
@Composable
private fun MetroNews(q: String, refresh: Int, modifier: Modifier) {
    var list by remember { mutableStateOf<List<Extra.RailNews>?>(null) }
    var lines by remember { mutableStateOf<List<Extra.RailLine>>(emptyList()) }
    LaunchedEffect(refresh) { lines = Extra.railLines().orEmpty(); list = metroNews(Extra.railStatus(refresh > 0), Extra.railAnnouncements(refresh > 0)) }
    val shown = remember(list, q) { val k = trLower(q.trim()); list?.filter { k.isEmpty() || trLower(it.title).contains(k) || trLower(it.text).contains(k) } }
    if (shown == null) { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    if (shown.isEmpty()) Text(stringResource(R.string.news_empty), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val navPad = com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current
    LazyColumn(modifier, contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp + navPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(shown, key = { i, n -> "$i-${n.date}" }) { _, n ->
            SectionCard {
                NewsHead(n, lines)
                if (!n.live) Text(n.title, style = MaterialTheme.typography.titleMedium)
                Text(n.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
