package app.yanos.android.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.yanos.android.R
import app.yanos.android.ui.Notes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source

/** Where an upload is: which file of how many, and how far along all of them are (0 to 1). */
data class UploadState(val index: Int, val total: Int, val name: String, val progress: Float)

/**
 * Files from the phone to Telegram, through the API. It runs for the whole app, not for a screen, so leaving Drive
 * doesn't stop it. Files over 50 MB are refused before they are sent: a bot can't send more than that.
 */
class Uploads(private val context: Context, private val api: Api) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<UploadState?>(null)
    val state: StateFlow<UploadState?> = _state.asStateFlow()

    /** Goes up by one after every batch, so the screens know to load again. */
    private val _done = MutableStateFlow(0)
    val done: StateFlow<Int> = _done.asStateFlow()

    private class Picked(val uri: Uri, val name: String, val size: Long, val mime: String)

    fun start(uris: List<Uri>, folder: String, music: Boolean) {
        if (uris.isEmpty() || _state.value != null) return
        scope.launch {
            val all = uris.mapNotNull(::describe)
            val tooBig = all.filter { it.size > MAX }
            if (tooBig.isNotEmpty()) Notes.say(R.string.too_big_50, app.yanos.android.Config.BOT)
            val files = all.filter { it.size in 1..MAX }
            var ok = 0
            files.forEachIndexed { i, f ->
                _state.value = UploadState(i, files.size, f.name, i.toFloat() / files.size)
                try {
                    // A song's own cover goes along as Telegram's preview, so it shows in YanOS and in the chat.
                    val cover = if (music && f.mime.startsWith("audio/")) Thumbs.fromSong(context, f.uri) else null
                    api.upload(music, folder, f.name, f.mime, body(f) { p -> _state.value = UploadState(i, files.size, f.name, (i + p) / files.size) }, cover)
                    ok++
                } catch (e: Exception) {
                    Notes.plain(f.name + ": " + Notes.errorText(context, (e as? ApiError)?.code ?: "failed"))
                }
            }
            _state.value = null
            if (ok > 0) {
                Notes.count(R.plurals.uploaded, ok)
                _done.value++
            }
        }
    }

    private fun describe(uri: Uri): Picked? {
        val r = context.contentResolver
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        r.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { name = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        if (size < 0) return null
        return Picked(uri, name, size, r.getType(uri) ?: "application/octet-stream")
    }

    private fun body(f: Picked, progress: (Float) -> Unit) = object : RequestBody() {
        override fun contentType(): MediaType? = f.mime.toMediaTypeOrNull()
        override fun contentLength() = f.size
        override fun writeTo(sink: BufferedSink) {
            val input = context.contentResolver.openInputStream(f.uri) ?: throw java.io.IOException("can't read ${f.name}")
            input.source().use { src ->
                var sent = 0L
                val buf = okio.Buffer()
                while (true) {
                    val n = src.read(buf, 64 * 1024)
                    if (n == -1L) break
                    sink.write(buf, n)
                    sent += n
                    progress((sent.toFloat() / f.size).coerceIn(0f, 1f))
                }
            }
        }
    }

    private companion object {
        const val MAX = 50L * 1024 * 1024
    }
}
