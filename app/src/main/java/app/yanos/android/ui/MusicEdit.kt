package app.yanos.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yanos.android.R
import app.yanos.android.data.DriveFile
import app.yanos.android.data.Id3
import app.yanos.android.data.Tags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * A song's details, written into its MP3 file: title, artist, album, year, genre, track number and the cover.
 * Saving puts the new file in YanOS and Telegram in place of the old one (see Retag).
 */
@Composable
fun TagEditor(vm: AppViewModel, f: DriveFile, onDismiss: () -> Unit) {
    val c = Y.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy by vm.retag.busy.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf<Pair<File, Tags>?>(null) }
    LaunchedEffect(f.id) {
        try {
            loaded = vm.retag.open(f)
        } catch (e: Exception) {
            Notes.fail(e)
            onDismiss()
        }
    }
    val tags = loaded?.second
    var title by remember(tags) { mutableStateOf(tags?.title?.ifEmpty { f.title } ?: "") }
    var artist by remember(tags) { mutableStateOf(tags?.artist?.ifEmpty { f.artist.orEmpty() } ?: "") }
    var album by remember(tags) { mutableStateOf(tags?.album.orEmpty()) }
    var year by remember(tags) { mutableStateOf(tags?.year.orEmpty()) }
    var genre by remember(tags) { mutableStateOf(tags?.genre.orEmpty()) }
    var track by remember(tags) { mutableStateOf(tags?.track.orEmpty()) }
    /** Id3.KEEP: the cover in the file stays; null: no cover; other bytes: a new JPEG. */
    var cover by remember(tags) { mutableStateOf<ByteArray?>(Id3.KEEP) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { coverFrom(context, uri)?.let { cover = it } }
    }

    Sheet(onDismiss) {
        Column(Modifier.heightIn(max = 700.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Text(stringResource(R.string.edit_t), style = MaterialTheme.typography.headlineSmall, color = c.fg)
            if (tags == null) {
                Row(Modifier.padding(vertical = 40.dp).fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = c.a1, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.edit_loading), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                return@Column
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shown = when {
                    cover === Id3.KEEP -> tags.cover
                    else -> cover
                }
                CoverPreview(shown, fallback = if (cover === Id3.KEEP) vm.offline.cover(f.id) ?: f.thumb else null)
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(stringResource(R.string.cover_pick), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                    val hasCover = cover !== Id3.KEEP || tags.cover != null || vm.offline.cover(f.id) != null || f.thumb != null
                    if (cover != null && hasCover) {
                        Pill(stringResource(R.string.cover_remove), { cover = null }, filled = false, color = Danger)
                    }
                }
            }
            LabeledField(stringResource(R.string.tag_title), title, { title = it })
            LabeledField(stringResource(R.string.tag_artist), artist, { artist = it })
            LabeledField(stringResource(R.string.tag_album), album, { album = it })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledField(stringResource(R.string.tag_year), year, { year = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f))
                LabeledField(stringResource(R.string.tag_track), track, { track = it.filter { ch -> ch.isDigit() || ch == '/' }.take(7) }, Modifier.weight(1f))
            }
            LabeledField(stringResource(R.string.tag_genre), genre, { genre = it })
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.edit_note), style = MaterialTheme.typography.bodySmall, color = c.muted)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
                PrimaryButton(
                    stringResource(if (busy == f.id) R.string.saving else R.string.save),
                    {
                        val after = Tags(title.trim(), artist.trim(), album.trim(), year.trim(), genre.trim(), track.trim(), cover, "image/jpeg")
                        val before = tags
                        // What the form showed at first (a missing title shows the song's name): saving that changes nothing.
                        val shownFirst = Tags(
                            before.title.ifEmpty { f.title }.trim(), before.artist.ifEmpty { f.artist.orEmpty() }.trim(),
                            before.album.trim(), before.year.trim(), before.genre.trim(), before.track.trim(),
                        )
                        val unchanged = cover === Id3.KEEP && after.copy(cover = null) == shownFirst
                        if (unchanged) onDismiss()
                        else vm.retag.save(f, loaded!!.first, before, after) { fresh -> if (fresh != null) onDismiss() }
                    },
                    Modifier.weight(1f),
                    busy = busy == f.id,
                )
            }
        }
    }
}

@Composable
private fun CoverPreview(bytes: ByteArray?, fallback: Any?) {
    val c = Y.colors
    val bitmap = remember(bytes) { bytes?.takeIf { it.isNotEmpty() }?.let { small(it) }?.asImageBitmap() }
    Box(Modifier.size(112.dp).clip(RoundedCornerShape(20.dp)).background(c.fill), contentAlignment = Alignment.Center) {
        when {
            bitmap != null -> Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            fallback != null -> Artwork(fallback, Modifier.fillMaxSize(), corner = 20.dp)
            else -> Text(stringResource(R.string.cover_none), style = MaterialTheme.typography.labelMedium, color = c.muted)
        }
    }
}

/** A cover small enough to show (the one in a file can be a few megabytes). */
private fun small(bytes: ByteArray): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var s = 1
    while (o.outWidth / (s * 2) >= 300) s *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
}

/** A picture from the gallery as a cover: at most 1000 px, JPEG. */
private suspend fun coverFrom(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            val k = minOf(1f, 1000f / maxOf(info.size.width, info.size.height))
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }.getOrNull()
}
