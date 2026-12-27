package app.yanos.android.ui

import android.app.LocaleManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yanos.android.BuildConfig
import app.yanos.android.Config
import app.yanos.android.R
import app.yanos.android.data.Accent
import app.yanos.android.data.Me
import app.yanos.android.data.ThemeMode
import app.yanos.android.data.UpdateState

val LANG_NAMES = linkedMapOf(
    "en" to "English", "ru" to "Русский", "uk" to "Українська", "pl" to "Polski", "de" to "Deutsch", "es" to "Español", "zh" to "简体中文",
)

/** Settings, and the pages it opens: Developer and admin+. */
@Composable
fun SettingsScreen(vm: AppViewModel, me: Me) {
    val page by vm.settingsPage.collectAsStateWithLifecycle()
    BackHandler(page.isNotEmpty()) { vm.openSettings("") }
    AnimatedContent(
        page,
        transitionSpec = {
            if (targetState.isNotEmpty()) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
            else fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
        },
        label = "settings",
    ) { p ->
        when (p) {
            "dev" -> DeveloperPage(me) { vm.openSettings("") }
            "admin" -> AdminPage { vm.openSettings("") }
            else -> SettingsMain(vm, me, vm::openSettings)
        }
    }
}

@Composable
private fun SettingsMain(vm: AppViewModel, me: Me, open: (String) -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val theme by vm.prefs.theme.collectAsStateWithLifecycle()
    val accent by vm.prefs.accent.collectAsStateWithLifecycle()
    val linking by vm.linking.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    var askUnlink by remember { mutableStateOf(false) }
    var pickLang by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding()) {
        item { Header(stringResource(R.string.settings)) }

        item {
            Group {
                Item(
                    me.name ?: me.email.orEmpty(),
                    sub = me.email,
                    leading = { Avatar(me.photo, me.name, Modifier.size(52.dp)) },
                    trailing = { Pill(stringResource(R.string.signout), vm::signOut, filled = false, color = Danger) },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.storage)) }
        item {
            Group {
                Item(
                    "Telegram",
                    sub = if (me.linked) stringResource(R.string.tg_on, me.telegram.orEmpty()) else if (linking) stringResource(R.string.tg_waiting) else stringResource(R.string.tg_off),
                    icon = YIcons.Telegram,
                    brush = Gradients.of("tg"),
                    trailing = {
                        when {
                            me.linked -> Pill(stringResource(R.string.unlink), { askUnlink = true }, filled = false, color = Danger)
                            linking -> CircularProgressIndicator(Modifier.size(20.dp), color = c.a1, strokeWidth = 2.dp)
                            else -> Pill(stringResource(R.string.connect), { vm.linkTelegram { openUrl(context, it) } })
                        }
                    },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.appearance)) }
        item {
            Group {
                Column(Modifier.padding(14.dp)) {
                    val modes = listOf(ThemeMode.Light, ThemeMode.Dark, ThemeMode.Auto)
                    Segmented(
                        listOf(stringResource(R.string.light), stringResource(R.string.dark), stringResource(R.string.auto)),
                        modes.indexOf(theme),
                        { vm.setTheme(modes[it]) },
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.accent), style = MaterialTheme.typography.bodyLarge, color = c.fg, modifier = Modifier.weight(1f))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (a in Accent.entries) Swatch(a, a == accent) { vm.setAccent(a) }
                        }
                    }
                }
            }
        }

        item { SectionTitle(stringResource(R.string.general)) }
        item {
            Group {
                Item(
                    stringResource(R.string.language),
                    sub = LANG_NAMES[chosenLang(context) ?: currentLang()],
                    icon = YIcons.Globe, brush = Gradients.of("indigo"),
                    onClick = if (Build.VERSION.SDK_INT >= 33) ({ pickLang = true }) else null,
                )
                Line()
                Item(stringResource(R.string.developer), sub = stringResource(R.string.developer_s), icon = YIcons.Code, brush = Gradients.of("orange"), onClick = { open("dev") })
                if (me.admin) {
                    Line()
                    Item("Admin+", sub = stringResource(R.string.admin_s), icon = YIcons.Shield, brush = Gradients.of("red"), onClick = { open("admin") })
                }
            }
        }

        item { SectionTitle(stringResource(R.string.updates)) }
        item {
            Group {
                val sub = when (val u = update) {
                    UpdateState.Idle -> stringResource(R.string.upd_auto_app)
                    UpdateState.Checking -> stringResource(R.string.upd_checking)
                    UpdateState.Latest -> stringResource(R.string.upd_latest)
                    is UpdateState.Available -> stringResource(R.string.upd_new, u.release.version)
                    is UpdateState.Downloading -> stringResource(R.string.upd_downloading) + " " + (u.progress * 100).toInt() + "%"
                }
                Item(
                    "YanOS " + BuildConfig.VERSION_NAME,
                    sub = sub,
                    leading = { LogoMark(34.dp) },
                    trailing = {
                        when (update) {
                            is UpdateState.Available -> Pill(stringResource(R.string.update_now), vm::installUpdate)
                            UpdateState.Checking, is UpdateState.Downloading -> CircularProgressIndicator(Modifier.size(20.dp), color = c.a1, strokeWidth = 2.dp)
                            else -> Pill(stringResource(R.string.check), { vm.checkUpdate() }, filled = false)
                        }
                    },
                )
                (update as? UpdateState.Available)?.release?.let { r ->
                    Line()
                    Item(stringResource(R.string.upd_open_github), icon = YIcons.GitHub, brush = Gradients.of("night"), onClick = { openUrl(context, r.page) })
                }
            }
        }

        item { SectionTitle(stringResource(R.string.about)) }
        item {
            Group {
                Item(stringResource(R.string.source), sub = stringResource(R.string.source_s), icon = YIcons.GitHub, brush = Gradients.of("night"), onClick = { openUrl(context, Config.YANOS_REPO_URL) })
                Line()
                Item(stringResource(R.string.suggest), sub = stringResource(R.string.suggest_s), icon = YIcons.Heart, brush = Gradients.of("pink"), onClick = { openUrl(context, Config.YANOS_REPO_URL + "/issues") })
                Line()
                Item(stringResource(R.string.site), sub = Config.SITE.removePrefix("https://"), icon = YIcons.Globe, brush = Gradients.of("teal"), onClick = { openUrl(context, Config.SITE) })
            }
        }
        item {
            Text(
                "YanOS ${BuildConfig.VERSION_NAME} · MIT",
                style = MaterialTheme.typography.bodySmall, color = c.hint, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
            )
        }
    }

    if (askUnlink) {
        Confirm(stringResource(R.string.unlink_q), stringResource(R.string.unlink_s), stringResource(R.string.unlink), vm::unlinkTelegram, { askUnlink = false })
    }
    if (pickLang) {
        Sheet({ pickLang = false }) {
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleLarge, color = c.fg, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            val chosen = chosenLang(context)
            LangRow(stringResource(R.string.auto), chosen == null) { pickLang = false; vm.setLanguage(null) }
            for ((code, name) in LANG_NAMES) LangRow(name, chosen == code) { pickLang = false; vm.setLanguage(code) }
        }
    }
}

