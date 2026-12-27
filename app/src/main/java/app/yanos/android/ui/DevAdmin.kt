package app.yanos.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.data.AdminUser
import app.yanos.android.data.AppInfo
import app.yanos.android.data.Me
import kotlinx.coroutines.launch

/** Developer: publish an app from a ZIP on this phone, and the apps you have published. */
@Composable
fun DeveloperPage(me: Me, onBack: () -> Unit) {
    val c = Y.colors
    val store: StoreModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = currentLang()
    val catalog by store.catalog.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf<Draft?>(null) }
    var askDelete by remember { mutableStateOf<AppInfo?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try { draft = store.readZip(context, uri) } catch (e: Exception) { Notes.fail(e) }
        }
    }
    val mine = catalog?.apps.orEmpty().filter { it.mine }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { SubHeader(stringResource(R.string.developer), onBack) }
        item { Text(stringResource(R.string.dev_s), style = MaterialTheme.typography.bodyLarge, color = c.muted, modifier = Modifier.padding(horizontal = 28.dp).padding(bottom = 14.dp)) }
        item {
            Group {
                Item(
                    stringResource(R.string.dev_pick), sub = stringResource(R.string.dev_pick_s), icon = YIcons.Upload, brush = Gradients.of("orange"),
                    onClick = { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                )
            }
        }
        item { SectionTitle(stringResource(R.string.my_apps)) }
        item {
            if (mine.isEmpty()) {
                Group { Item(stringResource(R.string.my_apps_empty), icon = YIcons.Box, brush = Gradients.of("slate")) }
            } else Group {
                mine.forEachIndexed { i, a ->
                    if (i > 0) Line(start = 66.dp)
                    Item(
                        a.name.inLang(lang), sub = a.slug + " · " + formatSize(context, a.size) + (a.appVersion?.let { " · $it" } ?: ""),
                        leading = { AppIcon(a, 38.dp) },
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Pill(stringResource(R.string.open), { openApp(context, a) }, filled = false)
                                RoundButton(YIcons.Trash, stringResource(R.string.delete), { askDelete = a }, size = 36.dp, iconSize = 18.dp, tint = Danger)
                            }
                        },
                    )
                }
            }
        }
        item { SectionTitle(stringResource(R.string.dev_how)) }
        item {
            Group {
                listOf(R.string.dev_1, R.string.dev_2, R.string.dev_3, R.string.dev_4).forEachIndexed { i, s ->
                    if (i > 0) Line(start = 56.dp)
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = c.a1)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(s), style = MaterialTheme.typography.bodyMedium, color = c.fg)
                    }
                }
                Line(start = 14.dp)
                Item(stringResource(R.string.dev_docs), icon = YIcons.Doc, brush = Gradients.of("blue"), onClick = { openUrl(context, Config.APPS_GUIDE_URL) })
            }
        }
    }

    draft?.let { d -> PublishSheet(store, d, lang, { draft = it }) { draft = null } }
    askDelete?.let { a ->
        Confirm(stringResource(R.string.delete_app_q), a.name.inLang(lang), stringResource(R.string.delete), { store.deleteApp(a) }, { askDelete = null })
    }
}

