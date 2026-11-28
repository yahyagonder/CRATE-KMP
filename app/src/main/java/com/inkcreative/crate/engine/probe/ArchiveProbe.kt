//
//  ArchiveProbe.kt
//  crate
//
//  Dependency-free header reader for imported archives.
//

package com.inkcreative.crate.engine.probe

import android.net.Uri
import com.inkcreative.crate.engine.CompressedShares
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.Documents
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.FileKind
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.utilities.CRC32
import com.inkcreative.crate.utilities.Fmt
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.utilities.LegacyNames
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.zip.Inflater

/// Reads archive headers from picked files without any third-party decoder:
/// format signatures, ZIP central directories, TAR (and small TAR.GZ) indexes,
/// and 7z header checksums. Nothing leaves the device.
sealed class ProbeError(reason: String) : CrateException(reason) {
    class Unsupported(reason: String) : ProbeError(reason)
    class Corrupt(reason: String) : ProbeError(reason)
}

/// What a 7z's own checksums say about it, before any key is involved.
sealed interface SevenZipHeaderState {
    class Intact(val encryptedIndex: Boolean) : SevenZipHeaderState
    class Corrupt(val reason: String) : SevenZipHeaderState
}

object ArchiveProbe {
    /// Index rows kept for the UI; extraction always reads the whole file.
    const val MAX_ENTRIES = 20_000

    /// Gzip streams up to this size are inflated in memory to index the TAR inside.
    const val INLINE_LIMIT = 32_000_000L
    const val TEXT_PEEK_LIMIT = 64_000

    // MARK: Entry points

    fun sniff(uri: Uri): ArchiveFormat = withChannel(uri) { channel, _ ->
        val head = readBytes(channel, 0, 512)
        detect(head, Documents.displayName(uri)) ?: throw ProbeError.Unsupported(L("NO KNOWN ARCHIVE SIGNATURE"))
    }

    fun inspect(uri: Uri): ArchiveDescriptor = withChannel(uri) { channel, size ->
        val head = readBytes(channel, 0, 512)
        val name = Documents.displayName(uri)
        val format = detect(head, name) ?: throw ProbeError.Unsupported(L("NO KNOWN ARCHIVE SIGNATURE"))
        when (format) {
            ArchiveFormat.ZIP -> zip(channel, size, uri, name)
            ArchiveFormat.TAR -> tar(channel, size, uri, name)
            ArchiveFormat.TAR_GZ, ArchiveFormat.GZIP -> gzip(channel, head, size, uri, name, format)
            else -> throw ProbeError.Unsupported(L("%s IS INDEXED BY ITS OWN ENGINE", format.badge))
        }
    }

    // MARK: Signatures

    fun detect(head: ByteArray, fileName: String): ArchiveFormat? {
        if (head.startsWith(0x50, 0x4B, 0x03, 0x04) || head.startsWith(0x50, 0x4B, 0x05, 0x06)) return ArchiveFormat.ZIP
        if (head.startsWith(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07)) return ArchiveFormat.RAR
        if (head.startsWith(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)) return ArchiveFormat.SEVEN_ZIP
        val guess = ArchiveFormat.guess(fileName)
        if (head.startsWith(0x1F, 0x8B)) return if (guess == ArchiveFormat.TAR_GZ) ArchiveFormat.TAR_GZ else ArchiveFormat.GZIP
        if (head.startsWith(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00)) return if (guess == ArchiveFormat.TAR_XZ) ArchiveFormat.TAR_XZ else ArchiveFormat.XZ
        if (head.size >= 4 && head.startsWith(0x42, 0x5A, 0x68) && u8(head, 3) in 0x31..0x39) {
            return if (guess == ArchiveFormat.TAR_BZ2) ArchiveFormat.TAR_BZ2 else ArchiveFormat.BZIP2
        }
        if (isTar(head)) return ArchiveFormat.TAR
        return null
    }

    private fun isTar(bytes: ByteArray): Boolean =
        bytes.size >= 262 && String(bytes, 257, 5, Charsets.ISO_8859_1) == "ustar"

    // MARK: ZIP

