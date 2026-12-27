package app.yanos.android.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import app.yanos.android.R
import app.yanos.android.play.Tracks
import app.yanos.android.ui.Notes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

/**
 * Changing a song's details in the MP3 file itself.
 *
 * The API can rename a file but not change what is inside it, so an edited song goes up as a new file (Telegram reads
 * the new title, artist and cover from it) and the old one is deleted, in YanOS and in the Telegram chat. A copy on the
 * phone moves along, so a downloaded song stays downloaded.
 */
@OptIn(UnstableApi::class)
class Retag(private val context: Context, private val api: Api, private val offline: Offline) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir get() = File(context.cacheDir, "edit").apply { mkdirs() }

    private val _busy = MutableStateFlow<String?>(null)
    /** The id of the song being saved. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _done = MutableStateFlow(0)
    /** Goes up by one after every saved song, so Music loads again. */
    val done: StateFlow<Int> = _done.asStateFlow()

    /** The file to edit (the copy on the phone, or a fresh one through the player's cache) and what its tag says. */
    suspend fun open(f: DriveFile): Pair<File, Tags> = withContext(Dispatchers.IO) {
        val file = offline.song(f.id) ?: fetch(f)
        file to Id3.read(file)
    }

    private fun fetch(f: DriveFile): File {
        val out = File(dir, f.id)
        if (out.exists() && out.length() == f.size) return out
        val part = File(dir, f.id + ".part")
        val src = Tracks.downloadSource(context, api)
        try {
            src.open(DataSpec(Tracks.uri(f.id)))
            part.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = src.read(buf, 0, buf.size)
                    if (n == C.RESULT_END_OF_INPUT) break
                    o.write(buf, 0, n)
                }
            }
        } finally {
            src.close()
        }
        part.renameTo(out)
        return out
    }

    fun save(f: DriveFile, file: File, before: Tags, after: Tags, done: (DriveFile?) -> Unit) {
        if (_busy.value != null) return
        scope.launch {
            _busy.value = f.id
            var fresh: DriveFile? = null
            val out = File(dir, f.id + ".new.mp3")
            try {
                // A cover that is only Telegram's preview (or only on the phone) goes into the file, so it is not lost.
                val known = if (after.cover === Id3.KEEP && before.cover == null) knownCover(f) else null
                val written = if (known != null) after.copy(cover = known) else after
                Id3.write(file, out, written)
                if (out.length() > 50L * 1024 * 1024) throw ApiError("too_big", 413)
                val cover = when {
                    written.cover == null -> null
                    written.cover === Id3.KEEP -> before.cover ?: offline.cover(f.id)?.readBytes()
                    else -> written.cover
                }
                // The same file, new bytes: it keeps its id and its place, and Telegram gets the cover as its preview.
                fresh = api.replace(f.id, newName(f, before, after), "audio/mpeg", out.asRequestBody("audio/mpeg".toMediaType()), Thumbs.from(cover))
                // The player must not play the old bytes from its cache, or its old link.
                Tracks.dropFromCache(context, f.id)
                Tracks.forget(f.id)
                if (offline.song(f.id) != null) offline.adopt(f.id, out)
                if (cover != null) runCatching { offline.saveCover(f.id, cover) } else offline.forgetCover(f.id)
                Notes.say(R.string.saved_song)
                _done.value++
            } catch (e: ApiError) {
                Notes.fail(e)
            } catch (e: Exception) {
                Notes.say(R.string.err_failed)
            } finally {
                out.delete()
                File(dir, f.id).delete()
                _busy.value = null
                withContext(Dispatchers.Main) { done(fresh) }
            }
        }
    }

    /** The cover the song shows now without one in its file: the copy on the phone, or Telegram's preview. */
    private fun knownCover(f: DriveFile): ByteArray? {
        offline.cover(f.id)?.let { return it.readBytes() }
        val url = f.thumb ?: return null
        return runCatching {
            api.http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
        }.getOrNull()
    }

    /** "Artist - Title.mp3" follows the new words when the old name was made of the old ones; any other name stays. */
    private fun newName(f: DriveFile, before: Tags, after: Tags): String {
        val base = f.name.substringBeforeLast('.')
        val made = setOf(listOf(before.artist, before.title).filter { it.isNotBlank() }.joinToString(" - "), before.title, f.title)
        if (base !in made || after.title.isBlank()) return f.name
        val name = listOf(after.artist, after.title).filter { it.isNotBlank() }.joinToString(" - ")
        return name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim() + ".mp3"
    }
}
