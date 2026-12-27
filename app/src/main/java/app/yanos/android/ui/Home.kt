package app.yanos.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.data.AppInfo
import app.yanos.android.data.Me
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Home: a greeting, what is playing, Drive, the person's apps, and what YanOS has to offer. */
@Composable
fun HomeScreen(vm: AppViewModel, me: Me, offline: Boolean, onOpenPlayer: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val store: StoreModel = viewModel()
    val catalog by store.catalog.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val linking by vm.linking.collectAsStateWithLifecycle()
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val hello = stringResource(when { hour < 5 -> R.string.night; hour < 12 -> R.string.morning; hour < 18 -> R.string.day; else -> R.string.evening })
    val col = catalog?.let { cat -> cat.collection.mapNotNull { s -> cat.apps.firstOrNull { it.slug == s } } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        listOfNotNull(hello, me.firstName).joinToString(", "),
                        style = MaterialTheme.typography.headlineLarge, color = c.fg, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(DateFormat.getDateInstance(DateFormat.FULL).format(Date()), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                Avatar(me.photo, me.name, Modifier.size(44.dp).press({ vm.go(Tab.Settings) }))
            }
        }

        if (!me.linked) {
            item {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Y.panel).background(Gradients.of("tg")).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.home_tg_t), style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.home_tg_s), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.92f))
                                .press({ vm.linkTelegram { openUrl(context, it) } }).padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(if (linking) R.string.tg_waiting else R.string.tg_link), color = Color(0xFF1B4FD8), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Icon(YIcons.Telegram, null, Modifier.size(52.dp), tint = Color.White.copy(alpha = 0.9f))
                }
            }
        } else if (offline) {
            item {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        Modifier.weight(1f),
                        kicker = stringResource(if (player.active) (if (player.playing) R.string.now_playing else R.string.paused) else R.string.music),
                        title = if (player.active) player.title.orEmpty() else stringResource(R.string.music_home_empty),
                        sub = if (player.active) player.artist ?: stringResource(R.string.unknown_artist) else stringResource(R.string.music_home_hint),
                        top = {
                            if (player.active) Artwork(vm.offline.coverUri(player.id) ?: player.artwork, Modifier.size(44.dp), corner = 12.dp)
                            else Tile(YIcons.Music, Gradients.of("pink"), size = 44.dp)
                        },
                        onClick = { if (player.active) onOpenPlayer() else vm.go(Tab.Music) },
                    )
                    Card(
                        Modifier.weight(1f),
                        kicker = stringResource(R.string.offline_t),
                        title = stringResource(R.string.dl_title),
                        sub = stringResource(R.string.offline_tab_s),
                        top = { Tile(YIcons.Cloud, Gradients.of("slate"), size = 44.dp) },
                        onClick = { vm.go(Tab.Music) },
                    )
                }
            }
        } else {
            item {
                val drive: DriveModel = viewModel()
                val listing by drive.listing.collectAsStateWithLifecycle()
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        Modifier.weight(1f),
                        kicker = stringResource(if (player.active) (if (player.playing) R.string.now_playing else R.string.paused) else R.string.music),
                        title = if (player.active) player.title.orEmpty() else stringResource(R.string.music_home_empty),
                        sub = if (player.active) player.artist ?: stringResource(R.string.unknown_artist) else stringResource(R.string.music_home_hint),
                        top = {
                            if (player.active) Artwork(player.artwork, Modifier.size(44.dp), corner = 12.dp)
                            else Tile(YIcons.Music, Gradients.of("pink"), size = 44.dp)
                        },
                        onClick = { if (player.active) onOpenPlayer() else vm.go(Tab.Music) },
                    )
                    Card(
                        Modifier.weight(1f),
                        kicker = stringResource(R.string.drive),
                        title = listing?.let { pluralStringResource(R.plurals.n_files, it.count, it.count) } ?: "…",
                        sub = listing?.let { formatSize(context, it.bytes) + " · " + stringResource(R.string.drive_free) } ?: stringResource(R.string.drive_free),
                        top = { Tile(YIcons.Drive, Gradients.of("tg"), size = 44.dp) },
                        onClick = { vm.go(Tab.Drive) },
                    )
                }
            }
        }

        if (!offline || col != null) item { SectionTitle(stringResource(R.string.my_collection)) }
        if (!offline || col != null) item {
            when {
                col == null -> Box(Modifier.fillMaxWidth().height(110.dp)) { Spinner() }
                col.isEmpty() -> Group {
                    Item(stringResource(R.string.col_empty_t), sub = stringResource(R.string.col_empty_s), icon = YIcons.Apps, brush = Gradients.of("violet"), onClick = { vm.go(Tab.Apps) })
                }
                else -> Grid(col) { vm.go(Tab.Apps) }
            }
        }

        item { SectionTitle(stringResource(R.string.featured)) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Feature(Gradients.of("tg"), YIcons.Drive, R.string.f_drive_k, R.string.f_drive_t, R.string.f_drive_s) { vm.go(Tab.Drive) } }
                item { Feature(Gradients.of("violet"), YIcons.Apps, R.string.f_store_k, R.string.f_store_t, R.string.f_store_s) { vm.go(Tab.Apps) } }
                item { Feature(Gradients.of("orange"), YIcons.Code, R.string.f_dev_k, R.string.f_dev_t, R.string.f_dev_s) { vm.openSettings("dev") } }
                item { Feature(Gradients.of("night"), YIcons.GitHub, R.string.f_src_k, R.string.f_src_t, R.string.f_src_s) { openUrl(context, Config.YANOS_REPO_URL) } }
            }
        }
    }
}

