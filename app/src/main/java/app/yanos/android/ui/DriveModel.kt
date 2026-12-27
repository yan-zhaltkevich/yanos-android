package app.yanos.android.ui

import android.app.Application
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.yanos.android.R
import app.yanos.android.YanosApp
import app.yanos.android.data.ApiError
import app.yanos.android.data.DriveFile
import app.yanos.android.data.DriveListing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

/** Drive: where the person is, what is there, and everything they can do with a file or a folder. */
class DriveModel(application: Application) : AndroidViewModel(application) {
    private val y = application as YanosApp
    private val cache = HashMap<String, DriveListing>()

    private val _folder = MutableStateFlow("")
    val folder: StateFlow<String> = _folder.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _listing = MutableStateFlow<DriveListing?>(null)
    val listing: StateFlow<DriveListing?> = _listing.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    /** The file being fetched to open it in another app. */
    private val _opening = MutableStateFlow<String?>(null)
    val opening: StateFlow<String?> = _opening.asStateFlow()

    private var job: Job? = null

    init {
        load()
        viewModelScope.launch { y.uploads.done.drop(1).collect { cache.clear(); load() } }
    }

    fun load() {
        val f = _folder.value
        val q = _query.value.trim()
        job?.cancel()
        job = viewModelScope.launch {
            _loading.value = true
            try {
                val l = y.api.drive(f, q)
                if (q.isEmpty()) cache[f] = l
                _listing.value = l
                _failed.value = false
            } catch (e: ApiError) {
                if (_listing.value == null) _failed.value = true else Notes.fail(e)
            } finally {
                _loading.value = false
            }
        }
    }

    fun go(folder: String) {
        _folder.value = folder
        _query.value = ""
        cache[folder]?.let { _listing.value = it }
        load()
    }

    fun up() = go(_folder.value.substringBeforeLast('/', ""))

    fun search(q: String) {
        if (q == _query.value) return
        _query.value = q
        load()
    }

    private fun act(done: Int? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                done?.let { Notes.say(it) }
                cache.clear()
                load()
            } catch (e: ApiError) {
                Notes.fail(e)
            }
        }
    }

    fun newFolder(name: String) = act { y.api.newFolder(_folder.value, name) }
    fun rename(f: DriveFile, name: String) = act { y.api.changeFile(f.id, name = name) }
    fun move(f: DriveFile, to: String) = act { y.api.changeFile(f.id, folder = clean(to)) }
    fun delete(f: DriveFile) = act(R.string.deleted) { y.api.deleteFile(f.id) }
    fun renameFolder(path: String, name: String) = act { y.api.moveFolder(path, path.substringBeforeLast('/', "").let { if (it.isEmpty()) name else "$it/$name" }) }
    fun moveFolder(path: String, to: String) = act { y.api.moveFolder(path, clean(to).let { if (it.isEmpty()) path.substringAfterLast('/') else it + "/" + path.substringAfterLast('/') }) }
    fun deleteFolder(path: String) = act(R.string.deleted) { y.api.deleteFolder(path) }

    fun sendToTelegram(f: DriveFile) {
        viewModelScope.launch {
            try { y.api.sendToTelegram(f.id); Notes.say(R.string.sent_tg) } catch (e: ApiError) { Notes.fail(e) }
        }
    }

    suspend fun url(f: DriveFile): String? = try {
        val u = y.api.fileUrl(f.id)
        if (u.big) { Notes.say(R.string.big_file_app); null } else u.url
    } catch (e: ApiError) {
        Notes.fail(e)
        null
    }

    /** Saves it to Downloads with the system's download manager (it shows progress in the notifications). */
    fun download(f: DriveFile) {
        viewModelScope.launch {
            val url = url(f) ?: return@launch
            val dm = getApplication<Application>().getSystemService(DownloadManager::class.java)
            dm.enqueue(
                DownloadManager.Request(Uri.parse("$url&dl=1")).setTitle(f.name).setMimeType(f.mime)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, f.name.replace('/', '_')),
            )
            Notes.say(R.string.download_started)
        }
    }

    /** Fetches the file and hands it to the app that opens its kind (a PDF reader, an office app…). */
    fun openElsewhere(context: Context, f: DriveFile) {
        if (_opening.value != null) return
        viewModelScope.launch {
            _opening.value = f.id
            try {
                val url = url(f) ?: return@launch
                val file = withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().cacheDir, "open/${f.id}").apply { mkdirs() }
                    val out = File(dir, f.name.replace('/', '_'))
                    if (!out.exists() || out.length() != f.size) {
                        y.api.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                            if (!r.isSuccessful) throw IOException("${r.code}")
                            r.body!!.byteStream().use { input -> out.outputStream().use { input.copyTo(it) } }
                        }
                    }
                    out
                }
                val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, f.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try {
                    context.startActivity(Intent.createChooser(view, f.name))
                } catch (e: ActivityNotFoundException) {
                    Notes.say(R.string.open_failed)
                }
            } catch (e: IOException) {
                Notes.say(R.string.err_network)
            } finally {
                _opening.value = null
            }
        }
    }

    private fun clean(path: String) = path.trim().trim('/').split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")
}