/** The language picked for YanOS alone (Android 13 and newer), or null when it follows the phone. */
private fun chosenLang(context: android.content.Context): String? {
    if (Build.VERSION.SDK_INT < 33) return null
    val l = context.getSystemService(LocaleManager::class.java).applicationLocales
    return if (l.isEmpty) null else langOf(l[0])
}

@Composable
private fun LangRow(name: String, on: Boolean, onClick: () -> Unit) {
    val c = Y.colors
    Row(Modifier.fillMaxWidth().press(onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyLarge, color = c.fg, modifier = Modifier.weight(1f))
        if (on) Icon(YIcons.Check, null, Modifier.size(20.dp), tint = c.a1)
    }
}

@Composable
private fun Swatch(a: Accent, on: Boolean, onClick: () -> Unit) {
    val c = Y.colors
    val (from, to) = if (a == Accent.Blue && c.dark) 0xFF5B82FF to 0xFF9D7BFF else a.from to a.to
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(from), Color(to))))
            .border(if (on) 3.dp else 0.dp, if (on) c.solid else Color.Transparent, CircleShape)
            .press(onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(YIcons.Check, null, Modifier.size(15.dp), tint = Color.White)
    }
}

/** A page's title with a back button, for pages opened from a tab. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassButton(YIcons.Back, stringResource(R.string.close), onBack)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Y.colors.fg, modifier = Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}
