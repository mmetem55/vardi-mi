package com.mmetem55.vardimi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.ui.map.MapState
import com.mmetem55.vardimi.ui.map.rememberLocation
import com.mmetem55.vardimi.ui.screens.fmtDist

internal fun dist(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Int {
    val x = Math.toRadians(bLon - aLon) * Math.cos(Math.toRadians((aLat + bLat) / 2)); val y = Math.toRadians(bLat - aLat)
    return (Math.sqrt(x * x + y * y) * 6371000.0).toInt()
}

@Composable
internal fun me(ms: MapState): Pair<Double, Double>? = rememberLocation(ms).value

/** Shared page frame: header with back (+ optional refresh), optional search, loading / empty / error states, list body. */
@Composable
internal fun <T> ListPage(
    title: String, subtitle: String?, onBack: () -> Unit, items: List<T>?, key: (T) -> Any, searchHint: String?, query: String, onQuery: (String) -> Unit,
    onRefresh: (() -> Unit)? = null, busy: Boolean = false, header: @Composable (() -> Unit)? = null, actions: @Composable (() -> Unit)? = null, row: @Composable (T) -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(title, subtitle, Modifier.padding(top = 8.dp), onBack, trailing = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions?.invoke(); if (onRefresh != null) IconAction(Icons.Filled.Refresh, stringResource(R.string.refresh), onRefresh, busy = busy) } })
        if (searchHint != null) SearchField(query, onQuery, searchHint, Modifier.padding(16.dp, 6.dp, 16.dp, 4.dp))
        when {
            items == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 20.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (header != null) item(key = "hdr") { header() }
                if (items.isEmpty()) item(key = "empty") { Hint(stringResource(R.string.no_result)) }
                items(items, key = key) { row(it) }
            }
        }
    }
}

@Composable
internal fun Dist(m: Int?) { if (m != null) Text(fmtDist(m), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
