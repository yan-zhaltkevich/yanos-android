package app.yanos.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** How far a download of the music is. */
data class DownloadState(val done: Int, val total: Int, val waitingWifi: Boolean = false)

/**
 * Music on the phone, for when there is no internet, the way Spotify keeps a playlist.
 *
 * Downloaded songs live in the app's own storage (files/offline/music/<id>), their covers next to them, and the last
 * music library and account as JSON, so Music opens and plays with no network at all. A downloaded song never goes
 * through the network again: the player reads the file. Downloads run in WorkManager (see [MusicDownloads]), only
 * over Wi-Fi unless the person allows mobile data.
 */
class Offline(private val context: Context) {
    private val sp = context.getSharedPreferences("offline", Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "offline")
    private val songs = File(root, "music").apply { mkdirs() }
    private val covers = File(root, "covers").apply { mkdirs() }
    private val libraryFile = File(root, "library.json")
    private val meFile = File(root, "me.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** "Download all music" is on: new songs come down by themselves too. */
    private val _all = MutableStateFlow(sp.getBoolean("all", false))
    val all: StateFlow<Boolean> = _all.asStateFlow()

    private val _wifiOnly = MutableStateFlow(sp.getBoolean("wifi", true))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    /** Songs asked for one by one, on top of "all". */
    private val wanted: MutableSet<String> = sp.getStringSet("wanted", emptySet())!!.toMutableSet()

    private val _saved = MutableStateFlow(songs.list().orEmpty().filter { !it.endsWith(".part") }.toSet())
    /** Ids of the songs that are fully on the phone. */
    val saved: StateFlow<Set<String>> = _saved.asStateFlow()

    private val _covers = MutableStateFlow(covers.list().orEmpty().map { it.removeSuffix(".jpg") }.toSet())
    /** Ids of the songs whose cover is on the phone (from the file itself, or Telegram's preview). */
    val coverIds: StateFlow<Set<String>> = _covers.asStateFlow()

    private val _progress = MutableStateFlow<DownloadState?>(null)
    /** While songs are downloading; null when nothing is going on. */
    val progress: StateFlow<DownloadState?> = _progress.asStateFlow()

    private val _online = MutableStateFlow(true)
    /** Whether the phone has a working internet connection right now. */
    val online: StateFlow<Boolean> = _online.asStateFlow()

    init { watchNetwork() }

    // ---- what is on the phone

    fun song(id: String): File? = File(songs, id).takeIf { id in _saved.value && it.exists() }
    fun cover(id: String): File? = File(covers, "$id.jpg").takeIf { id in _covers.value }
    fun coverUri(id: String?): Uri? = id?.let(::cover)?.let(Uri::fromFile)
    fun bytes(): Long = songs.listFiles().orEmpty().sumOf { it.length() }

    fun isWanted(id: String) = _all.value || id in wanted
    fun wantedIds(): Set<String> = wanted.toSet()

    internal fun partFile(id: String) = File(songs, "$id.part")

    internal fun finish(id: String, part: File) {
        val f = File(songs, id)
        if (part.renameTo(f)) _saved.update { it + id }
    }

    /** Puts a finished copy in place: after an edit, the new file is already on the phone. */
    fun adopt(id: String, file: File) {
        val f = File(songs, id)
        file.copyTo(f, overwrite = true)
        _saved.update { it + id }
    }

    fun remove(id: String) {
        File(songs, id).delete()
        partFile(id).delete()
        _saved.update { it - id }
        if (wanted.remove(id)) saveWanted()
    }

    fun forgetCover(id: String) {
        File(covers, "$id.jpg").delete()
        _covers.update { it - id }
    }

    /** A cover, made small (600 px) and saved as JPEG; [onlyIfMissing] for covers found while a song plays. */
    fun saveCover(id: String, bytes: ByteArray, onlyIfMissing: Boolean = false) {
        if (onlyIfMissing && id in _covers.value) return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 600 && bounds.outHeight / (sample * 2) >= 600) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val scale = minOf(1f, 600f / maxOf(bmp.width, bmp.height))
        val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val tmp = File(covers, "$id.tmp")
        tmp.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        tmp.renameTo(File(covers, "$id.jpg"))
        _covers.update { it + id }
    }

    fun saveCoverLater(id: String, bytes: ByteArray) {
        if (id in _covers.value) return
        scope.launch { runCatching { saveCover(id, bytes, onlyIfMissing = true) } }
    }

    // ---- the library and the account, for offline

    fun saveLibrary(list: List<DriveFile>) {
        scope.launch {
            val tmp = File(root, "library.tmp")
            tmp.writeText(JSONArray(list.map { it.toJson() }).toString())
            tmp.renameTo(libraryFile)
        }
    }

    fun library(): List<DriveFile>? = runCatching { DriveFile.list(JSONArray(libraryFile.readText())) }.getOrNull()

    fun saveMe(me: Me) { scope.launch { meFile.writeText(me.toJson().toString()) } }

    fun me(): Me? = runCatching { Me.from(JSONObject(meFile.readText())) }.getOrNull()

    /** Signing out: nothing of this person stays on the phone. */
    fun clear() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        songs.listFiles()?.forEach { it.delete() }
        covers.listFiles()?.forEach { it.delete() }
        libraryFile.delete()
        meFile.delete()
        wanted.clear()
        saveWanted()
        setAllFlag(false)
        _saved.value = emptySet()
        _covers.value = emptySet()
        _progress.value = null
    }

    // ---- downloading

    fun setAll(on: Boolean) {
        setAllFlag(on)
        if (on) start(replace = true)
    }

    private fun setAllFlag(on: Boolean) {
        _all.value = on
        sp.edit().putBoolean("all", on).apply()
    }

    fun setWifiOnly(on: Boolean) {
        _wifiOnly.value = on
        sp.edit().putBoolean("wifi", on).apply()
        if (_all.value || wanted.isNotEmpty()) start(replace = true)
    }

    fun want(id: String) {
        if (wanted.add(id)) saveWanted()
        start(replace = false)
    }

    /** Removes every downloaded song and turns "Download all music" off. */
    fun removeAll() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        setAllFlag(false)
        wanted.clear()
        saveWanted()
        songs.listFiles()?.forEach { it.delete() }
        _saved.value = emptySet()
        _progress.value = null
    }

    /** Runs the download for what is wanted and not yet here (new songs, when "all" is on). */
    fun start(replace: Boolean = false) {
        if (!_all.value && wanted.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<MusicDownloads>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (_wifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
        if (_wifiOnly.value && !unmetered()) _progress.value = DownloadState(_saved.value.size, _progress.value?.total ?: 0, waitingWifi = true)
    }

    internal fun report(s: DownloadState?) { _progress.value = s }

    private fun saveWanted() { sp.edit().putStringSet("wanted", wanted.toSet()).apply() }

    private fun unmetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun watchNetwork() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        fun usable(c: NetworkCapabilities?) = c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        _online.value = usable(cm.getNetworkCapabilities(cm.activeNetwork))
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { _online.value = usable(caps) }
            override fun onLost(network: Network) { _online.value = false }
        })
    }

    companion object {
        const val WORK = "music-offline"
    }
}
