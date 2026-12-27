package app.yanos.android.play

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.yanos.android.data.DriveFile
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the screens show about the player. Positions are read on demand (see [position]), not pushed. */
data class PlayerState(
    val connected: Boolean = false,
    val id: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artwork: Uri? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    /** Milliseconds, 0 while unknown. */
    val duration: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
) {
    val active get() = id != null
}

/**
 * The screens' side of the music: a MediaController talking to [PlaybackService]. The service owns the player, so
 * music goes on when the screens are gone, and a reopened app picks up whatever is playing.
 */
class PlayerConnection(context: Context) {
    private val app = context.applicationContext
    private val offline get() = (app as app.yanos.android.YanosApp).offline
    private val future: ListenableFuture<MediaController> =
        MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    init {
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            publish(c)
            pending.forEach { it(c) }
            pending.clear()
        }, ContextCompat.getMainExecutor(app))
    }

    private fun publish(p: Player) {
        val item: MediaItem? = p.currentMediaItem
        val m = item?.mediaMetadata
        _state.value = PlayerState(
            connected = true,
            id = item?.mediaId,
            title = m?.title?.toString(),
            artist = m?.artist?.toString(),
            artwork = offline.coverUri(item?.mediaId) ?: m?.artworkUri,
            playing = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING),
            buffering = p.playbackState == Player.STATE_BUFFERING,
            duration = p.duration.takeIf { it > 0 } ?: m?.durationMs ?: 0,
            shuffle = p.shuffleModeEnabled,
            repeat = p.repeatMode,
        )
    }

    private fun use(block: (MediaController) -> Unit) {
        controller?.let(block) ?: pending.add(block)
    }

    /** Milliseconds into the current song. */
    fun position(): Long = controller?.currentPosition ?: 0

    /** Plays [tracks] from [start]; [can] leaves out what can't play now (offline: what is not on the phone). */
    fun play(tracks: List<DriveFile>, start: Int, shuffle: Boolean = false, can: (DriveFile) -> Boolean = { true }) = use { c ->
        val list = tracks.filter { it.openable && can(it) }
        if (list.isEmpty()) return@use
        val first = tracks.getOrNull(start)?.let { t -> list.indexOfFirst { it.id == t.id } }?.takeIf { it >= 0 } ?: 0
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(list.map { Tracks.item(it, offline.coverUri(it.id)) }, first, 0)
        c.prepare()
        c.play()
    }

    fun toggle() = use { c ->
        if (c.isPlaying) c.pause()
        else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() = use { it.seekToNext() }

    /** Back to the start of the song, or to the previous one in the first seconds (as every player does). */
    fun previous() = use { it.seekToPrevious() }

    fun seekTo(ms: Long) = use { it.seekTo(ms) }

    fun setShuffle(on: Boolean) = use { it.shuffleModeEnabled = on }

    fun cycleRepeat() = use {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Signing out: the music stops and the queue is cleared. */
    fun stop() = use { it.stop(); it.clearMediaItems() }

    fun release() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
        controller = null
    }
}