    private fun zip(channel: FileChannel, size: Long, uri: Uri, name: String): ArchiveDescriptor {
        val tailLength = minOf(size, 65_557)
        val tail = readBytes(channel, size - tailLength, tailLength.toInt())
        val eocd = (tail.size - 22 downTo 0).firstOrNull { le32(tail, it) == 0x0605_4B50L }
            ?: throw ProbeError.Corrupt(L("END OF CENTRAL DIRECTORY NOT FOUND"))

        val directorySize = le32(tail, eocd + 12)
        val directoryOffset = le32(tail, eocd + 16)
        if (directoryOffset == 0xFFFF_FFFFL || directoryOffset + directorySize > size) {
            return ArchiveDescriptor(
                fileName = name, format = ArchiveFormat.ZIP, badge = "ZIP64", spec = L("ZIP64 · LARGE ARCHIVE"),
                isEncrypted = false, archiveBytes = size, originalBytes = null, entries = emptyList(), uri = uri,
                notes = listOf(L("ZIP64 CENTRAL DIRECTORY"))
            )
        }

        val directory = readBytes(channel, directoryOffset, directorySize.toInt())
        val entries = ArrayList<ArchiveEntry>()
        val seen = HashSet<String>()
        val methods = ArrayList<String>()
        val aesBits = ArrayList<Int>()
        var p = 0
        while (p + 46 <= directory.size && le32(directory, p) == 0x0201_4B50L && entries.size < MAX_ENTRIES) {
            val flags = le16(directory, p + 8)
            val method = le16(directory, p + 10)
            val time = le16(directory, p + 12)
            val date = le16(directory, p + 14)
            val crc = le32(directory, p + 16)
            val packed = le32(directory, p + 20)
            val unpacked = le32(directory, p + 24)
            val nameLength = le16(directory, p + 28)
            val extraLength = le16(directory, p + 30)
            val commentLength = le16(directory, p + 32)
            if (p + 46 + nameLength > directory.size) break
            val nameBytes = directory.copyOfRange(p + 46, p + 46 + nameLength)
            // General-purpose bit 11 marks UTF-8 names; without it the encoding is unknown.
            val path = if (flags and 0x800 != 0) String(nameBytes, Charsets.UTF_8) else LegacyNames.decode(nameBytes)
            if (method == 99) {
                winZipAESBits(directory, p + 46 + nameLength, extraLength)?.let { aesBits += it }
            }
            p += 46 + nameLength + extraLength + commentLength

            if (path.endsWith("/") || !seen.add(path)) continue
            val methodName = zipMethodName(method)
            if (methodName !in methods) methods += methodName
            entries += ArchiveEntry(
                path = path,
                uncompressedBytes = unpacked,
                compressedBytes = packed,
                method = methodName,
                modified = dosStamp(date, time),
                crc32 = crc,
                isEncrypted = flags and 0x1 != 0
            )
        }

        val encrypted = entries.any { it.isEncrypted }
        // WinZip AES names its key strength; anything else encrypted is legacy ZipCrypto.
        val cipher = if (encrypted) aesBits.maxOrNull()?.let { "AES-$it" } ?: "ZIPCRYPTO" else null
        val spec = listOfNotNull("ZIP", methods.take(2).joinToString("+"), L("%d ENTRIES", entries.size), cipher)
        return ArchiveDescriptor(
            fileName = name, format = ArchiveFormat.ZIP, badge = "ZIP",
            spec = spec.filter { it.isNotEmpty() }.joinToString(" · "),
            isEncrypted = encrypted, archiveBytes = size,
            originalBytes = entries.sumOf { it.uncompressedBytes }, entries = entries, uri = uri,
            cipher = cipher
        ).truncated(entries.size >= MAX_ENTRIES)
    }

    /// Key size from the WinZip AES extra field (0x9901): strength 1/2/3 = 128/192/256 bits.
    private fun winZipAESBits(b: ByteArray, start: Int, length: Int): Int? {
        var p = start
        val end = minOf(start + length, b.size)
        while (p + 4 <= end) {
            val id = le16(b, p)
            val size = le16(b, p + 2)
            if (id == 0x9901 && size >= 7 && p + 4 + 4 < end) {
                return mapOf(1 to 128, 2 to 192, 3 to 256)[u8(b, p + 4 + 4)]
            }
            p += 4 + size
        }
        return null
    }

    private fun zipMethodName(method: Int): String = when (method) {
        0 -> "STORE"
        8 -> "DEFLATE"
        9 -> "DEFLATE64"
        12 -> "BZIP2"
        14 -> "LZMA"
        93 -> "ZSTD"
        95 -> "XZ"
        99 -> "AES"
        else -> "METHOD $method"
    }

    private fun dosStamp(date: Int, time: Int): String? {
        if (date == 0) return null
        return String.format(
            Locale.ROOT, "%04d-%02d-%02d %02d:%02d",
            (date shr 9) + 1980, (date shr 5) and 0xF, date and 0x1F,
            time shr 11, (time shr 5) and 0x3F
        )
    }