@Composable
private fun Card(modifier: Modifier, kicker: String, title: String, sub: String, top: @Composable () -> Unit, onClick: () -> Unit) {
    val c = Y.colors
    Column(modifier.height(164.dp).glass(Y.panel).press(onClick).padding(16.dp)) {
        top()
        Spacer(Modifier.height(12.dp))
        Text(kicker, style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        FitText(title, MaterialTheme.typography.titleMedium, c.fg, maxLines = 1, min = 13.sp)
        FitText(sub, MaterialTheme.typography.bodySmall, c.muted, maxLines = 2, min = 10.sp, modifier = Modifier.weight(1f))
    }
}

/** The collection as an icon grid, four across, with Add at the end. */
@Composable
private fun Grid(apps: List<AppInfo>, onAdd: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val lang = currentLang()
    val cells: List<AppInfo?> = apps + listOf(null)
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(Y.panel).padding(vertical = 14.dp, horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (row in cells.chunked(4)) {
            Row(Modifier.fillMaxWidth()) {
                for (a in row) {
                    Column(
                        Modifier.weight(1f).press({ if (a != null) openApp(context, a) else onAdd() }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (a != null) AppIcon(a, 60.dp)
                        else Box(Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)).background(c.fill), contentAlignment = Alignment.Center) {
                            Icon(YIcons.Plus, null, Modifier.size(26.dp), tint = c.a1)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            a?.name?.inLang(lang) ?: stringResource(R.string.add_more),
                            style = MaterialTheme.typography.labelMedium, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Feature(brush: Brush, icon: androidx.compose.ui.graphics.vector.ImageVector, kicker: Int, title: Int, text: Int, onClick: () -> Unit) {
    // One frame for every card, whatever the language: the words shrink to fit it, not the other way round.
    Column(Modifier.width(264.dp).height(216.dp).clip(Y.panel).background(brush).press(onClick).padding(20.dp)) {
        Icon(icon, null, Modifier.size(32.dp), tint = Color.White)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(kicker).uppercase(), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        FitText(stringResource(title), MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), Color.White, maxLines = 2, min = 15.sp)
        Spacer(Modifier.height(6.dp))
        FitText(stringResource(text), MaterialTheme.typography.bodyMedium, Color.White.copy(alpha = 0.85f), maxLines = 4, min = 11.sp, modifier = Modifier.weight(1f))
    }
}
