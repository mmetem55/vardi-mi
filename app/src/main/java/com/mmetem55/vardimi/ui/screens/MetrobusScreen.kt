package com.mmetem55.vardimi.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Repo
import com.mmetem55.vardimi.data.Tr
import com.mmetem55.vardimi.ui.components.CompactRow
import com.mmetem55.vardimi.ui.components.Dist
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ListPage
import com.mmetem55.vardimi.ui.components.Segmented
import com.mmetem55.vardimi.ui.components.StarButton
import com.mmetem55.vardimi.ui.components.dist
import com.mmetem55.vardimi.ui.components.me
import com.mmetem55.vardimi.ui.map.MapState

/** Only stops of the metrobüs lines (34, 34A, 34Z …), in travel order for the chosen direction; opening one shows live arrivals of metrobüs lines only. */
@Composable
fun MetrobusScreen(ms: MapState, onBack: () -> Unit, onStop: (Int) -> Unit, onLive: () -> Unit) {
    val hats by Repo.hats.collectAsState()
    var byDir by remember { mutableStateOf<Repo.MbDirs?>(null) }
    LaunchedEffect(hats.size) { if (hats.isNotEmpty()) byDir = Repo.metrobusByDir() }
    val pos = me(ms)
    var dir by rememberSaveable { mutableStateOf("G") }
    var q by rememberSaveable { mutableStateOf("") }
    val dirs = byDir?.stops?.keys?.sorted() ?: emptyList()
    val cur = if (dir in dirs) dir else dirs.firstOrNull() ?: "G"
    val list = remember(byDir, cur, q) {
        val k = trLower(q.trim()); byDir?.stops?.get(cur)?.filter { k.isEmpty() || trLower(it.name).contains(k) || it.lines.any { c -> trLower(c).startsWith(k) } }
    }
    ListPage(stringResource(R.string.menu_metrobus), Repo.metrobusLines().joinToString(" · "), onBack, list, { it.code }, stringResource(R.string.search_stops), q, { q = it },
        actions = { IconAction(Icons.Filled.DirectionsBus, stringResource(R.string.metrobus_live), onLive) },
        header = {
            if (dirs.size > 1) Segmented(dirs.map { d -> d to ("→ " + (byDir?.labels?.get(d)?.let { trTitle(it) } ?: byDir?.stops?.get(d)?.lastOrNull()?.name?.let { trTitle(it) } ?: d)) }, cur, { dir = it })
        }) { s ->
        CompactRow(null, s.name, s.lines.joinToString(" · "), { onStop(s.code) }, stop = true, trailing = { Dist(pos?.let { dist(it.first, it.second, s.lat, s.lon) }); val f by Repo.favStops.collectAsState(); StarButton(s.code.toString() in f) { Repo.toggleFavStop(s.code) } })
    }
}

private fun trTitle(s: String) = com.mmetem55.vardimi.data.Tr.nice(s)
