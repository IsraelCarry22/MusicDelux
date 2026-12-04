package com.musicdelux.player.lyrics

import android.content.Context
import android.net.Uri
import java.io.DataInputStream
import java.io.InputStream
import java.nio.charset.Charset

/** Lector mínimo de letras incrustadas: ID3v2.3/2.4 (USLT) y FLAC (Vorbis comment). */
object TagLyricsReader {

    private const val MAX_TAG = 32 * 1024 * 1024

    fun read(context: Context, uri: Uri): String? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val s = DataInputStream(input.buffered())
            val head = ByteArray(4)
            s.readFully(head)
            when {
                head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte() ->
                    readId3(s, head[3].toInt())
                String(head, Charsets.US_ASCII) == "fLaC" -> readFlac(s)
                else -> null
            }
        }

    private fun syncsafe(b: ByteArray, o: Int) =
        (b[o].toInt() and 0x7f shl 21) or (b[o + 1].toInt() and 0x7f shl 14) or
            (b[o + 2].toInt() and 0x7f shl 7) or (b[o + 3].toInt() and 0x7f)

    private fun int32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xff shl 24) or (b[o + 1].toInt() and 0xff shl 16) or
            (b[o + 2].toInt() and 0xff shl 8) or (b[o + 3].toInt() and 0xff)

    private fun readId3(s: DataInputStream, major: Int): String? {
        if (major != 3 && major != 4) return null
        val rest = ByteArray(6) // revisión, flags, tamaño
        s.readFully(rest)
        val flags = rest[1].toInt()
        val size = syncsafe(rest, 2)
        if (size <= 0 || size > MAX_TAG) return null
        var tag = ByteArray(size)
        s.readFully(tag)
        if (major == 3 && flags and 0x80 != 0) tag = unsync(tag)
        var pos = 0
        if (flags and 0x40 != 0) {
            pos = if (major == 4) syncsafe(tag, 0) else int32(tag, 0) + 4
        }
        while (pos + 10 <= tag.size) {
            val id = String(tag, pos, 4, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') break
            val fsize = if (major == 4) syncsafe(tag, pos + 4) else int32(tag, pos + 4)
            val start = pos + 10
            if (fsize <= 0 || start + fsize > tag.size) break
            if (id == "USLT") return decodeUslt(tag.copyOfRange(start, start + fsize))
            pos = start + fsize
        }
        return null
    }

    private fun unsync(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if (b[i] == 0xFF.toByte() && i + 1 < b.size && b[i + 1] == 0.toByte()) i++
            i++
        }
        return out.toByteArray()
    }

    private fun decodeUslt(f: ByteArray): String? {
        if (f.size < 5) return null
        val enc = f[0].toInt()
        val charset: Charset = when (enc) {
            0 -> Charsets.ISO_8859_1; 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; else -> Charsets.UTF_8
        }
        val wide = enc == 1 || enc == 2
        var i = 4 // encoding + idioma (3)
        // descriptor terminado en 0 (o 00 00 en UTF-16)
        if (wide) {
            while (i + 1 < f.size && !(f[i] == 0.toByte() && f[i + 1] == 0.toByte())) i += 2
            i += 2
        } else {
            while (i < f.size && f[i] != 0.toByte()) i++
            i += 1
        }
        if (i >= f.size) return null
        return String(f, i, f.size - i, charset).trimEnd('\u0000').takeIf { it.isNotBlank() }
    }

    private fun readFlac(s: InputStream): String? {
        val d = DataInputStream(s)
        while (true) {
            val header = d.readUnsignedByte()
            val last = header and 0x80 != 0
            val type = header and 0x7f
            val len = (d.readUnsignedByte() shl 16) or (d.readUnsignedByte() shl 8) or d.readUnsignedByte()
            if (type == 4) {
                val block = ByteArray(len)
                d.readFully(block)
                return parseVorbis(block)
            } else {
                var skip = len.toLong()
                while (skip > 0) {
                    val n = d.skip(skip)
                    if (n <= 0) return null
                    skip -= n
                }
            }
            if (last) return null
        }
    }

    private fun le32(b: ByteArray, o: Int) =
        (b[o].toInt() and 0xff) or (b[o + 1].toInt() and 0xff shl 8) or
            (b[o + 2].toInt() and 0xff shl 16) or (b[o + 3].toInt() and 0xff shl 24)

    private fun parseVorbis(b: ByteArray): String? {
        var p = 0
        val vendor = le32(b, p); p += 4 + vendor
        val count = le32(b, p); p += 4
        var unsynced: String? = null
        repeat(count) {
            if (p + 4 > b.size) return unsynced
            val l = le32(b, p); p += 4
            if (l < 0 || p + l > b.size) return unsynced
            val entry = String(b, p, l, Charsets.UTF_8); p += l
            val key = entry.substringBefore('=').uppercase()
            val value = entry.substringAfter('=', "")
            if (key == "LYRICS" && value.isNotBlank()) return value
            if (key == "UNSYNCEDLYRICS" && value.isNotBlank()) unsynced = value
        }
        return unsynced
    }
}
