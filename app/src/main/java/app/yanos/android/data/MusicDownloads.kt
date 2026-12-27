package app.yanos.android.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.yanos.android.R
import app.yanos.android.YanosApp
import app.yanos.android.play.Tracks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Brings the wanted songs onto the phone, one after another, and lets go of the ones that left the library.
 *
 * A song is read through the player's own cache first, so a song already played costs no data again. The cache copy
 * is dropped once the song is on the phone, so it is never stored twice. If the work is stopped (no Wi-Fi any more,
 * the phone needs the memory), WorkManager starts it again later and it carries on where it was.
 */
@OptIn(UnstableApi::class)
class MusicDownloads(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val y = context.applicationContext as YanosApp
    private val offline get() = y.offline

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val library = try {
            y.api.music().also { offline.saveLibrary(it) }
        } catch (e: ApiError) {
            if (e.code == "network") return@withContext Result.retry()
            offline.library() ?: return@withContext Result.failure()
        }
        val ids = library.map { it.id }.toSet()
        // A song deleted from YanOS goes from the phone too.
        for (id in offline.saved.value - ids) offline.remove(id)

        val todo = library.filter { it.openable && offline.isWanted(it.id) && offline.song(it.id) == null }
        val total = library.count { it.openable && offline.isWanted(it.id) }
        var done = total - todo.size
        offline.report(DownloadState(done, total))
        if (todo.isNotEmpty()) runCatching { setForeground(info(done, total)) }   // not allowed from the background on new Android: then it simply runs

        for (f in todo) {
            if (isStopped) break
            try {
                fetch(f)
                done++
                offline.report(DownloadState(done, total))
                runCatching { setForeground(info(done, total)) }
            } catch (e: Exception) {
                offline.partFile(f.id).delete()
                if (isStopped) break
                // One bad song does not stop the rest; it is tried again on the next run.
            }
        }
        offline.report(null)
        if (isStopped || done < total) Result.retry() else Result.success()
    }

    private fun fetch(f: DriveFile) {
        val part = offline.partFile(f.id)
        val source = Tracks.downloadSource(applicationContext, y.api)
        try {
            source.open(DataSpec(Tracks.uri(f.id)))
            part.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (!isStopped) {
                    val n = source.read(buf, 0, buf.size)
                    if (n == C.RESULT_END_OF_INPUT) break
                    out.write(buf, 0, n)
                }
            }
        } finally {
            source.close()
        }
        if (isStopped) { part.delete(); return }
        offline.finish(f.id, part)
        Tracks.dropFromCache(applicationContext, f.id)
        if (offline.cover(f.id) == null) saveCover(f)
    }

    /** The cover inside the file, or else the preview Telegram made. */
    private fun saveCover(f: DriveFile) {
        val file = offline.song(f.id) ?: return
        val art = runCatching {
            MediaMetadataRetriever().run {
                try { setDataSource(file.path); embeddedPicture } finally { release() }
            }
        }.getOrNull()
        if (art != null) { runCatching { offline.saveCover(f.id, art) }; return }
        val thumb = f.thumb ?: return
        runCatching {
            y.api.http.newCall(Request.Builder().url(thumb).build()).execute().use { r ->
                if (r.isSuccessful) r.body?.bytes()?.let { offline.saveCover(f.id, it) }
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val p = offline.progress.value
        return info(p?.done ?: 0, p?.total ?: 0)
    }

    private fun info(done: Int, total: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, applicationContext.getString(R.string.dl_channel), NotificationManager.IMPORTANCE_LOW))
        }
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(applicationContext.getString(R.string.dl_notif))
            .setContentText(applicationContext.getString(R.string.dl_running, minOf(done + 1, total), total))
            .setProgress(total, done, total == 0)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return ForegroundInfo(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private companion object {
        const val CHANNEL = "music-downloads"
        const val NOTE_ID = 7301
    }
}
