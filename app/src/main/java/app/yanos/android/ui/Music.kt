package app.yanos.android.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.data.DownloadState
import app.yanos.android.data.DriveFile
import app.yanos.android.data.Me
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Music: every song in the person's YanOS, newest first; downloaded songs also play with no internet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicTab(vm: AppViewModel, me: Me) {
    val c = Y.colors
    val context = LocalContext.current
    val tracks by vm.tracks.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val offlineNow by vm.offlineNow.collectAsStateWithLifecycle()
    val saved by vm.offline.saved.collectAsStateWithLifecycle()
    val covers by vm.offline.coverIds.collectAsStateWithLifecycle()
    val downloadAll by vm.offline.all.collectAsStateWithLifecycle()
    val progress by vm.offline.progress.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf<DriveFile?>(null) }
    var editing by remember { mutableStateOf<DriveFile?>(null) }
    var downloads by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf<DriveFile?>(null) }

    val library = tracks.orEmpty()
    val shown = remember(library, query) {
        val q = query.trim()
        if (q.isEmpty()) library else library.filter { it.title.contains(q, true) || it.artist.orEmpty().contains(q, true) || it.name.contains(q, true) }
    }
    // Offline, only what is on the phone (or wholly in the player's cache) can play.
    val here = remember(library, saved, offlineNow) { if (!offlineNow) null else library.filter(vm::playableOffline).map { it.id }.toSet() }
    val ok = { t: DriveFile -> t.openable && (here == null || t.id in here) }
    val play = { list: List<DriveFile>, i: Int, shuffle: Boolean -> vm.player.play(list, i, shuffle) { ok(it) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.uploads.start(uris, "", music = true) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // The download shows its progress in a notification: Android 13 and newer ask once.
    val askNotify = {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(me.linked) { if (tracks == null) vm.loadMusic() }

    PullToRefreshBox(isRefreshing = refreshing && tracks != null, onRefresh = vm::loadMusic, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
            item(key = "head") {
                val sub = when {
                    tracks == null -> null
                    here != null -> stringResource(R.string.offline_t) + " · " + pluralStringResource(R.plurals.n_tracks, here.size, here.size)
                    else -> pluralStringResource(R.plurals.n_tracks, library.size, library.size)
                }
                Header(stringResource(R.string.music), sub) {
                    DownloadButton(downloadAll, progress, library.count { it.openable && it.id in saved }, library.count { it.openable }) { downloads = true }
                    if (!offlineNow) GlassButton(YIcons.Upload, stringResource(R.string.upload_music), { pick.launch(arrayOf("audio/*")) })
                }
            }
            if (tracks == null) {
                item(key = "wait") { Box(Modifier.fillMaxWidth().height(240.dp)) { Spinner() } }
            } else if (library.isEmpty()) {
                item(key = "empty") {
                    if (offlineNow) {
                        EmptyCard(stringResource(R.string.offline_t), stringResource(R.string.offline_tab_s), top = { Tile(YIcons.Cloud, Gradients.of("slate"), size = 60.dp) })
                    } else {
                        EmptyCard(stringResource(R.string.music_empty), stringResource(R.string.music_empty_s, Config.BOT), top = { Artwork(null, Modifier.size(64.dp), corner = 18.dp) }) {
                            PrimaryButton(stringResource(R.string.upload_music), { pick.launch(arrayOf("audio/*")) }, icon = YIcons.Upload)
                        }
                    }
                }
            } else {
                item(key = "actions") {
                    val playable = library.filter(ok)
                    Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton(stringResource(R.string.play_all), { play(playable, 0, false) }, Modifier.weight(1f), icon = YIcons.Play)
                        SoftButton(stringResource(R.string.shuffle), { if (playable.isNotEmpty()) play(playable, playable.indices.random(), true) }, Modifier.weight(1f), icon = YIcons.Shuffle)
                    }
                }
                item(key = "search") { SearchField(query, { query = it }, stringResource(R.string.search), Modifier.padding(bottom = 14.dp)) }
                itemsIndexed(shown, key = { _, t -> t.id }) { i, t ->
                    val shape = when {
                        shown.size == 1 -> RoundedCornerShape(24.dp)
                        i == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        i == shown.lastIndex -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                        else -> RoundedCornerShape(0.dp)
                    }
                    TrackRow(
                        t,
                        cover = if (t.id in covers) vm.offline.cover(t.id) else t.thumb,
                        current = t.id == player.id,
                        playing = t.id == player.id && player.playing,
                        downloaded = t.id in saved,
                        canPlay = ok(t),
                        offline = offlineNow,
                        modifier = Modifier.animateItem().padding(horizontal = 16.dp).clip(shape).background(c.glass),
                        onMenu = { menu = t },
                        onClick = {
                            when {
                                ok(t) -> play(shown, i, player.shuffle)
                                !t.openable -> Notes.say(R.string.big_file_app)
                                else -> Notes.say(R.string.dl_not_here)
                            }
                        },
                    )
                }
            }
        }
    }

    menu?.let { t ->
        Sheet({ menu = null }) {
            Item(
                t.title, sub = t.artist ?: stringResource(R.string.unknown_artist),
                leading = { Artwork(if (t.id in covers) vm.offline.cover(t.id) else t.thumb, Modifier.size(48.dp)) },
            )
            if (ok(t)) SheetAction(YIcons.Play, stringResource(R.string.play), { menu = null; play(listOf(t), 0, false) })
            if (t.id in saved && !downloadAll) {
                SheetAction(YIcons.Trash, stringResource(R.string.dl_one_remove), { menu = null; vm.offline.remove(t.id) })
            } else if (t.id !in saved && t.openable && !offlineNow) {
                SheetAction(YIcons.Download, stringResource(R.string.dl_one), { menu = null; askNotify(); vm.offline.want(t.id) })
            }
            if (!offlineNow) {
                if (t.openable) SheetAction(YIcons.Edit, stringResource(R.string.edit), {
                    menu = null
                    if (t.isMp3) editing = t else Notes.say(R.string.edit_mp3_only)
                })
                SheetAction(YIcons.Telegram, stringResource(R.string.send_tg), { menu = null; vm.sendToTelegram(t) })
                SheetAction(YIcons.Trash, stringResource(R.string.delete), { menu = null; askDelete = t }, color = Danger)
            }
        }
    }
    editing?.let { t -> TagEditor(vm, t) { editing = null } }
    askDelete?.let { t -> Confirm(stringResource(R.string.delete_q), t.title, stringResource(R.string.delete), { vm.deleteSong(t) }, { askDelete = null }) }
    if (downloads) DownloadsSheet(vm, library, saved, downloadAll, progress, askNotify) { downloads = false }
}

