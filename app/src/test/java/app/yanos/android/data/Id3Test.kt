package app.yanos.android.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

/** The ID3 editor against hand-made tags of every version: what it reads, what it writes, and that the audio stays. */
class Id3Test {
    private val dir = File(System.getProperty("java.io.tmpdir"), "id3test").apply { mkdirs() }
    private val sample = System.getenv("YANOS_ID3_SAMPLE")?.let(::File)?.takeIf { it.exists() }
    private val audio: ByteArray = sample?.readBytes() ?: ByteArray(4000) { i -> if (i % 400 == 0) 0xFF.toByte() else (i * 7).toByte() }
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(300) { (it * 3).toByte() } + byteArrayOf(0xFF.toByte(), 0xD9.toByte())

    private fun syncsafe(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())
    private fun int32(n: Int) = byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
    private fun latin(s: String) = byteArrayOf(0) + s.toByteArray(Charsets.ISO_8859_1)
    private fun utf16(s: String) = byteArrayOf(1, 0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)
    private fun utf8(s: String) = byteArrayOf(3) + s.toByteArray(Charsets.UTF_8)
    private fun apic(data: ByteArray) = byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, 3) + "cover".toByteArray() + byteArrayOf(0) + data
    private fun comm(s: String) = byteArrayOf(0) + "eng".toByteArray() + byteArrayOf(0) + s.toByteArray(Charsets.ISO_8859_1)

    private fun frame(major: Int, id: String, data: ByteArray, plainSize: Boolean = false): ByteArray {
        val size = if (major == 4 && !plainSize) syncsafe(data.size) else int32(data.size)
        return id.toByteArray() + size + byteArrayOf(0, 0) + data
    }

    private fun tag(major: Int, frames: List<ByteArray>, flags: Int = 0, padding: Int = 64): ByteArray {
        val body = ByteArrayOutputStream().apply { frames.forEach { write(it) }; write(ByteArray(padding)) }.toByteArray()
        return "ID3".toByteArray() + byteArrayOf(major.toByte(), 0, flags.toByte()) + syncsafe(body.size) + body
    }

    private fun v1(title: String) = "TAG".toByteArray() + title.padEnd(30, '\u0000').toByteArray(Charsets.ISO_8859_1) + ByteArray(95)

    private fun file(name: String, vararg parts: ByteArray): File = File(dir, name).apply { writeBytes(parts.fold(ByteArray(0)) { a, b -> a + b }) }

    /** The audio after the tag (and without an ID3v1 tag at the end) must be byte for byte what it was. */
    private fun assertAudio(f: File) {
        val b = f.readBytes()
        assertEquals("ID3", String(b, 0, 3))
        val size = ((b[6].toInt() and 0x7F) shl 21) or ((b[7].toInt() and 0x7F) shl 14) or ((b[8].toInt() and 0x7F) shl 7) or (b[9].toInt() and 0x7F)
        assertArrayEquals(audio, b.copyOfRange(10 + size, b.size))
    }

    @Test fun v23_reads_edits_keeps_the_rest() {
        val src = file(
            "v23.mp3",
            tag(3, listOf(
                frame(3, "TIT2", latin("Old title")), frame(3, "TPE1", utf16("Старый артист")), frame(3, "TALB", latin("Album")),
                frame(3, "TYER", latin("2001")), frame(3, "TCON", latin("(17)")), frame(3, "TRCK", latin("3/12")),
                frame(3, "COMM", comm("keep me")), frame(3, "APIC", apic(jpeg)),
            )),
            audio, v1("v1 title"),
        )
        val t = Id3.read(src)
        assertEquals("Old title", t.title); assertEquals("Старый артист", t.artist); assertEquals("Album", t.album)
        assertEquals("2001", t.year); assertEquals("Rock", t.genre); assertEquals("3/12", t.track)
        assertArrayEquals(jpeg, t.cover)

        val out = File(dir, "v23.out.mp3")
        Id3.write(src, out, t.copy(title = "Новое название", artist = "Ян", cover = Id3.KEEP))
        val r = Id3.read(out)
        assertEquals("Новое название", r.title); assertEquals("Ян", r.artist); assertEquals("Album", r.album)
        assertEquals("2001", r.year); assertEquals("Rock", r.genre); assertEquals("3/12", r.track)
        assertArrayEquals(jpeg, r.cover)
        assertEquals(3, out.readBytes()[3].toInt())
        assertTrue("COMM kept", String(out.readBytes(), Charsets.ISO_8859_1).contains("keep me"))
        assertAudio(out)                                  // the ID3v1 tag is gone too

        val noCover = File(dir, "v23.nocover.mp3")
        Id3.write(src, noCover, t.copy(cover = null))
        assertNull(Id3.read(noCover).cover)
        assertAudio(noCover)

        val newCover = jpeg.copyOf().also { it[10] = 42 }
        val replaced = File(dir, "v23.newcover.mp3")
        Id3.write(src, replaced, t.copy(cover = newCover))
        assertArrayEquals(newCover, Id3.read(replaced).cover)
        assertEquals(1, String(replaced.readBytes(), Charsets.ISO_8859_1).split("APIC").size - 1)
    }

    @Test fun v24_utf8_and_a_plain_size_frame() {
        val long = "x".repeat(300)                       // over 127 bytes: syncsafe and plain sizes differ
        val src = file(
            "v24.mp3",
            tag(4, listOf(
                frame(4, "TIT2", utf8("Песня")), frame(4, "TPE1", utf8("Artist")), frame(4, "TDRC", utf8("2019-05-01")),
                frame(4, "TXXX", byteArrayOf(3) + "note".toByteArray() + byteArrayOf(0) + long.toByteArray(), plainSize = true),
                frame(4, "APIC", apic(jpeg)),
            )),
            audio,
        )
        val t = Id3.read(src)
        assertEquals("Песня", t.title); assertEquals("Artist", t.artist); assertEquals("2019", t.year)
        assertArrayEquals(jpeg, t.cover)
        val out = File(dir, "v24.out.mp3")
        Id3.write(src, out, t.copy(album = "Новый альбом", cover = Id3.KEEP))
        val r = Id3.read(out)
        assertEquals(4, out.readBytes()[3].toInt())
        assertEquals("Песня", r.title); assertEquals("Новый альбом", r.album); assertEquals("2019", r.year)
        assertArrayEquals(jpeg, r.cover)
        assertTrue("TXXX kept", String(out.readBytes(), Charsets.ISO_8859_1).contains(long))
        assertAudio(out)
    }

    @Test fun v22_becomes_v23() {
        fun f22(id: String, data: ByteArray) = id.toByteArray() + byteArrayOf((data.size shr 16).toByte(), (data.size shr 8).toByte(), data.size.toByte()) + data
        val pic = byteArrayOf(0) + "JPG".toByteArray() + byteArrayOf(3, 0) + jpeg
        val src = file("v22.mp3", tag(2, listOf(f22("TT2", latin("Two two")), f22("TP1", latin("Old")), f22("PIC", pic))), audio)
        val t = Id3.read(src)
        assertEquals("Two two", t.title); assertEquals("Old", t.artist); assertArrayEquals(jpeg, t.cover)
        val out = File(dir, "v22.out.mp3")
        Id3.write(src, out, t.copy(artist = "New", cover = Id3.KEEP))
        assertEquals(3, out.readBytes()[3].toInt())
        val r = Id3.read(out)
        assertEquals("Two two", r.title); assertEquals("New", r.artist); assertArrayEquals(jpeg, r.cover)
        assertAudio(out)
    }

    @Test fun no_tag_gets_one() {
        val src = file("none.mp3", audio)
        val t = Id3.read(src)
        assertEquals("", t.title); assertNull(t.cover)
        val out = File(dir, "none.out.mp3")
        Id3.write(src, out, Tags(title = "Fresh", artist = "Me", year = "2026", cover = jpeg))
        val r = Id3.read(out)
        assertEquals("Fresh", r.title); assertEquals("Me", r.artist); assertEquals("2026", r.year); assertArrayEquals(jpeg, r.cover)
        assertAudio(out)
        if (sample != null) File(dir, "for-afinfo.mp3").writeBytes(out.readBytes())
    }

    @Test fun unsynchronised_v23() {
        // Unsynchronisation is applied to the whole tag after the frames are made: every FF gets a 00 after it.
        val frames = frame(3, "TIT2", latin("A") + byteArrayOf(0xFF.toByte()) + "B".toByteArray()) + frame(3, "TPE1", latin("Ok"))
        val stuffed = ByteArrayOutputStream().apply { for (b in frames) { write(b.toInt()); if (b == 0xFF.toByte()) write(0) } }.toByteArray()
        val tag = "ID3".toByteArray() + byteArrayOf(3, 0, 0x80.toByte()) + syncsafe(stuffed.size) + stuffed
        val src = file("unsync.mp3", tag, audio)
        val t = Id3.read(src)
        assertEquals("Ok", t.artist)
        assertEquals("A\u00FFB", t.title)
        val out = File(dir, "unsync.out.mp3")
        Id3.write(src, out, t.copy(cover = Id3.KEEP))
        assertEquals("Ok", Id3.read(out).artist)
        assertEquals("A\u00FFB", Id3.read(out).title)
        assertAudio(out)
    }

    @Test fun v1_only() {
        val src = file("v1.mp3", audio, v1("Only v1"))
        assertEquals("Only v1", Id3.read(src).title)
    }
}
