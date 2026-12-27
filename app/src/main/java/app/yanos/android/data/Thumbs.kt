package app.yanos.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Telegram's preview for a song: a JPEG of at most 320 px and 200 KB, made from the cover in the file. */
object Thumbs {
    private const val SIDE = 320
    private const val MAX = 200 * 1024

    fun from(cover: ByteArray?): ByteArray? {
        if (cover == null || cover.isEmpty()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(cover, 0, cover.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (o.outWidth / (sample * 2) >= SIDE && o.outHeight / (sample * 2) >= SIDE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(cover, 0, cover.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val k = minOf(1f, SIDE.toFloat() / maxOf(bmp.width, bmp.height))
        val small = if (k < 1f) Bitmap.createScaledBitmap(bmp, maxOf(1, (bmp.width * k).toInt()), maxOf(1, (bmp.height * k).toInt()), true) else bmp
        for (q in intArrayOf(88, 75, 60, 45)) {
            val out = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= MAX) return out.toByteArray()
        }
        return null
    }

    /** The cover inside a song the person picked on the phone, as a preview. */
    fun fromSong(context: Context, uri: Uri): ByteArray? = runCatching {
        MediaMetadataRetriever().run {
            try {
                setDataSource(context, uri)
                embeddedPicture
            } finally {
                release()
            }
        }
    }.getOrNull()?.let(::from)
}