/** The download button in the header: an arrow, a ring while songs come down, a tick when all are here. */
@Composable
private fun DownloadButton(all: Boolean, p: DownloadState?, have: Int, total: Int, onClick: () -> Unit) {
    val c = Y.colors
    Box(Modifier.size(42.dp).glass(CircleShape).press(onClick), contentAlignment = Alignment.Center) {
        when {
            p != null && !p.waitingWifi && p.total > 0 -> {
                CircularProgressIndicator({ p.done.toFloat() / p.total }, Modifier.size(30.dp), color = c.a1, trackColor = c.fill, strokeWidth = 2.5.dp)
                Icon(YIcons.Download, null, Modifier.size(14.dp), tint = c.a1)
            }
            all && total > 0 && have >= total -> Box(Modifier.size(28.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                Icon(YIcons.Check, null, Modifier.size(16.dp), tint = Color.White)
            }
            else -> Icon(YIcons.Download, stringResource(R.string.dl_title), Modifier.size(20.dp), tint = if (all) c.a1 else c.fg)
        }
    }
}

/** Music on this phone: download it all (new songs too), only over Wi-Fi or not, and free the space again. */
@Composable
private fun DownloadsSheet(vm: AppViewModel, library: List<DriveFile>, saved: Set<String>, all: Boolean, p: DownloadState?, askNotify: () -> Unit, onDismiss: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val wifiOnly by vm.offline.wifiOnly.collectAsStateWithLifecycle()
    val bytes by produceState(0L, saved) { value = withContext(Dispatchers.IO) { vm.offline.bytes() } }
    var askRemove by remember { mutableStateOf(false) }
    val total = library.count { it.openable }
    val have = library.count { it.openable && it.id in saved }
    Sheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.dl_title), style = MaterialTheme.typography.headlineSmall, color = c.fg)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.dl_status, have, total, formatSize(context, bytes)), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            when {
                p?.waitingWifi == true -> Text(stringResource(R.string.dl_waiting), style = MaterialTheme.typography.bodyMedium, color = c.a1, modifier = Modifier.padding(top = 6.dp))
                p != null && p.total > 0 -> {
                    Text(stringResource(R.string.dl_running, minOf(p.done + 1, p.total), p.total), style = MaterialTheme.typography.bodyMedium, color = c.a1, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator({ p.done.toFloat() / p.total }, Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = c.a1, trackColor = c.fill)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Item(
            stringResource(R.string.dl_all), sub = stringResource(R.string.dl_all_s), icon = YIcons.Download, brush = Gradients.of("tg"),
            trailing = { YSwitch(all) { on -> if (on) askNotify(); vm.offline.setAll(on) } },
        )
        Item(
            stringResource(R.string.dl_wifi), icon = YIcons.Globe, brush = Gradients.of("teal"),
            trailing = { YSwitch(wifiOnly) { vm.offline.setWifiOnly(it) } },
        )
        if (saved.isNotEmpty()) SheetAction(YIcons.Trash, stringResource(R.string.dl_remove), { askRemove = true }, color = Danger)
    }
    if (askRemove) Confirm(stringResource(R.string.dl_remove_q), stringResource(R.string.dl_remove_s), stringResource(R.string.delete), vm.offline::removeAll, { askRemove = false })
}

@Composable
fun YSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = Y.colors
    Switch(
        on, onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = c.a1, checkedBorderColor = c.a1,
            uncheckedThumbColor = Color.White, uncheckedTrackColor = c.fill2, uncheckedBorderColor = c.fill2,
        ),
    )
}

