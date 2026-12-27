package app.yanos.android.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

/** What a song says about itself inside its MP3 file. Empty strings mean "not set". */
data class Tags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val genre: String = "",
    val track: String = "",
    /** The front cover as it is stored in the file (JPEG or PNG), or null. */
    val cover: ByteArray? = null,
    val coverMime: String = "image/jpeg",
) {
    override fun equals(other: Any?) = other is Tags && title == other.title && artist == other.artist && album == other.album &&
        year == other.year && genre == other.genre && track == other.track && cover.contentEquals(other.cover)
    override fun hashCode() = listOf(title, artist, album, year, genre, track).hashCode() * 31 + (cover?.contentHashCode() ?: 0)
}

/**
 * Reads and writes the ID3 tag of an MP3 file, the label at its start that players and Telegram read: title, artist,
 * album, year, genre, track number and the cover.
 *
 * Writing keeps everything else the tag holds (lyrics, comments, other pictures' frames when the cover is kept), in the
 * tag's own version (2.3 or 2.4; a 2.2 tag or none becomes 2.3), and the audio itself byte for byte. The old ID3v1 tag at
 * the very end is dropped, so no reader picks the old words from it.
 */
object Id3 {
    private class Frame(val id: String, val flags: Int, val data: ByteArray)
    private class Tag(val major: Int, val frames: List<Frame>, val audioStart: Long)

    /** Frames this editor writes itself; all others are kept as they were. */
    private val MANAGED = setOf("TIT2", "TPE1", "TALB", "TYER", "TDRC", "TCON", "TRCK", "APIC")
    private val V22 = mapOf("TT2" to "TIT2", "TP1" to "TPE1", "TAL" to "TALB", "TYE" to "TYER", "TCO" to "TCON", "TRK" to "TRCK", "PIC" to "APIC")

    fun read(file: File): Tags {
        val tag = parse(file)
        val text = { id: String -> tag?.frames?.firstOrNull { it.id == id }?.let { textOf(it.data) }.orEmpty() }
        var t = Tags(
            title = text("TIT2"), artist = text("TPE1"), album = text("TALB"),
            year = text("TDRC").ifEmpty { text("TYER") }.take(4), genre = genreName(text("TCON")), track = text("TRCK"),
        )
        val pics = tag?.frames?.filter { it.id == "APIC" }.orEmpty().mapNotNull { picture(it.data, tag!!.major) }
        val front = pics.firstOrNull { it.third == 3 } ?: pics.firstOrNull()
        if (front != null) t = t.copy(cover = front.second, coverMime = front.first)
        if (t.title.isEmpty() && t.artist.isEmpty()) v1(file)?.let { (title, artist, album, year) ->
            t = t.copy(title = title, artist = artist, album = t.album.ifEmpty { album }, year = t.year.ifEmpty { year })
        }
        return t
    }

