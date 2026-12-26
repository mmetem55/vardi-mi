package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SearchField
import com.mmetem55.vardimi.ui.components.StarButton

/** Search key: lower-case and diacritic-insensitive, so "sariyer" finds "SARIYER" / "Sarıyer" and "cagri" finds "ÇAĞRI". */
fun trLower(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s) sb.append(when (c) { 'İ', 'I', 'ı' -> 'i'; 'Ş', 'ş' -> 's'; 'Ğ', 'ğ' -> 'g'; 'Ü', 'ü' -> 'u'; 'Ö', 'ö' -> 'o'; 'Ç', 'ç' -> 'c'; else -> c.lowercaseChar() })
    return sb.toString()
}

@Composable
fun LinesScreen(onOpen: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val hats by Repo.hats.collectAsState()
    val status by Repo.status.collectAsState()
    val favs by Repo.favLines.collectAsState()
    var q by rememberSaveable { mutableStateOf("") }
    var tarife by rememberSaveable { mutableStateOf("") } // "" = all, "*" = favourites, else tarife text
    val tarifes = remember(hats) { hats.map { it.tarife }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key } }
    val list = remember(hats, q, tarife, favs) {
        val k = trLower(q.trim())
        hats.filter { (tarife.isEmpty() || (tarife == "*" && it.code in favs) || it.tarife == tarife) && (k.isEmpty() || trLower(it.code).contains(k) || trLower(it.name).contains(k)) }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.tab_lines), if (hats.isEmpty()) null else "${list.size} / ${hats.size}", Modifier.padding(top = 12.dp), onBack)
        SearchField(q, { q = it }, stringResource(R.string.search_lines), Modifier.padding(16.dp, 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(tarife == "*", { tarife = if (tarife == "*") "" else "*" }, { Text(stringResource(R.string.favorites)) }, leadingIcon = { Icon(Icons.Filled.Star, null, Modifier.size(18.dp)) }) }
            items(tarifes, key = { it }) { t -> FilterChip(tarife == t, { tarife = if (tarife == t) "" else t }, { Text(t) }) }
        }
        if (hats.isEmpty()) Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (status.isBlank() || status.endsWith("…")) CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)); Text(status.ifBlank { stringResource(R.string.loading_db) })
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.code }) { h ->
                CompactRow(h.code, h.name, "%.1f km · ${h.minutes.toInt()} ${stringResource(R.string.min_short)} · ${h.tarife}".format(h.km), { onOpen(h.code) },
                    trailing = { StarButton(h.code in favs) { Repo.toggleFavLine(h.code) } })
            }
        }
    }
}