    // MARK: TAR / GZIP

    private fun tar(channel: FileChannel, size: Long, uri: Uri, name: String): ArchiveDescriptor {
        val entries = walkTar(size, scale = 1.0, gzipped = false) { offset, count -> readBytes(channel, offset, count) }
        return ArchiveDescriptor(
            fileName = name, format = ArchiveFormat.TAR, badge = "TAR", spec = L("TAR · POSIX USTAR · UNCOMPRESSED"),
            isEncrypted = false, archiveBytes = size,
            originalBytes = entries.sumOf { it.uncompressedBytes }, entries = entries, uri = uri
        ).truncated(entries.size >= MAX_ENTRIES)
    }

    private fun gzip(channel: FileChannel, head: ByteArray, size: Long, uri: Uri, name: String, guess: ArchiveFormat): ArchiveDescriptor {
        val trailer = readBytes(channel, if (size >= 4) size - 4 else 0, 4)
        val inflatedSize = le32(trailer, 0)

        if (size <= INLINE_LIMIT) {
            val tarBytes = gunzip(readBytes(channel, 0, size.toInt()))
            if (tarBytes != null && isTar(tarBytes)) {
                val tarSize = tarBytes.size.toLong()
                val scale = size.toDouble() / maxOf(tarSize, 1)
                val walked = walkTar(tarSize, scale, gzipped = true) { offset, count ->
                    val lower = minOf(offset, tarSize).toInt()
                    tarBytes.copyOfRange(lower, minOf(lower + count, tarBytes.size))
                }
                val shares = CompressedShares.split(size, walked.map { it.uncompressedBytes }, walked.map { it.path })
                val entries = walked.mapIndexed { index, entry -> entry.copy(compressedBytes = shares[index]) }
                return ArchiveDescriptor(
                    fileName = name, format = ArchiveFormat.TAR_GZ, badge = "TAR.GZ", spec = L("TAR.GZ · POSIX STREAM · DEFLATE"),
                    isEncrypted = false, archiveBytes = size, originalBytes = tarSize, entries = entries, uri = uri
                ).truncated(entries.size >= MAX_ENTRIES)
            }
        }

        val indexed = size <= INLINE_LIMIT
        val isTarStream = guess == ArchiveFormat.TAR_GZ
        val innerName = gzipOriginalName(head) ?: if (isTarStream) stripSuffix(name) + ".tar" else stripSuffix(name)
        val entry = ArchiveEntry(
            path = innerName,
            uncompressedBytes = inflatedSize,
            compressedBytes = size,
            method = "DEFLATE"
        )
        return ArchiveDescriptor(
            fileName = name,
            format = if (isTarStream) ArchiveFormat.TAR_GZ else ArchiveFormat.GZIP,
            badge = if (isTarStream) "TAR.GZ" else "GZ",
            spec = if (isTarStream) L("TAR.GZ · POSIX STREAM · NOT INDEXED") else L("GZIP · SINGLE MEMBER · DEFLATE"),
            isEncrypted = false, archiveBytes = size, originalBytes = inflatedSize, entries = listOf(entry), uri = uri,
            notes = if (indexed) emptyList() else listOf(L("STREAM EXCEEDS 32 MB INLINE LIMIT · INDEX BUILT ON EXTRACT"))
        )
    }

    private fun walkTar(size: Long, scale: Double, gzipped: Boolean, read: (Long, Int) -> ByteArray): List<ArchiveEntry> {
        val entries = ArrayList<ArchiveEntry>()
        val seen = HashSet<String>()
        var offset = 0L
        var longName: String? = null

        while (offset + 512 <= size && entries.size < MAX_ENTRIES) {
            val header = read(offset, 512)
            if (header.size != 512 || header.all { it == 0.toByte() }) break
            val length = octal(header, 124, 12)
            if (length > size) break
            val type = u8(header, 156)
            val dataOffset = offset + 512
            offset = dataOffset + (length + 511) / 512 * 512

            when (type) {
                'L'.code -> {
                    val capped = minOf(length, 4_096).toInt()
                    longName = cString(read(dataOffset, capped), 0, capped)
                    continue
                }
                '0'.code, 0, '7'.code -> Unit
                else -> {
                    longName = null
                    continue
                }
            }

            var path = longName ?: cString(header, 0, 100)
            if (longName == null && isTar(header)) {
                val prefix = cString(header, 345, 155)
                if (prefix.isNotEmpty()) path = "$prefix/$path"
            }
            longName = null
            if (path.startsWith("./")) path = path.substring(2)
            if (path.isEmpty() || !seen.add(path)) continue

            val mtime = octal(header, 136, 12)
            entries += ArchiveEntry(
                path = path,
                uncompressedBytes = length,
                compressedBytes = (length * scale).toLong(),
                method = if (gzipped) "GZIP STREAM" else "STORE",
                modified = if (mtime > 0) Fmt.stamp(mtime) else null,
                compressedIsEstimate = gzipped
            )
        }
        return entries
    }