@Composable
private fun TrackRow(
    t: DriveFile,
    cover: Any?,
    current: Boolean,
    playing: Boolean,
    downloaded: Boolean,
    canPlay: Boolean,
    offline: Boolean,
    modifier: Modifier,
    onMenu: () -> Unit,
    onClick: () -> Unit,
) {
    val c = Y.colors
    Row(
        modifier.fillMaxWidth().press(onClick).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).alpha(if (canPlay) 1f else 0.45f), verticalAlignment = Alignment.CenterVertically) {
            Artwork(cover, Modifier.size(48.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = if (current) c.a1 else c.fg,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (downloaded) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                            Icon(YIcons.Download, null, Modifier.size(9.dp), tint = Color.White)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    val sub = when {
                        !t.openable -> stringResource(R.string.too_big_short)
                        offline && !canPlay -> stringResource(R.string.dl_not_here)
                        else -> listOfNotNull(t.artist ?: stringResource(R.string.unknown_artist), t.duration.takeIf { it > 0 }?.let { formatTime(it * 1000) }).joinToString(" · ")
                    }
                    Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
        }
        if (current) {
            Spacer(Modifier.width(10.dp))
            Bars(playing)
        }
        RoundButton(YIcons.More, stringResource(R.string.more), onMenu, size = 38.dp, iconSize = 20.dp, tint = c.muted)
    }
}

/** Three little bars that dance while the song plays. */
@Composable
fun Bars(playing: Boolean, modifier: Modifier = Modifier) {
    val c = Y.colors
    val t = rememberInfiniteTransition(label = "bars")
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        listOf(520, 380, 640).forEach { ms ->
            val h by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "bar")
            Box(Modifier.width(3.dp).fillMaxHeight(if (playing) h else 0.35f).clip(CircleShape).background(c.a1))
        }
    }
}
