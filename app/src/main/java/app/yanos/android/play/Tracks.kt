package app.yanos.android.play

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import app.yanos.android.data.Api
import app.yanos.android.data.DriveFile
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * How a song gets from Telegram to the speaker.
 *
 * The queue holds yanos://track/<id>, not real links: a queue of a thousand songs costs no thousand API calls.
 * Right before a song loads, the resolver asks the API for a signed link (kept for four hours, as the web app does)
 * and ExoPlayer streams it with range requests. What was played stays in a disk cache keyed by the song's id, so
 * playing it again needs no network, even though its signed link changes every hour.
 */
@OptIn(UnstableApi::class)
object Tracks {
    private const val SCHEME = "yanos"
    private const val CACHE_BYTES = 1024L * 1024 * 1024
    private const val LINK_LIFE_MS = 4 * 3600 * 1000L

    fun uri(id: String): Uri = "$SCHEME://track/$id".toUri()

    /** [cover] is the cover on the phone, when there is one: it shows in the notification without the internet. */
    fun item(t: DriveFile, cover: Uri? = null): MediaItem = MediaItem.Builder()
        .setMediaId(t.id)
        .setUri(uri(t.id))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.artist)
                .setAlbumTitle("YanOS")
                .setArtworkUri(cover ?: t.thumb?.toUri())
                .setDurationMs(if (t.duration > 0) t.duration * 1000 else null)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(t.openable)
                .setIsBrowsable(false)
                .build(),
        )
        .build()

    /** A controller sends only ids and metadata to the session; the session puts the address back. */
    fun restore(item: MediaItem): MediaItem =
        if (item.localConfiguration != null) item else item.buildUpon().setUri(uri(item.mediaId)).build()

    // ---- signed links

    private class Link(val url: String, val big: Boolean, val until: Long)
    private val links = ConcurrentHashMap<String, Link>()

    fun forget(id: String) { links.remove(id) }

    private fun link(api: Api, id: String): Link {
        links[id]?.takeIf { it.until > System.currentTimeMillis() }?.let { return it }
        val r = try {
            runBlocking { api.fileUrl(id) }        // the loader thread: blocking here is what it is for
        } catch (e: Exception) {
            throw IOException("YanOS did not give a link for $id", e)
        }
        return Link(r.url, r.big, System.currentTimeMillis() + LINK_LIFE_MS).also { links[id] = it }
    }

    // ---- data source

    @Volatile private var cache: SimpleCache? = null

    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "music"),
            LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        ).also { cache = it }
    }

    private fun resolving(api: Api): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Api.USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
        return ResolvingDataSource.Factory(http) { spec ->
            val id = spec.uri.takeIf { it.scheme == SCHEME }?.lastPathSegment
            if (id == null) spec
            else {
                val l = link(api, id)
                if (l.big) throw TooBig(id)
                spec.withUri(l.url.toUri())
            }
        }
    }

    /**
     * What the player reads from: the copy on the phone when the song is downloaded ([local]), else the cache, and the
     * network only for what the cache does not have.
     */
    fun dataSourceFactory(context: Context, api: Api, local: (String) -> File?): DataSource.Factory {
        val streamed = CacheDataSource.Factory()
            .setCache(cache(context.applicationContext))
            .setUpstreamDataSourceFactory(resolving(api))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory { LocalFirst(local, streamed.createDataSource()) }
    }

    /** For downloading a song: what is cached is read from the cache, the rest from the network, and nothing is cached twice. */
    fun downloadSource(context: Context, api: Api): DataSource = CacheDataSource.Factory()
        .setCache(cache(context.applicationContext))
        .setUpstreamDataSourceFactory(resolving(api))
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        .createDataSource()

    private fun key(id: String) = uri(id).toString()

    /** Once a song is on the phone, its copy in the cache only takes space. */
    fun dropFromCache(context: Context, id: String) {
        runCatching { cache(context.applicationContext).removeResource(key(id)) }
    }

    /** The whole song is in the cache, so it plays without the internet even though it is not downloaded. */
    fun cached(context: Context, id: String): Boolean = runCatching {
        val c = cache(context.applicationContext)
        val len = ContentMetadata.getContentLength(c.getContentMetadata(key(id)))
        len > 0 && c.getCachedBytes(key(id), 0, len) >= len
    }.getOrDefault(false)

    /** Opens the file on the phone when there is one, and the streamed source otherwise. */
    private class LocalFirst(private val local: (String) -> File?, private val streamed: DataSource) : DataSource {
        private val file = FileDataSource()
        private var current: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            file.addTransferListener(transferListener)
            streamed.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val id = dataSpec.uri.takeIf { it.scheme == SCHEME }?.lastPathSegment
            val f = id?.let(local)
            return if (f != null) {
                current = file
                file.open(dataSpec.withUri(Uri.fromFile(f)))
            } else {
                current = streamed
                streamed.open(dataSpec)
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = current!!.read(buffer, offset, length)
        override fun getUri(): Uri? = current?.uri
        override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()
        override fun close() {
            try { current?.close() } finally { current = null }
        }
    }

    /** Over 20 MB and not in pieces: Telegram will not hand it to a bot. */
    class TooBig(id: String) : IOException("track $id is over 20 MB")
}
