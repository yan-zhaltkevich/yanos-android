package app.yanos.android.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yanos.android.R
import app.yanos.android.data.Me
import app.yanos.android.data.UploadState
import app.yanos.android.play.PlayerState
import kotlinx.coroutines.delay

/** Signed in: the five tabs, with the tab bar, the player and uploads floating over them. */
@Composable
fun Shell(vm: AppViewModel, me: Me) {
    val tab by vm.tab.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val upload by vm.uploads.state.collectAsStateWithLifecycle()
    val offline by vm.offlineNow.collectAsStateWithLifecycle()
    val covers by vm.offline.coverIds.collectAsStateWithLifecycle()
    // A cover found inside the file while the song plays shows at once.
    val shownPlayer = if (player.id != null && player.id in covers) player.copy(artwork = vm.offline.coverUri(player.id)) else player
    var nowPlaying by rememberSaveable { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val space = nav + 84.dp + (if (player.active) 72.dp else 0.dp) + (if (upload != null) 60.dp else 0.dp) + (if (offline) 50.dp else 0.dp)

    BackHandler(tab != Tab.Home) { vm.go(Tab.Home) }

    val haze = rememberHazeState()

    CompositionLocalProvider(LocalBottomSpace provides space, LocalHaze provides haze) {
        Box(Modifier.fillMaxSize()) {
          // Everything a tab draws, with the colour field under it, is what the floating bars blur.
          Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Backdrop()
            AnimatedContent(
                tab,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                label = "tab",
            ) { t ->
                holder.SaveableStateProvider(t.name) {
                    when (t) {
                        Tab.Home -> HomeScreen(vm, me, offline, onOpenPlayer = { nowPlaying = true })
                        Tab.Apps -> if (offline) OfflineTab(vm, stringResource(R.string.store)) else StoreScreen(me)
                        Tab.Drive -> if (offline) OfflineTab(vm, stringResource(R.string.drive)) else if (me.linked) DriveScreen(vm) else TelegramGate(vm, stringResource(R.string.drive))
                        Tab.Music -> if (me.linked) MusicTab(vm, me) else TelegramGate(vm, stringResource(R.string.music))
                        Tab.Settings -> SettingsScreen(vm, me)
                    }
                }
            }

          }

            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(offline, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { OfflineBar() }
                AnimatedVisibility(upload != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    upload?.let { UploadBar(it) }
                }
                AnimatedVisibility(player.active, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    MiniPlayer(shownPlayer, vm.player::position, vm.player::toggle, vm.player::next) { nowPlaying = true }
                }
                TabBar(tab, vm::go)
            }
        }
    }

    if (nowPlaying && player.active) {
        NowPlayingSheet(
            p = shownPlayer,
            position = vm.player::position,
            onDismiss = { nowPlaying = false },
            onToggle = vm.player::toggle,
            onPrevious = vm.player::previous,
            onNext = vm.player::next,
            onSeek = vm.player::seekTo,
            onShuffle = vm.player::setShuffle,
            onRepeat = vm.player::cycleRepeat,
        )
    }
}

private class TabItem(val tab: Tab, val icon: ImageVector, val label: Int)

private val TABS = listOf(
    TabItem(Tab.Home, YIcons.Home, R.string.home),
    TabItem(Tab.Apps, YIcons.Apps, R.string.apps),
    TabItem(Tab.Drive, YIcons.Drive, R.string.drive),
    TabItem(Tab.Music, YIcons.Music, R.string.music),
    TabItem(Tab.Settings, YIcons.Gear, R.string.tab_settings),
)

@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    val c = Y.colors
    Row(Modifier.fillMaxWidth().height(66.dp).frosted(RoundedCornerShape(26.dp)).padding(horizontal = 6.dp)) {
        for (t in TABS) {
            val on = t.tab == current
            val tint by animateColorAsState(if (on) c.a1 else c.muted, label = "tab")
            val bg by animateColorAsState(if (on) c.fill else androidx.compose.ui.graphics.Color.Transparent, label = "tabbg")
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = 7.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                    .press({ onSelect(t.tab) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(t.icon, null, Modifier.size(23.dp), tint = tint)
                Spacer(Modifier.height(3.dp))
                Text(stringResource(t.label), fontSize = 11.sp, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun MiniPlayer(p: PlayerState, position: () -> Long, onToggle: () -> Unit, onNext: () -> Unit, onOpen: () -> Unit) {
    val c = Y.colors
    val pos by produceState(0L, p.id, p.playing) {
        while (true) { value = position(); delay(500) }
    }
    Box(Modifier.fillMaxWidth().frosted(RoundedCornerShape(22.dp)).press(onOpen)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(p.artwork, Modifier.size(46.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = c.fg)
                Text(p.artist ?: stringResource(R.string.unknown_artist), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            if (p.buffering) CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(20.dp), color = c.a1, strokeWidth = 2.dp)
            else RoundButton(if (p.playing) YIcons.Pause else YIcons.Play, stringResource(if (p.playing) R.string.pause else R.string.play), onToggle)
            RoundButton(YIcons.Next, stringResource(R.string.next), onNext)
        }
        if (p.duration > 0) {
            Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp).fillMaxWidth().height(2.dp).clip(CircleShape).background(c.fill)) {
                Box(Modifier.fillMaxWidth((pos.toFloat() / p.duration).coerceIn(0f, 1f)).fillMaxHeight().background(c.accent))
            }
        }
    }
}

/** "Uploading 2 of 5" with a bar, while files go to Telegram. */
@Composable
private fun UploadBar(u: UploadState) {
    val c = Y.colors
    Column(Modifier.fillMaxWidth().frosted(RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(YIcons.Upload, null, Modifier.size(18.dp), tint = c.a1)
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(R.string.uploading) + " · " + (if (u.total > 1) "${u.index + 1}/${u.total} · " else "") + u.name,
                style = MaterialTheme.typography.bodyMedium, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.fill)) {
            Box(Modifier.fillMaxWidth(u.progress.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(c.accent))
        }
    }
}

/** Opens a link in the app that handles it (Telegram for t.me, the browser for the rest). */
fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Notes.say(R.string.open_failed)
    }
}

/** Drive and Music before Telegram is linked: what it gives, and the button. */
@Composable
private fun TelegramGate(vm: AppViewModel, title: String) {
    val context = LocalContext.current
    val linking by vm.linking.collectAsStateWithLifecycle()
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { Header(title) }
        item { TelegramCard(linking) { vm.linkTelegram { openUrl(context, it) } } }
    }
}

/** No internet: said once, quietly, above the tab bar. */
@Composable
private fun OfflineBar() {
    val c = Y.colors
    Row(
        Modifier.fillMaxWidth().frosted(RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(YIcons.Cloud, null, Modifier.size(18.dp), tint = c.muted)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.offline_bar), style = MaterialTheme.typography.bodyMedium, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Drive and the App Store need the internet; Music doesn't, so this points there. */
@Composable
private fun OfflineTab(vm: AppViewModel, title: String) {
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { Header(title) }
        item {
            EmptyCard(stringResource(R.string.offline_t), stringResource(R.string.offline_tab_s), top = { Tile(YIcons.Cloud, Gradients.of("slate"), size = 60.dp) }) {
                PrimaryButton(stringResource(R.string.open_music), { vm.go(Tab.Music) }, icon = YIcons.Music)
            }
        }
    }
}
