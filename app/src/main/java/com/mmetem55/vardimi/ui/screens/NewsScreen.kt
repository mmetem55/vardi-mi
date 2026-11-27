package com.mmetem55.vardimi.ui.screens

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
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { all = Repo.announcements() }
    val list = remember(all, q) { val k = trLower(q.trim()); all?.filter { k.isEmpty() || trLower(it.hat).contains(k) || trLower(it.name).contains(k) || trLower(it.msg).contains(k) } ?: emptyList() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(stringResource(R.string.search_lines)) })
            IconButton({ scope.launch { all = null; all = Repo.announcements(true) } }) { Icon(Icons.Filled.Refresh, stringResource(R.string.refresh)) }
        }
        if (all == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (list.isEmpty()) Text(stringResource(R.string.news_empty), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(list, key = { i, a -> "$i-${a.hat}-${a.time}" }) { _, a ->
                SectionCard(modifier = Modifier.then(Modifier)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Monogram(a.hat)
                        Column(Modifier.weight(1f)) { Text(a.name, style = MaterialTheme.typography.titleMedium); Hint(a.time) }
                        TextButton({ onOpen(a.hat) }) { Text("${a.hat} ›") }
                    }
                    Text(a.msg, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