    /** Writes [src] with the [tags] into [dst]. */
    fun write(src: File, dst: File, tags: Tags) {
        val old = parse(src)
        val major = if (old?.major == 4) 4 else 3
        val frames = ArrayList<Frame>()
        if (old != null && old.major >= 3) frames += old.frames.filter { it.id !in MANAGED || (it.id == "APIC" && tags.cover != null && tags.cover === KEEP) }
        if (old != null && tags.cover === KEEP) {
            // The cover stays exactly as it was (a 2.2 picture is written anew below).
            if (old.major < 3) old.frames.firstOrNull { it.id == "APIC" }?.let { f ->
                picture(f.data, old.major)?.let { (mime, data, _) -> frames += apic(mime, data) }
            }
        }
        fun put(id: String, value: String) { if (value.isNotBlank()) frames += Frame(id, 0, textFrame(value.trim())) }
        put("TIT2", tags.title)
        put("TPE1", tags.artist)
        put("TALB", tags.album)
        put(if (major == 4) "TDRC" else "TYER", tags.year)
        put("TCON", tags.genre)
        put("TRCK", tags.track)
        if (tags.cover != null && tags.cover !== KEEP) frames += apic(tags.coverMime, tags.cover)

        val body = ByteArrayOutputStream()
        for (f in frames) {
            body.write(f.id.toByteArray(Charsets.ISO_8859_1))
            body.write(if (major == 4) syncsafe(f.data.size) else int32(f.data.size))
            body.write(byteArrayOf((f.flags shr 8).toByte(), f.flags.toByte()))
            body.write(f.data)
        }
        body.write(ByteArray(PADDING))
        val size = body.size()

        RandomAccessFile(src, "r").use { input ->
            var end = input.length()
            if (end >= 128) {
                input.seek(end - 128)
                val b = ByteArray(3)
                input.readFully(b)
                if (String(b, Charsets.ISO_8859_1) == "TAG") end -= 128
            }
            dst.outputStream().buffered().use { out ->
                out.write("ID3".toByteArray(Charsets.ISO_8859_1))
                out.write(byteArrayOf(major.toByte(), 0, 0))
                out.write(syncsafe(size))
                body.writeTo(out)
                input.seek(old?.audioStart ?: 0)
                var left = end - (old?.audioStart ?: 0)
                val buf = ByteArray(64 * 1024)
                while (left > 0) {
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
        }
    }

    /** Pass as [Tags.cover] to leave the cover in the file untouched. */
    val KEEP = ByteArray(0)

    // ---- reading the tag

    private fun parse(file: File): Tag? = RandomAccessFile(file, "r").use { f ->
        if (f.length() < 10) return null
        val head = ByteArray(10)
        f.readFully(head)
        if (head[0] != 'I'.code.toByte() || head[1] != 'D'.code.toByte() || head[2] != '3'.code.toByte()) return null
        val major = head[3].toInt()
        if (major !in 2..4) return null
        val flags = head[5].toInt() and 0xFF
        val size = unsyncsafe(head, 6)
        if (size <= 0 || size > f.length()) return null
        var data = ByteArray(size)
        f.readFully(data)
        val footer = if (major == 4 && flags and 0x10 != 0) 10 else 0
        if (major < 4 && flags and 0x80 != 0) data = deunsync(data)

        var p = 0
        if (flags and 0x40 != 0 && major >= 3) {        // an extended header: skipped
            p = if (major == 4) unsyncsafe(data, 0) else 4 + int32(data, 0)
        }
        val frames = ArrayList<Frame>()
        val idLen = if (major == 2) 3 else 4
        val headLen = if (major == 2) 6 else 10
        while (p + headLen <= data.size) {
            if (data[p].toInt() == 0) break            // padding
            val id = String(data, p, idLen, Charsets.ISO_8859_1)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) break
            var len = when (major) {
                2 -> ((data[p + 3].toInt() and 0xFF) shl 16) or ((data[p + 4].toInt() and 0xFF) shl 8) or (data[p + 5].toInt() and 0xFF)
                3 -> int32(data, p + 4)
                else -> unsyncsafe(data, p + 4).let { ss ->
                    // Some writers put plain sizes in 2.4 tags; take the one after which a frame (or the end) follows.
                    val plain = int32(data, p + 4)
                    if (ss != plain && !frameAt(data, p + headLen + ss) && frameAt(data, p + headLen + plain)) plain else ss
                }
            }
            val fflags = if (major == 2) 0 else ((data[p + 8].toInt() and 0xFF) shl 8) or (data[p + 9].toInt() and 0xFF)
            if (len < 0 || p + headLen + len > data.size) break
            var body = data.copyOfRange(p + headLen, p + headLen + len)
            val name = if (major == 2) V22[id] ?: id else id
            p += headLen + len
            if (major == 2 && name == id) continue    // a 2.2 frame we do not know: dropped, 2.3 has no place for it
            frames += Frame(name, fflags, body)
            if (major == 4 && name in MANAGED) {
                // For reading only: undo the 2.4 frame's own unsynchronisation and length indicator.
                if (fflags and 0x0002 != 0) body = deunsync(body)
                if (fflags and 0x0001 != 0 && body.size >= 4) body = body.copyOfRange(4, body.size)
                frames[frames.lastIndex] = Frame(name, 0, body)
            }
        }
        Tag(major, frames, 10L + size + footer)
    }

    private fun frameAt(d: ByteArray, p: Int): Boolean {
        if (p == d.size) return true
        if (p + 4 > d.size) return false
        if (d[p].toInt() == 0) return true
        return (0 until 4).all { val c = d[p + it].toInt().toChar(); c in 'A'..'Z' || c in '0'..'9' }
    }

    private fun textOf(d: ByteArray): String {
        if (d.isEmpty()) return ""
        return decode(d, 1, d.size, d[0].toInt()).replace("\u0000", " / ").trim().trimEnd('/', ' ')
    }

    private fun decode(d: ByteArray, from: Int, to: Int, enc: Int): String {
        if (to <= from) return ""
        val s = when (enc) {
            1 -> String(d, from, to - from, Charsets.UTF_16)
            2 -> String(d, from, to - from, Charsets.UTF_16BE)
            3 -> String(d, from, to - from, Charsets.UTF_8)
            else -> String(d, from, to - from, Charsets.ISO_8859_1)
        }
        return s.trimEnd('\u0000')
    }

    /** (mime, bytes, picture type) from an APIC (or 2.2 PIC) frame. */
    private fun picture(d: ByteArray, major: Int): Triple<String, ByteArray, Int>? {
        if (d.size < 6) return null
        val enc = d[0].toInt()
        var p = 1
        val mime: String
        if (major == 2) {
            mime = if (String(d, 1, 3, Charsets.ISO_8859_1).equals("PNG", true)) "image/png" else "image/jpeg"
            p = 4
        } else {
            val end = (p until d.size).firstOrNull { d[it].toInt() == 0 } ?: return null
            mime = String(d, p, end - p, Charsets.ISO_8859_1).ifBlank { "image/jpeg" }.let { if ('/' in it) it else "image/" + it.lowercase() }
            p = end + 1
        }
        if (p >= d.size) return null
        val type = d[p].toInt() and 0xFF
        p++
        // The description ends with one zero byte, or two for UTF-16.
        p = if (enc == 1 || enc == 2) {
            var i = p
            while (i + 1 < d.size && !(d[i].toInt() == 0 && d[i + 1].toInt() == 0)) i += 2
            i + 2
        } else {
            ((p until d.size).firstOrNull { d[it].toInt() == 0 } ?: return null) + 1
        }
        if (p >= d.size) return null
        return Triple(mime, d.copyOfRange(p, d.size), type)
    }

    /** The old 128-byte tag at the end, for files that have nothing better. */
    private fun v1(file: File): List<String>? = RandomAccessFile(file, "r").use { f ->
        if (f.length() < 128) return null
        f.seek(f.length() - 128)
        val b = ByteArray(128)
        f.readFully(b)
        if (String(b, 0, 3, Charsets.ISO_8859_1) != "TAG") return null
        fun s(from: Int, len: Int) = String(b, from, len, Charsets.ISO_8859_1).trimEnd('\u0000', ' ')
        listOf(s(3, 30), s(33, 30), s(63, 30), s(93, 4))
    }

    // ---- writing frames

    /** UTF-16 with a byte order mark: what every version of ID3 and every reader understands. */
    private fun textFrame(s: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(1)
        out.write(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        out.write(s.toByteArray(Charsets.UTF_16LE))
        return out.toByteArray()
    }

    private fun apic(mime: String, data: ByteArray): Frame {
        val out = ByteArrayOutputStream()
        out.write(0)                                    // ISO-8859-1 for the description
        out.write(mime.toByteArray(Charsets.ISO_8859_1))
        out.write(0)
        out.write(3)                                    // front cover
        out.write(0)                                    // no description
        out.write(data)
        return Frame("APIC", 0, out.toByteArray())
    }

    // ---- numbers

    private fun unsyncsafe(b: ByteArray, p: Int) =
        ((b[p].toInt() and 0x7F) shl 21) or ((b[p + 1].toInt() and 0x7F) shl 14) or ((b[p + 2].toInt() and 0x7F) shl 7) or (b[p + 3].toInt() and 0x7F)

    private fun int32(b: ByteArray, p: Int) =
        ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)

    private fun syncsafe(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())
    private fun int32(n: Int) = byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())

    /** Takes out the zero byte that unsynchronisation puts after every 0xFF. */
    private fun deunsync(d: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(d.size)
        var i = 0
        while (i < d.size) {
            out.write(d[i].toInt())
            if (d[i] == 0xFF.toByte() && i + 1 < d.size && d[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    /** "(17)" or "17" is a genre number from the old list; the rest is a name already. */
    private fun genreName(s: String): String {
        val n = Regex("^\\(?(\\d{1,3})\\)?$").find(s.trim())?.groupValues?.get(1)?.toIntOrNull() ?: return s
        return GENRES.getOrNull(n) ?: s
    }

    private const val PADDING = 1024

    private val GENRES = listOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal", "New Age", "Oldies",
        "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks",
        "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental",
        "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise", "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative",
        "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk",
        "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
        "Native American", "Cabaret", "New Wave", "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal", "Acid Punk",
        "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock",
    )
}
