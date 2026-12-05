//
//  EngineReadTest.kt
//  crate
//
//  Runs every engine's read path (index, key check, PEEK) on a device against
//  the fixtures in androidTest/assets/fixtures: ZIP (plain, ZipCrypto, WinZip
//  AES-256), TAR and its compressed forms, single streams, 7z and RAR4/RAR5.
//

package com.inkcreative.crate

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.platform.PlatformFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EngineReadTest {
    private val registry = ArchiveEngineRegistry()
    private lateinit var folder: File

    @Before
    fun copyFixtures() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        folder = File(instrumentation.targetContext.cacheDir, "fixtures").apply {
            deleteRecursively()
            mkdirs()
        }
        val assets = instrumentation.context.assets
        // Fixtures carry a ".bin" suffix so the asset packager leaves .gz files alone.
        for (name in assets.list("fixtures").orEmpty()) {
            assets.open("fixtures/$name").use { input ->
                File(folder, name.removeSuffix(".bin")).outputStream().use { input.copyTo(it) }
            }
        }
    }

    private fun inspect(name: String): ArchiveDescriptor = runBlocking {
        registry.inspect(PlatformFile(Uri.fromFile(File(folder, name)))).also { archive ->
            Log.i("CRATE-TEST", "$name → ${archive.badge} · ${archive.spec} · ${archive.entries.size} entries · encrypted=${archive.isEncrypted} · cipher=${archive.cipher} · notes=${archive.notes}")
            for (entry in archive.entries.take(6)) {
                Log.i("CRATE-TEST", "    ${entry.path} · ${entry.uncompressedBytes} → ${entry.compressedBytes} · ${entry.method} · ${entry.modified}")
            }
        }
    }

    private fun peekText(archive: ArchiveDescriptor, path: String, password: String? = null): String = runBlocking {
        val entry = archive.entries.first { it.path == path }
        val content = registry.reader(archive.format)!!.peek(entry, archive, password)
        assertTrue("expected text for $path, got ${content.javaClass.simpleName}", content is PeekContent.Text)
        (content as PeekContent.Text).text
    }

    private fun verify(archive: ArchiveDescriptor, password: String): Boolean = runBlocking {
        registry.reader(archive.format)!!.verify(password, archive)
    }

    @Test
    fun zipPlain() {
        val archive = inspect("plain.zip")
        assertEquals(ArchiveFormat.ZIP, archive.format)
        assertFalse(archive.isEncrypted)
        assertEquals(2, archive.junkCount)
        // A UTF-8 name survives the trip through the central directory and libarchive.
        assertTrue(peekText(archive, "docs/notlar-ğüşiöç.txt").contains("üçüncü satır · ğüşiöç"))
        val image = runBlocking {
            registry.reader(archive.format)!!.peek(archive.entries.first { it.name == "pixel.png" }, archive, null)
        }
        assertTrue(image is PeekContent.Image)
    }

    @Test
    fun zipCrypto() {
        val archive = inspect("zipcrypto.zip")
        assertTrue(archive.isEncrypted)
        assertEquals("ZIPCRYPTO", archive.cipher)
        assertFalse(verify(archive, "wrong"))
        assertTrue(verify(archive, "crate1234"))
        assertTrue(peekText(archive, "docs/report.md", "crate1234").startsWith("# Report"))
    }

    @Test
    fun zipWinZipAES() {
        val archive = inspect("aes256.zip")
        assertTrue(archive.isEncrypted)
        assertEquals("AES-256", archive.cipher)
        assertFalse(verify(archive, "wrong"))
        assertTrue(verify(archive, "crate1234"))
        assertTrue(peekText(archive, "docs/report.md", "crate1234").startsWith("# Report"))
    }

    @Test
    fun tarFamily() {
        for ((name, format) in listOf(
            "tree.tar" to ArchiveFormat.TAR,
            "tree.tar.gz" to ArchiveFormat.TAR_GZ,
            "tree.tar.xz" to ArchiveFormat.TAR_XZ,
            "tree.tar.bz2" to ArchiveFormat.TAR_BZ2
        )) {
            val archive = inspect(name)
            assertEquals(name, format, archive.format)
            assertTrue(name, archive.entries.any { it.path == "data.bin" && it.uncompressedBytes == 20_000L })
            assertTrue(name, peekText(archive, "docs/report.md").startsWith("# Report"))
        }
    }

    @Test
    fun singleStreams() {
        for ((name, format) in listOf(
            "report.md.gz" to ArchiveFormat.GZIP,
            "report.md.xz" to ArchiveFormat.XZ,
            "report.md.bz2" to ArchiveFormat.BZIP2
        )) {
            val archive = inspect(name)
            assertEquals(name, format, archive.format)
            assertEquals(name, 1, archive.entries.size)
            assertTrue(name, peekText(archive, archive.entries.first().path).startsWith("# Report"))
        }
    }

    @Test
    fun sevenZip() {
        for (index in 1..7) {
            val archive = inspect("plzma-$index.7z")
            assertEquals(ArchiveFormat.SEVEN_ZIP, archive.format)
            if (archive.isEncrypted) {
                assertFalse("plzma-$index wrong key", verify(archive, "wrong"))
                assertTrue("plzma-$index right key", verify(archive, "1234"))
                if (archive.entries.isEmpty()) {
                    // An encrypted file list opens once the key is known.
                    val revealed = runBlocking { registry.reader(archive.format)!!.reindex(archive, "1234") }
                    assertNotNull(revealed)
                    Log.i("CRATE-TEST", "    revealed ${revealed!!.entries.size} entries · ${revealed.spec}")
                    assertTrue(revealed.entries.isNotEmpty())
                }
            } else {
                assertTrue(archive.entries.isNotEmpty())
            }
        }
    }

    @Test
    fun rar() {
        val rar4 = inspect("rar.rar")
        assertEquals("RAR4", rar4.badge)
        assertTrue(rar4.entries.isNotEmpty())

        val rar5 = inspect("rar5_compressed.rar")
        assertEquals("RAR5", rar5.badge)
        val first = rar5.entries.first()
        val content = runBlocking { registry.reader(rar5.format)!!.peek(first, rar5, null) }
        Log.i("CRATE-TEST", "    peek ${first.path} → ${content.javaClass.simpleName}")
        assertFalse(content is PeekContent.Unavailable)

        inspect("rar5_blake2.rar")
        inspect("test_rar_multivolume_single_file.part1.rar")

        for (name in listOf("rar4_encrypted.rar", "rar5_encrypted.rar")) {
            val archive = inspect(name)
            assertTrue(name, archive.isEncrypted)
            assertFalse("$name wrong key", verify(archive, "wrong"))
            assertTrue("$name right key", verify(archive, "password"))
        }
        for (name in listOf("rar4_encrypted_filenames.rar", "rar5_encrypted_filenames.rar")) {
            val sealed = inspect(name)
            assertTrue(name, sealed.isEncrypted && sealed.entries.isEmpty())
            assertFalse("$name wrong key", verify(sealed, "wrong"))
            assertTrue("$name right key", verify(sealed, "password"))
            val revealed = runBlocking { registry.reader(sealed.format)!!.reindex(sealed, "password") }
            Log.i("CRATE-TEST", "    revealed ${revealed?.entries?.size} entries · ${revealed?.spec}")
            assertTrue(name, revealed != null && revealed.entries.isNotEmpty())
        }
    }
}
