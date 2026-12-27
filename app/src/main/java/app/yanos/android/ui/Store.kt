package app.yanos.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yanos.android.R
import app.yanos.android.data.AppInfo
import app.yanos.android.data.Me
import coil3.compose.AsyncImage

val CATEGORIES = listOf("create", "work", "life", "games", "dev", "apps")

fun catName(id: String) = when (id) {
    "create" -> R.string.cat_create; "work" -> R.string.cat_work; "life" -> R.string.cat_life
    "games" -> R.string.cat_games; "dev" -> R.string.cat_dev; else -> R.string.cat_apps
}

/** The App Store tab: the catalogue, and an app's own page over it. */
@Composable
fun StoreScreen(me: Me) {
    val store: StoreModel = viewModel()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val catalog by store.catalog.collectAsStateWithLifecycle()
    BackHandler(open != null) { open = null }
    AnimatedContent(
        open,
        transitionSpec = {
            if (targetState != null) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
            else fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        },
        label = "store",
    ) { slug ->
        val app = slug?.let { s -> catalog?.apps?.firstOrNull { it.slug == s } }
        if (app != null) AppPage(store, app) { open = null }
        else StoreList(store) { open = it.slug }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoreList(store: StoreModel, onPage: (AppInfo) -> Unit) {
    val c = Y.colors
    val lang = currentLang()
    val catalog by store.catalog.collectAsStateWithLifecycle()
    val loading by store.loading.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf("") }
    val apps = catalog?.apps.orEmpty()
    val filtered = remember(apps, query, cat, lang) {
        val q = query.trim()
        apps.filter { a ->
            (cat.isEmpty() || a.category == cat) &&
                (q.isEmpty() || a.name.inLang(lang).contains(q, true) || a.descr.inLang(lang).contains(q, true) || a.slug.contains(q, true))
        }
    }

    PullToRefreshBox(isRefreshing = loading && catalog != null, onRefresh = store::load, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
            item { Header(stringResource(R.string.store), if (catalog != null) pluralStringResource(R.plurals.apps_count, apps.size, apps.size) else null) }
            when {
                catalog == null && failed -> item {
                    EmptyCard(stringResource(R.string.offline_t), stringResource(R.string.offline)) { PrimaryButton(stringResource(R.string.retry), store::load) }
                }
                catalog == null -> item { Box(Modifier.fillMaxWidth().height(260.dp)) { Spinner() } }
                apps.isEmpty() -> item {
                    EmptyCard(stringResource(R.string.apps_empty_t), stringResource(R.string.apps_empty_s), top = { Tile(YIcons.Apps, Gradients.of("violet"), size = 64.dp) })
                }
                else -> {
                    item { SearchField(query, { query = it }, stringResource(R.string.find_app)) }
                    item { Chips(cat) { cat = it } }
                    if (query.isNotBlank() || cat.isNotEmpty()) {
                        if (filtered.isEmpty()) item { EmptyCard(stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_s), top = { Tile(YIcons.Search, Gradients.of("slate"), size = 56.dp) }) }
                        else item { AppList(filtered, store, onPage) }
                    } else {
                        val col = catalog!!.collection.mapNotNull { s -> apps.firstOrNull { it.slug == s } }
                        if (col.isNotEmpty()) {
                            item { SectionTitle(stringResource(R.string.my_collection)) }
                            item { Shelf(col, onPage) }
                        }
                        val featured = apps.filter { it.featured }
                        val newest = apps.sortedByDescending { it.created }.take(1).filter { it !in featured }
                        if (featured.isNotEmpty() || newest.isNotEmpty()) {
                            item {
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(featured, key = { "f" + it.slug }) { Banner(it, stringResource(R.string.featured_app), store, onPage) }
                                    items(newest, key = { "n" + it.slug }) { Banner(it, stringResource(R.string.new_app), store, onPage) }
                                }
                            }
                        }
                        for (k in CATEGORIES) {
                            val inCat = apps.filter { it.category == k }
                            if (inCat.isEmpty()) continue
                            item(key = "cat_$k") { SectionTitle(stringResource(catName(k))) }
                            item(key = "list_$k") { AppList(inCat, store, onPage) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chips(current: String, onSelect: (String) -> Unit) {
    val c = Y.colors
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf("") + CATEGORIES) { k ->
            val on = k == current
            Box(
                Modifier.height(36.dp).clip(CircleShape)
                    .then(if (on) Modifier.background(c.accent) else Modifier.glass(CircleShape))
                    .press({ onSelect(k) }).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(if (k.isEmpty()) R.string.cat_all else catName(k)), color = if (on) Color.White else c.fg, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp))
            }
        }
    }
}

/** The collection as a row of home-screen icons. */
@Composable
private fun Shelf(apps: List<AppInfo>, onPage: (AppInfo) -> Unit) {
    val context = LocalContext.current
    val lang = currentLang()
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(apps, key = { it.slug }) { a ->
            Column(Modifier.width(72.dp).press({ openApp(context, a) }), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(a, 64.dp)
                Spacer(Modifier.height(6.dp))
                Text(a.name.inLang(lang), style = MaterialTheme.typography.labelMedium, color = Y.colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A wide card in the app's colour, for featured and new apps. */
@Composable
private fun Banner(a: AppInfo, kicker: String, store: StoreModel, onPage: (AppInfo) -> Unit) {
    val lang = currentLang()
    Column(
        Modifier.width(300.dp).height(190.dp).clip(Y.panel).background(Gradients.of(a.color)).press({ onPage(a) }).padding(20.dp),
    ) {
        Text(kicker.uppercase(), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FitText(a.name.inLang(lang), MaterialTheme.typography.headlineSmall, Color.White, maxLines = 1, min = 16.sp)
                FitText(a.descr.inLang(lang), MaterialTheme.typography.bodyMedium, Color.White.copy(alpha = 0.85f), maxLines = 2, min = 11.sp)
            }
            Spacer(Modifier.width(12.dp))
            AppIcon(a, 60.dp)
        }
        Spacer(Modifier.weight(1f))
        GetButton(a, store, onBanner = true)
    }
}

@Composable
private fun AppList(apps: List<AppInfo>, store: StoreModel, onPage: (AppInfo) -> Unit) {
    Group {
        apps.forEachIndexed { i, a ->
            if (i > 0) Line(start = 82.dp)
            AppRow(a, store, onPage)
        }
    }
}

@Composable
private fun AppRow(a: AppInfo, store: StoreModel, onPage: (AppInfo) -> Unit) {
    val c = Y.colors
    val lang = currentLang()
    Row(Modifier.fillMaxWidth().press({ onPage(a) }).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(a, 54.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.name.inLang(lang), style = MaterialTheme.typography.titleMedium, color = c.fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (a.private) Icon(YIcons.Lock, stringResource(R.string.private_app), Modifier.padding(start = 6.dp).size(14.dp), tint = c.muted)
            }
            Text(a.descr.inLang(lang).ifBlank { stringResource(catName(a.category)) }, style = MaterialTheme.typography.bodyMedium, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        GetButton(a, store)
    }
}

/** Get puts the app into the collection; once it is there, the button opens it. */
@Composable
private fun GetButton(a: AppInfo, store: StoreModel, onBanner: Boolean = false) {
    val context = LocalContext.current
    val saved = a.saved || store.inCollection(a.slug)
    if (onBanner) {
        Box(
            Modifier.height(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f))
                .press({ if (saved) openApp(context, a) else store.setInCollection(a, true) }).padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(if (saved) R.string.open else R.string.get), color = Color(0xFF16161D), style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)) }
    } else if (saved) {
        Pill(stringResource(R.string.open), { openApp(context, a) }, filled = false)
    } else {
        Pill(stringResource(R.string.get), { store.setInCollection(a, true) })
    }
}

/** An app's page: what it is, its pictures, who made it, and Open. */
@Composable
private fun AppPage(store: StoreModel, a: AppInfo, onBack: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val lang = currentLang()
    val saved = a.saved || store.inCollection(a.slug)
    var askDelete by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { SubHeader("", onBack) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(a, 112.dp)
                Spacer(Modifier.height(16.dp))
                Text(a.name.inLang(lang), style = MaterialTheme.typography.headlineSmall, color = c.fg, textAlign = TextAlign.Center)
                a.credits?.by?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.muted) }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(stringResource(R.string.open), { openApp(context, a) }, Modifier.weight(1f), icon = YIcons.Play)
                    SoftButton(
                        stringResource(if (saved) R.string.in_col else R.string.add_col),
                        { store.setInCollection(a, !saved) },
                        Modifier.weight(1f),
                        icon = if (saved) YIcons.Check else YIcons.Plus,
                    )
                }
            }
        }
        item {
            Row(Modifier.padding(16.dp).fillMaxWidth().glass(Y.card).padding(vertical = 14.dp)) {
                Stat(stringResource(R.string.category), stringResource(catName(a.category)))
                Stat(stringResource(if (a.appVersion != null) R.string.version else R.string.updated), a.appVersion ?: formatDate(a.updated))
                Stat(stringResource(R.string.size), formatSize(context, a.size))
                Stat(stringResource(R.string.works_on), stringResource(when (a.needs) { "desktop" -> R.string.w_desktop; "phone" -> R.string.w_phone; else -> R.string.w_any }))
            }
        }
        if (a.needs == "desktop") item {
            Group { Item(stringResource(R.string.needs_desktop), icon = YIcons.Info, brush = Gradients.of("orange")) }
        }
        if (a.shots.isNotEmpty()) item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(a.shots) { s ->
                    AsyncImage(
                        a.url + s, null,
                        Modifier.height(380.dp).clip(RoundedCornerShape(22.dp)).background(c.fill),
                        contentScale = ContentScale.FillHeight,
                    )
                }
            }
        }
        val about = a.descr.inLang(lang)
        if (about.isNotBlank()) {
            item { SectionTitle(stringResource(R.string.about_app)) }
            item { Text(about, style = MaterialTheme.typography.bodyLarge, color = c.fg, modifier = Modifier.padding(horizontal = 28.dp)) }
        }
        item { SectionTitle(stringResource(R.string.information)) }
        item {
            Group {
                val cr = a.credits
                if (cr?.by != null) { Item(stringResource(R.string.author), sub = cr.by); Line(14.dp) }
                if (cr?.license != null) { Item(stringResource(R.string.license), sub = cr.license); Line(14.dp) }
                if (cr?.source != null && cr.source.startsWith("https://")) {
                    Item(stringResource(R.string.source), sub = cr.source.removePrefix("https://"), trailing = { Icon(YIcons.External, null, Modifier.size(18.dp), tint = c.hint) }, onClick = { openUrl(context, cr.source) })
                    Line(14.dp)
                }
                Item(stringResource(R.string.updated), sub = formatDate(a.updated))
                Line(14.dp)
                Item(stringResource(R.string.in_box), sub = stringResource(R.string.privacy_s), icon = YIcons.Shield, brush = Gradients.of("green"))
            }
        }
        if (a.mine) item {
            Group(Modifier.padding(top = 16.dp)) {
                Item(stringResource(R.string.delete), icon = YIcons.Trash, brush = Gradients.of("red"), color = Danger, onClick = { askDelete = true })
            }
        }
    }
    if (askDelete) Confirm(stringResource(R.string.delete_app_q), a.name.inLang(lang), stringResource(R.string.delete), { store.deleteApp(a, onBack) }, { askDelete = false })
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(label: String, value: String) {
    Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Y.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = Y.colors.fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