/** What will go to the App Store: the name, words, address, icon, colour and category, all editable. */
@Composable
private fun PublishSheet(store: StoreModel, d: Draft, lang: String, onChange: (Draft) -> Unit, onDismiss: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val busy by store.publishing.collectAsStateWithLifecycle()
    Sheet(onDismiss) {
        Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Text(stringResource(R.string.dev_new), style = MaterialTheme.typography.headlineSmall, color = c.fg)
            Text(pluralStringResource(R.plurals.dev_new_s, d.files.size, d.files.size, formatSize(context, d.size)), style = MaterialTheme.typography.bodyMedium, color = c.muted)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(stringResource(R.string.f_name) + " (RU)", d.nameRu, { onChange(d.copy(nameRu = it)) }, Modifier.weight(1f))
                Field(stringResource(R.string.f_name) + " (EN)", d.nameEn, { onChange(d.copy(nameEn = it)) }, Modifier.weight(1f))
            }
            Field(stringResource(R.string.f_descr), d.descr, { onChange(d.copy(descr = it)) }, singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(stringResource(R.string.f_slug), d.slug, { onChange(d.copy(slug = it.lowercase())) }, Modifier.weight(1f))
                Field(stringResource(R.string.f_icon), d.icon, { onChange(d.copy(icon = it)) }, Modifier.weight(1f), placeholder = d.iconFile ?: "🚀")
            }
            Label(stringResource(R.string.f_color))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Gradients.names) { g ->
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Gradients.of(g))
                            .border(if (g == d.color) 3.dp else 0.dp, if (g == d.color) c.fg else Color.Transparent, CircleShape)
                            .press({ onChange(d.copy(color = g)) }),
                    )
                }
            }
            Label(stringResource(R.string.f_cat))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CATEGORIES) { k ->
                    val on = k == d.category
                    Box(
                        Modifier.height(34.dp).clip(CircleShape).background(if (on) c.accent else SolidColor(c.fill)).press({ onChange(d.copy(category = k)) }).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(catName(k)), color = if (on) Color.White else c.fg, style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.dev_public), style = MaterialTheme.typography.bodySmall, color = c.muted)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.publish), {
                    if (d.nameRu.isBlank() && d.nameEn.isBlank()) Notes.say(R.string.err_no_name)
                    else store.publish(d, lang, onDismiss)
                }, Modifier.weight(1f), icon = YIcons.Upload, busy = busy)
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Y.colors.muted, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true, placeholder: String? = null) {
    val c = Y.colors
    Column(modifier.fillMaxWidth()) {
        Label(label)
        Box(Modifier.fillMaxWidth().clip(Y.control).background(c.fill).padding(horizontal = 12.dp, vertical = 11.dp)) {
            if (value.isEmpty() && placeholder != null) Text(placeholder, color = c.hint, fontSize = 15.sp)
            BasicTextField(
                value, onChange, singleLine = singleLine, minLines = if (singleLine) 1 else 3,
                textStyle = TextStyle(color = c.fg, fontSize = 15.sp), cursorBrush = SolidColor(c.a1), modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** admin+: everyone who signed in, and every app, with the switches the web app has. */
@Composable
fun AdminPage(onBack: () -> Unit) {
    val c = Y.colors
    val store: StoreModel = viewModel()
    val context = LocalContext.current
    val lang = currentLang()
    val users by store.users.collectAsStateWithLifecycle()
    val apps by store.allApps.collectAsStateWithLifecycle()
    var part by rememberSaveable { mutableStateOf(0) }
    var block by remember { mutableStateOf<AdminUser?>(null) }
    var appMenu by remember { mutableStateOf<AppInfo?>(null) }
    var askDelete by remember { mutableStateOf<AppInfo?>(null) }
    LaunchedEffect(part) { if (part == 0 && users == null) store.loadUsers() else if (part == 1 && apps == null) store.loadAdminApps() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { SubHeader("Admin+", onBack) }
        item { Segmented(listOf(stringResource(R.string.users), stringResource(R.string.apps)), part, { part = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) }
        if (part == 0) {
            val list = users
            if (list == null) item { Box(Modifier.fillMaxWidth().height(200.dp)) { Spinner() } }
            else item {
                Group {
                    list.forEachIndexed { i, u ->
                        if (i > 0) Line(start = 66.dp)
                        val sub = listOfNotNull(
                            u.email,
                            stringResource(R.string.seen) + " " + formatDate(u.seen),
                            if (u.telegram) "Telegram" else null,
                            if (u.files > 0) pluralStringResource(R.plurals.n_files, u.files, u.files) else null,
                            if (u.apps > 0) pluralStringResource(R.plurals.n_apps, u.apps, u.apps) else null,
                        ).joinToString(" · ")
                        Item(
                            u.name ?: u.email ?: u.uid, sub = sub,
                            color = if (u.banned) c.muted else c.fg,
                            leading = { Avatar(u.photo, u.name, Modifier.size(38.dp)) },
                            trailing = {
                                if (u.banned) Pill(stringResource(R.string.unblock), { store.setBanned(u, false) }, filled = false)
                                else Pill(stringResource(R.string.block), { block = u }, filled = false, color = Danger)
                            },
                        )
                    }
                }
            }
        } else {
            val list = apps
            if (list == null) item { Box(Modifier.fillMaxWidth().height(200.dp)) { Spinner() } }
            else item {
                Group {
                    list.forEachIndexed { i, a ->
                        if (i > 0) Line(start = 66.dp)
                        val flags = listOfNotNull(
                            if (a.featured) stringResource(R.string.featured_app) else null,
                            if (a.hidden) stringResource(R.string.hidden) else null,
                            if (a.private) stringResource(R.string.private_app) else null,
                        )
                        Item(
                            a.name.inLang(lang), sub = (listOf(a.slug, a.by.orEmpty()).filter { it.isNotBlank() } + flags).joinToString(" · "),
                            color = if (a.hidden) c.muted else c.fg,
                            leading = { AppIcon(a, 38.dp) },
                            trailing = { RoundButton(YIcons.More, stringResource(R.string.more), { appMenu = a }, size = 36.dp, iconSize = 20.dp, tint = c.muted) },
                        )
                    }
                }
            }
        }
    }

    block?.let { u ->
        Prompt(stringResource(R.string.block_q), "", stringResource(R.string.block), { store.setBanned(u, true, it) }, { block = null }, hint = stringResource(R.string.block_s))
    }
    appMenu?.let { a ->
        Sheet({ appMenu = null }) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 44.dp)
                Spacer(Modifier.width(14.dp))
                Text(a.name.inLang(lang), style = MaterialTheme.typography.titleLarge, color = c.fg)
            }
            SheetAction(YIcons.Play, stringResource(R.string.open), { appMenu = null; openApp(context, a) })
            SheetAction(YIcons.Star, stringResource(R.string.feature) + if (a.featured) " ✓" else "", { appMenu = null; store.changeApp(a, featured = !a.featured) })
            SheetAction(if (a.hidden) YIcons.Eye else YIcons.EyeOff, stringResource(if (a.hidden) R.string.show else R.string.hide), { appMenu = null; store.changeApp(a, hidden = !a.hidden) })
            SheetAction(YIcons.Trash, stringResource(R.string.delete), { appMenu = null; askDelete = a }, color = Danger)
        }
    }
    askDelete?.let { a ->
        Confirm(stringResource(R.string.delete_app_q), a.name.inLang(lang), stringResource(R.string.delete), { store.deleteApp(a) }, { askDelete = null })
    }
}
