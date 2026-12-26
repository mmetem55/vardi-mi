package com.mmetem55.vardimi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.system.CrashEntry
import com.mmetem55.vardimi.system.CrashLog
import com.mmetem55.vardimi.ui.components.Hint
import com.mmetem55.vardimi.ui.components.IconAction
import com.mmetem55.vardimi.ui.components.ScreenHeader
import com.mmetem55.vardimi.ui.components.SectionCard
import com.mmetem55.vardimi.ui.components.SmallButton

/** Recorded crashes, newest first: expandable cards, copy / share per entry or all, with a preview of exactly what gets shared. */
@Composable
fun LogsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(CrashLog.entries(ctx)) }
    var preview by remember { mutableStateOf<String?>(null) }
    preview?.let { text ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.logs_preview_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint(stringResource(R.string.logs_preview_note))
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface) {
                        Text(text, Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(10.dp), fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            },
            confirmButton = { TextButton({ preview = null; CrashLog.share(ctx, text) }) { Text(stringResource(R.string.logs_share_go)) } },
            dismissButton = { TextButton({ preview = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenHeader(stringResource(R.string.logs_title), stringResource(R.string.logs_count, list.size), Modifier.padding(top = 8.dp), onBack, trailing = {
            if (list.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconAction(Icons.Filled.Share, stringResource(R.string.logs_share_all), { preview = CrashLog.report(ctx, list) })
                IconAction(Icons.Filled.DeleteSweep, stringResource(R.string.logs_clear), { CrashLog.clear(ctx); list = emptyList() })
            }
        })
        if (list.isEmpty()) Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { Hint(stringResource(R.string.logs_empty)) }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + com.mmetem55.vardimi.ui.components.LocalNavBarHeight.current), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list, key = { i, e -> "${e.time}#$i" }) { _, e -> LogCard(e, onShare = { preview = CrashLog.report(ctx, listOf(e)) }) }
        }
    }
}

@Composable
private fun LogCard(e: CrashEntry, onShare: () -> Unit) {
    val ctx = LocalContext.current; var open by remember { mutableStateOf(false) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.BugReport, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(CrashLog.fmt(e.time), style = MaterialTheme.typography.titleSmall)
                Hint(e.device + " · " + e.where)
            }
            IconAction(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, { open = !open })
        }
        Text(e.text.lineSequence().firstOrNull { it.isNotBlank() } ?: "", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = if (open) 1 else 2, overflow = TextOverflow.Ellipsis)
        if (open) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface) {
                Text(e.text.trim(), Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(10.dp), fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(stringResource(R.string.logs_copy), {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", e.text)); Toast.makeText(ctx, R.string.logs_copy, Toast.LENGTH_SHORT).show()
                }, Icons.Filled.ContentCopy)
                SmallButton(stringResource(R.string.logs_share_one), onShare, Icons.Filled.Share, filled = true)
            }
        }
    }
}
