package com.mmetem55.vardimi.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.system.AppUpdate

/** Home banner: a new release is available or already downloaded; one tap installs it. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    val st by AppUpdate.state.collectAsState()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) AppUpdate.recheckPermission(ctx)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    var dismissed by rememberSaveable { mutableStateOf<String?>(null) }
    val ver = when (val s = st) { is AppUpdate.State.Available -> if (s.isPrerelease) null else s.version; is AppUpdate.State.Ready -> if (s.update.isPrerelease) null else s.update.version; is AppUpdate.State.NeedPermission -> if (s.update.isPrerelease) null else s.update.version; is AppUpdate.State.Downloading -> s.version; else -> null }
    val show = ver != null && (ver != dismissed || st is AppUpdate.State.Downloading)
    AnimatedVisibility(show, modifier, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val s = st
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(cs.tertiaryContainer).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(cs.tertiary), contentAlignment = Alignment.Center) { Icon(Icons.Filled.SystemUpdate, null, tint = cs.onTertiary) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (s is AppUpdate.State.Ready) R.string.upd_banner_ready else R.string.upd_banner_new, ver ?: ""), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onTertiaryContainer)
                    Text(stringResource(R.string.upd_banner_sub), style = MaterialTheme.typography.bodySmall, color = cs.onTertiaryContainer.copy(alpha = .8f))
                }
                if (s !is AppUpdate.State.Downloading) IconButton({ dismissed = ver }, Modifier.size(32.dp)) { Icon(Icons.Filled.Close, stringResource(R.string.close), tint = cs.onTertiaryContainer) }
            }
            when (s) {
                is AppUpdate.State.Downloading -> LinearProgressIndicator(progress = { s.percent / 100f }, Modifier.fillMaxWidth())
                is AppUpdate.State.NeedPermission -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(stringResource(R.string.upd_open_settings), {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }, Icons.Filled.Settings)
                    SmallButton(stringResource(R.string.upd_install), { AppUpdate.install(ctx) }, Icons.Filled.SystemUpdate, filled = true)
                }
                else -> SmallButton(stringResource(if (s is AppUpdate.State.Ready) R.string.upd_install_now else R.string.upd_install), { AppUpdate.install(ctx) }, Icons.Filled.SystemUpdate, filled = true)
            }
        }
    }
}