    private fun gunzip(bytes: ByteArray): ByteArray? {
        if (bytes.size <= 18 || u8(bytes, 0) != 0x1F || u8(bytes, 1) != 0x8B || u8(bytes, 2) != 8) return null
        val flags = u8(bytes, 3)
        var p = 10
        if (flags and 0x04 != 0) p += 2 + le16(bytes, p)
        if (flags and 0x08 != 0) p = skipCString(bytes, p)
        if (flags and 0x10 != 0) p = skipCString(bytes, p)
        if (flags and 0x02 != 0) p += 2
        if (p >= bytes.size - 8) return null
        return inflate(bytes, p, bytes.size - 8 - p)
    }

    /// Raw DEFLATE (RFC 1951) via the platform's zlib.
    private fun inflate(bytes: ByteArray, offset: Int, length: Int): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(bytes, offset, length)
            val output = ByteArrayOutputStream(length * 3)
            val buffer = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                output.write(buffer, 0, count)
            }
            if (inflater.finished()) output.toByteArray() else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun gzipOriginalName(head: ByteArray): String? {
        if (head.size <= 10 || u8(head, 0) != 0x1F || u8(head, 1) != 0x8B || u8(head, 3) and 0x08 == 0) return null
        var p = 10
        if (u8(head, 3) and 0x04 != 0) p += 2 + le16(head, p)
        if (p >= head.size) return null
        return cString(head, p, head.size - p).ifEmpty { null }
    }

    private fun stripSuffix(name: String): String {
        val lower = name.lowercase()
        for (suffix in listOf(".tar.gz", ".tgz", ".gz")) {
            if (lower.endsWith(suffix)) return name.dropLast(suffix.length)
        }
        return name
    }

    // MARK: 7z

    /// Separates "needs a key" from "damaged" without a key, the way 7-Zip does:
    /// the signature header carries a CRC over itself and one over the file index.
    /// An intact index that is packed with the AES-256 coder (ID 06 F1 07 01)
    /// is a genuinely encrypted file list.
    fun checkSevenZip(uri: Uri): SevenZipHeaderState = withChannel(uri) { channel, size ->
        val start = readBytes(channel, 0, 32)
        if (start.size != 32 || !start.startsWith(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C)) {
            return@withChannel SevenZipHeaderState.Corrupt(L("NOT A 7Z SIGNATURE"))
        }
        if (CRC32.checksum(start, 12, 32) != le32(start, 8)) {
            return@withChannel SevenZipHeaderState.Corrupt(L("START HEADER CRC MISMATCH"))
        }
        val nextOffset = le64(start, 12)
        val nextSize = le64(start, 20)
        if (nextSize == 0L) return@withChannel SevenZipHeaderState.Intact(encryptedIndex = false)
        if (nextOffset < 0 || nextSize < 0 || nextOffset > size || nextSize > size || 32 + nextOffset + nextSize > size) {
            return@withChannel SevenZipHeaderState.Corrupt(L("TRUNCATED · INDEX PAST END OF FILE"))
        }
        // Very large plain indexes aren't worth reading twice; they can't be encrypted anyway.
        if (nextSize > INDEX_CHECK_LIMIT) return@withChannel SevenZipHeaderState.Intact(encryptedIndex = false)
        val index = readBytes(channel, 32 + nextOffset, nextSize.toInt())
        if (CRC32.checksum(index) != le32(start, 28)) {
            return@withChannel SevenZipHeaderState.Corrupt(L("INDEX CRC MISMATCH"))
        }
        val aesCoder = byteArrayOf(0x06, 0xF1.toByte(), 0x07, 0x01)
        SevenZipHeaderState.Intact(encryptedIndex = index.isNotEmpty() && u8(index, 0) == 0x17 && contains(index, aesCoder))
    }

    private const val INDEX_CHECK_LIMIT = 64_000_000L

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean {
        if (haystack.size < needle.size) return false
        outer@ for (start in 0..haystack.size - needle.size) {
            for (index in needle.indices) {
                if (haystack[start + index] != needle[index]) continue@outer
            }
            return true
        }
        return false
    }

    // MARK: Rendering

    fun render(bytes: ByteArray, fileName: String, truncated: Boolean): PeekContent {
        if (bytes.isEmpty()) return PeekContent.Unavailable(L("EMPTY FILE · 0 BYTES"))
        if (FileKind.infer(fileName) == FileKind.IMAGE && !truncated) return PeekContent.Image(bytes)
        val sampleSize = minOf(bytes.size, TEXT_PEEK_LIMIT)
        val probeSize = minOf(sampleSize, 4_096)
        var controls = 0
        for (index in 0 until probeSize) {
            val byte = u8(bytes, index)
            if (byte < 0x09 || (byte in 0x0E..0x1F)) controls += 1
        }
        if (controls * 50 < probeSize) {
            var text = String(bytes, 0, sampleSize, Charsets.UTF_8)
            if (truncated || bytes.size > sampleSize) text += L("\n\n··· TRUNCATED · PARTIAL DECODE ···")
            return PeekContent.Text(text)
        }
        return PeekContent.Binary(magicLabel(bytes), bytes.copyOf(minOf(bytes.size, 512)))
    }

    private fun magicLabel(bytes: ByteArray): String = when {
        bytes.startsWith(0xCF, 0xFA, 0xED, 0xFE) -> "MACH-O 64-BIT"
        bytes.startsWith(0xCA, 0xFE, 0xBA, 0xBE) -> L("MACH-O UNIVERSAL")
        bytes.startsWith(0x7F, 0x45, 0x4C, 0x46) -> L("ELF EXECUTABLE")
        bytes.startsWith(0x25, 0x50, 0x44, 0x46) -> L("PDF DOCUMENT · RAW")
        bytes.startsWith(0x4D, 0x5A) -> L("PE/COFF EXECUTABLE")
        bytes.startsWith(0x62, 0x70, 0x6C, 0x69, 0x73, 0x74) -> L("BINARY PLIST")
        else -> L("RAW BYTES")
    }

    // MARK: Byte helpers

    private inline fun <T> withChannel(uri: Uri, body: (FileChannel, Long) -> T): T =
        Documents.openRead(uri).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).channel.use { channel -> body(channel, channel.size()) }
        }

    private fun readBytes(channel: FileChannel, offset: Long, count: Int): ByteArray {
        if (count <= 0) return ByteArray(0)
        val buffer = ByteBuffer.allocate(count)
        var position = offset
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, position)
            if (read <= 0) break
            position += read
        }
        return if (buffer.position() == count) buffer.array() else buffer.array().copyOf(buffer.position())
    }

    private fun ByteArray.startsWith(vararg prefix: Int): Boolean {
        if (size < prefix.size) return false
        for (index in prefix.indices) {
            if (u8(this, index) != prefix[index]) return false
        }
        return true
    }

    private fun u8(b: ByteArray, o: Int): Int = b[o].toInt() and 0xFF

    private fun le16(b: ByteArray, o: Int): Int {
        if (o < 0 || o + 2 > b.size) return 0
        return u8(b, o) or (u8(b, o + 1) shl 8)
    }

    /// Unsigned 32-bit little-endian, widened to a Long.
    private fun le32(b: ByteArray, o: Int): Long {
        if (o < 0 || o + 4 > b.size) return 0
        var value = 0L
        for (index in 0 until 4) value = value or (u8(b, o + index).toLong() shl (8 * index))
        return value
    }

    private fun le64(b: ByteArray, o: Int): Long {
        if (o < 0 || o + 8 > b.size) return 0
        var value = 0L
        for (index in 0 until 8) value = value or (u8(b, o + index).toLong() shl (8 * index))
        return value
    }

    private fun octal(b: ByteArray, o: Int, n: Int): Long {
        var value = 0L
        var started = false
        for (index in o until minOf(o + n, b.size)) {
            val byte = u8(b, index)
            if (byte in 0x30..0x37) {
                value = value * 8 + (byte - 0x30)
                started = true
            } else if (started) {
                break
            }
        }
        return value
    }

    private fun cString(b: ByteArray, o: Int, n: Int): String {
        if (o >= b.size) return ""
        val limit = minOf(o + n, b.size)
        var end = o
        while (end < limit && b[end] != 0.toByte()) end += 1
        return String(b, o, end - o, Charsets.UTF_8)
    }

    private fun skipCString(b: ByteArray, start: Int): Int {
        var p = start
        while (p < b.size && b[p] != 0.toByte()) p += 1
        return p + 1
    }
}
