package app.yanos.android.ui

import android.app.Activity
import android.app.Application
import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.yanos.android.R
import app.yanos.android.YanosApp
import app.yanos.android.data.Accent
import app.yanos.android.data.ApiError
import app.yanos.android.data.DriveFile
import app.yanos.android.data.Me
import app.yanos.android.data.SignInError
import app.yanos.android.data.ThemeMode
import app.yanos.android.data.UpdateState
import app.yanos.android.play.PlayerConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Loading : Screen
    data object SignedOut : Screen
    data object Offline : Screen
    data object Banned : Screen
    data class Ready(val me: Me) : Screen
}

enum class Tab { Home, Apps, Drive, Music, Settings }

/** The session: who is signed in, which tab is open, the music library, Telegram, appearance and updates. */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val y = application as YanosApp
    val player = PlayerConnection(application)
    val prefs = y.prefs
    val uploads = y.uploads
    val offline = y.offline
    val retag = y.retag

    /** YanOS can't be reached, so the screens show what the phone saved: the account and the music library. */
    private val _offlineMode = MutableStateFlow(false)
    /** No internet right now, or YanOS can't be reached: the offline bar shows and Music plays what is on the phone. */
    val offlineNow: StateFlow<Boolean> = combine(_offlineMode, offline.online) { m, o -> m || !o }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _offlineMode.value || !offline.online.value)

    private val _screen = MutableStateFlow<Screen>(Screen.Loading)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _tab = MutableStateFlow(Tab.Home)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    /** The page open inside Settings: "" for Settings itself, "dev" or "admin". */
    private val _settingsPage = MutableStateFlow("")
    val settingsPage: StateFlow<String> = _settingsPage.asStateFlow()

    private val _tracks = MutableStateFlow<List<DriveFile>?>(null)
    val tracks: StateFlow<List<DriveFile>?> = _tracks.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _signingIn = MutableStateFlow(false)
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()

    /** True while the person is in Telegram confirming the link. */
    private val _linking = MutableStateFlow(false)
    val linking: StateFlow<Boolean> = _linking.asStateFlow()
    private var linkJob: Job? = null

    private val _update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val update: StateFlow<UpdateState> = _update.asStateFlow()

    val me: Me? get() = (_screen.value as? Screen.Ready)?.me

    init {
        viewModelScope.launch {
            y.auth.user.map { it?.uid }.distinctUntilChanged().collect { uid ->
                if (uid == null) {
                    linkJob?.cancel()
                    _linking.value = false
                    _tracks.value = null
                    y.me = null
                    y.catalog = null
                    _tab.value = Tab.Home
                    _settingsPage.value = ""
                    _screen.value = Screen.SignedOut
                } else {
                    _screen.value = Screen.Loading
                    loadMe()
                }
            }
        }
        viewModelScope.launch { uploads.done.drop(1).collect { _tracks.value?.let { loadMusic() } } }
        viewModelScope.launch { retag.done.drop(1).collect { loadMusic() } }
        // Back online: everything loads again by itself.
        viewModelScope.launch {
            offline.online.drop(1).collect { on ->
                if (on && (_offlineMode.value || _screen.value == Screen.Offline)) loadMe()
                else if (!on && _screen.value is Screen.Ready) _offlineMode.value = true
            }
        }
        if (System.currentTimeMillis() - prefs.lastUpdateCheck > 12 * 3600 * 1000L) checkUpdate(quiet = true)
    }

    fun go(t: Tab) { _tab.value = t }

    fun openSettings(page: String) {
        _settingsPage.value = page
        _tab.value = Tab.Settings
    }

    // ---- account

    fun loadMe() {
        viewModelScope.launch {
            if (_screen.value == Screen.Offline) _screen.value = Screen.Loading
            try {
                val me = y.api.me()
                val wasOffline = _offlineMode.value
                _offlineMode.value = false
                offline.saveMe(me)
                show(me)
                if (wasOffline) loadMusic()
            } catch (e: ApiError) {
                val saved = offline.me()?.takeIf { it.uid == y.auth.user.value?.uid }
                when {
                    e.code == "sign_in" -> y.auth.signOut()
                    e.code == "banned" -> _screen.value = Screen.Banned
                    e.code == "network" && saved != null -> {
                        // No internet: YanOS opens with what the phone kept, and Music plays what is downloaded.
                        _offlineMode.value = true
                        if (_screen.value !is Screen.Ready) show(saved)
                        loadMusic()
                    }
                    _screen.value !is Screen.Ready -> _screen.value = Screen.Offline
                    else -> Notes.fail(e)
                }
            }
        }
    }

    private fun show(me: Me) {
        y.me = me
        _screen.value = if (me.banned) Screen.Banned else Screen.Ready(me)
        if (!me.linked) _tracks.value = null
    }

    fun signIn(activity: Activity) {
        if (_signingIn.value) return
        viewModelScope.launch {
            _signingIn.value = true
            try {
                y.auth.signIn(activity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SignInError) {
                if (e.code == "no_account") Notes.say(R.string.signin_no_account)
                else Notes.plain(getApplication<Application>().getString(R.string.signin_failed) + " · " + e.code)
            } catch (e: Exception) {
                Notes.plain(getApplication<Application>().getString(R.string.signin_failed) + " · " + e.javaClass.simpleName)
            } finally {
                _signingIn.value = false
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            player.stop()
            offline.clear()
            y.auth.signOut()
        }
    }

    // ---- music

    fun loadMusic() {
        if (me?.linked != true) return
        if (offlineNow.value) {
            _tracks.value = offline.library() ?: _tracks.value ?: emptyList()
            return
        }
        viewModelScope.launch {
            _refreshing.value = true
            try {
                val list = y.api.music()
                _tracks.value = list
                offline.saveLibrary(list)
                // New songs come down by themselves when "Download all music" is on; deleted ones leave the phone.
                val ids = list.map { it.id }.toSet()
                offline.saved.value.filter { it !in ids }.forEach(offline::remove)
                if (list.any { it.openable && offline.isWanted(it.id) && offline.song(it.id) == null }) offline.start()
            } catch (e: ApiError) {
                when (e.code) {
                    "link_telegram" -> loadMe()
                    "network" -> { _offlineMode.value = true; offline.library()?.let { _tracks.value = it } }
                    else -> Notes.fail(e)
                }
                if (_tracks.value == null) _tracks.value = emptyList()
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun sendToTelegram(f: DriveFile) {
        viewModelScope.launch {
            try { y.api.sendToTelegram(f.id); Notes.say(R.string.sent_tg) } catch (e: ApiError) { Notes.fail(e) }
        }
    }

    fun deleteSong(f: DriveFile) {
        viewModelScope.launch {
            try {
                y.api.deleteFile(f.id)
                offline.remove(f.id)
                offline.forgetCover(f.id)
                _tracks.value = _tracks.value?.filter { it.id != f.id }
                Notes.say(R.string.deleted)
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    /** Offline, a song plays if it is downloaded, or if the player's cache holds all of it. */
    fun playableOffline(t: DriveFile): Boolean = offline.song(t.id) != null || app.yanos.android.play.Tracks.cached(getApplication(), t.id)

    // ---- Telegram

    /** Asks the API for a one-time Telegram link, hands it to [open], then waits for the person to press Link. */
    fun linkTelegram(open: (String) -> Unit) {
        viewModelScope.launch {
            try {
                open(y.api.telegramLink())
            } catch (e: ApiError) {
                Notes.fail(e)
                return@launch
            }
            linkJob?.cancel()
            linkJob = viewModelScope.launch {
                _linking.value = true
                try {
                    repeat(LINK_CHECKS) {
                        delay(3000)
                        val m = runCatching { y.api.me() }.getOrNull()
                        if (m?.linked == true) {
                            Notes.say(R.string.tg_linked)
                            show(m)
                            return@launch
                        }
                    }
                } finally {
                    _linking.value = false
                }
            }
        }
    }

    /** Back from Telegram: look once, without waiting for the next check. */
    fun checkLink() {
        if (!_linking.value) return
        viewModelScope.launch {
            val m = runCatching { y.api.me() }.getOrNull() ?: return@launch
            if (m.linked && me?.linked != true) {
                linkJob?.cancel()
                Notes.say(R.string.tg_linked)
                show(m)
            }
        }
    }

    fun unlinkTelegram() {
        viewModelScope.launch {
            try {
                y.api.unlinkTelegram()
                player.stop()
                show(y.api.me())
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    // ---- appearance and language

    fun setTheme(t: ThemeMode) = prefs.setTheme(t)
    fun setAccent(a: Accent) = prefs.setAccent(a)

    /** Android 13 and newer switch one app's language; YanOS also remembers it on the account, as the web app does. */
    fun setLanguage(lang: String?) {
        if (Build.VERSION.SDK_INT >= 33) {
            val lm = getApplication<Application>().getSystemService(LocaleManager::class.java)
            lm.applicationLocales = if (lang == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(lang)
        }
        viewModelScope.launch { runCatching { y.api.setLanguage(lang) } }
    }

    // ---- updates

    fun checkUpdate(quiet: Boolean = false) {
        if (_update.value is UpdateState.Checking || _update.value is UpdateState.Downloading) return
        viewModelScope.launch {
            if (!quiet) _update.value = UpdateState.Checking
            try {
                val r = y.updates.check()
                prefs.lastUpdateCheck = System.currentTimeMillis()
                _update.value = if (r != null) UpdateState.Available(r) else if (quiet) UpdateState.Idle else UpdateState.Latest
            } catch (e: Exception) {
                _update.value = UpdateState.Idle
                if (!quiet) Notes.say(R.string.err_network)
            }
        }
    }

    fun installUpdate() {
        val s = _update.value as? UpdateState.Available ?: return
        if (y.updates.needsPermission()) {
            Notes.say(R.string.upd_allow)
            return
        }
        viewModelScope.launch {
            try {
                _update.value = UpdateState.Downloading(s.release, 0f)
                val file = y.updates.download(s.release) { p -> _update.value = UpdateState.Downloading(s.release, p) }
                y.updates.install(file)
            } catch (e: Exception) {
                Notes.say(R.string.upd_failed)
            } finally {
                _update.value = s
            }
        }
    }

    override fun onCleared() {
        player.release()
    }

    private companion object {
        const val LINK_CHECKS = 15 * 60 / 3     // as long as the link code lives
    }
}
