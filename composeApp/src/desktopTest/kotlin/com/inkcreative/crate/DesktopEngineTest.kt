package com.inkcreative.crate

import com.inkcreative.crate.app.AppSettings
import com.inkcreative.crate.engine.ArchiveEngineRegistry
import com.inkcreative.crate.engine.ArchivePaths
import com.inkcreative.crate.engine.CrateException
import com.inkcreative.crate.engine.EngineEvent
import com.inkcreative.crate.engine.ExtractScope
import com.inkcreative.crate.engine.SampleArchive
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.CompressionLevel
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.platform.PlatformDocuments
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.utilities.L
import com.inkcreative.crate.utilities.LForLanguage
import com.inkcreative.crate.viewmodels.CrateViewModel
import com.inkcreative.crate.viewmodels.OperationConsole
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import javax.imageio.ImageIO

class DesktopEngineTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val registry = ArchiveEngineRegistry()
    private lateinit var fixturesDir: File

    @Before
    fun copyFixtures() {
        fixturesDir = tempFolder.newFolder("fixtures")
        val sourceDir = listOf(
            File("app/src/androidTest/assets/fixtures"),
            File("../app/src/androidTest/assets/fixtures")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate test fixtures directory from ${File(".").absolutePath}")

        for (binFile in sourceDir.listFiles().orEmpty()) {
            if (binFile.isFile) {
                binFile.copyTo(File(fixturesDir, binFile.name.removeSuffix(".bin")), overwrite = true)
            }
        }
    }

    private fun inspect(name: String): ArchiveDescriptor = runBlocking {
        registry.inspect(PlatformFile(File(fixturesDir, name)))
    }

    private fun peekText(archive: ArchiveDescriptor, path: String, password: String? = null): String = runBlocking {
        val entry = archive.entries.first { it.path == path }
        val content = registry.reader(archive.format)!!.peek(entry, archive, password)
        assertTrue("Expected text for $path, got ${content::class.simpleName}", content is PeekContent.Text)
        (content as PeekContent.Text).text
    }

    private fun verify(archive: ArchiveDescriptor, password: String): Boolean = runBlocking {
        registry.reader(archive.format)!!.verify(password, archive)
    }

    @Test
    fun zipPlainAndEncrypted() {
        val plain = inspect("plain.zip")
        assertEquals(ArchiveFormat.ZIP, plain.format)
        assertFalse(plain.isEncrypted)
        assertEquals(2, plain.junkCount)
        assertTrue(peekText(plain, "docs/notlar-ğüşiöç.txt").contains("üçüncü satır · ğüşiöç"))
        val image = runBlocking {
            registry.reader(plain.format)!!.peek(plain.entries.first { it.name == "pixel.png" }, plain, null)
        }
        assertTrue(image is PeekContent.Image)

        val zipCrypto = inspect("zipcrypto.zip")
        assertTrue(zipCrypto.isEncrypted)
        assertEquals("ZIPCRYPTO", zipCrypto.cipher)
        assertFalse(verify(zipCrypto, "wrong"))
        assertTrue(verify(zipCrypto, "crate1234"))
        assertTrue(peekText(zipCrypto, "docs/report.md", "crate1234").startsWith("# Report"))

        val aes = inspect("aes256.zip")
        assertTrue(aes.isEncrypted)
        assertEquals("AES-256", aes.cipher)
        assertFalse(verify(aes, "wrong"))
        assertTrue(verify(aes, "crate1234"))
        assertTrue(peekText(aes, "docs/report.md", "crate1234").startsWith("# Report"))
    }

    @Test
    fun tarAndSingleStreams() {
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
    fun sevenZipReadAndEncryptedIndex() {
        for (index in 1..7) {
            val archive = inspect("plzma-$index.7z")
            assertEquals(ArchiveFormat.SEVEN_ZIP, archive.format)
            if (archive.isEncrypted) {
                assertFalse("plzma-$index wrong key", verify(archive, "wrong"))
                assertTrue("plzma-$index right key", verify(archive, "1234"))
                if (archive.entries.isEmpty()) {
                    val revealed = runBlocking { registry.reader(archive.format)!!.reindex(archive, "1234") }
                    assertNotNull(revealed)
                    assertTrue(revealed!!.entries.isNotEmpty())
                }
            } else {
                assertTrue(archive.entries.isNotEmpty())
            }
        }
    }

    @Test
    fun rarReadOnlySupport() {
        val rar4 = inspect("rar.rar")
        assertEquals("RAR4", rar4.badge)
        assertTrue(rar4.entries.isNotEmpty())
        assertNull(registry.writer(ArchiveFormat.RAR))

        val enc = inspect("rar4_encrypted.rar")
        assertTrue(enc.isEncrypted)
        assertFalse(verify(enc, "wrong"))
        assertTrue(verify(enc, "password"))
    }

    @Test
    fun packAndExtractRoundtrip() = runBlocking {
        val sourceDir = tempFolder.newFolder("payload")
        File(sourceDir, "hello.txt").writeText("hello crate desktop")
        File(sourceDir, ".DS_Store").writeText("junk")
        val sub = File(sourceDir, "nested").apply { mkdirs() }
        File(sub, "notes.md").writeText("# Notes\nAll local.")

        val staged = listOf(StagedFile.fromDisk(PlatformFile(sourceDir)))
        val outDir = tempFolder.newFolder("packed")
        val extractDir = tempFolder.newFolder("extracted")

        for (format in listOf(ArchiveFormat.ZIP, ArchiveFormat.TAR_GZ, ArchiveFormat.SEVEN_ZIP)) {
            val password = if (format.supportsAES) "secret99" else null
            val options = PackOptions(
                archiveName = "test-${format.name.lowercase()}${format.fileExtension}",
                format = format,
                level = CompressionLevel.BALANCED,
                stripJunk = true,
                scrubMetadata = true,
                password = password
            )
            val writer = registry.writer(format)!!
            val events = writer.pack(staged, options, PlatformFile(outDir)).toList()
            val output = events.filterIsInstance<EngineEvent.Output>().single()
            val sealedFile = output.file!!
            assertTrue(sealedFile.file.isFile)

            val inspected = registry.inspect(sealedFile)
            val unlocked = if (inspected.entries.isEmpty() && password != null) {
                registry.reader(format)!!.reindex(inspected, password)!!
            } else {
                inspected
            }
            assertEquals(2, unlocked.entries.size)
            assertFalse(unlocked.entries.any { it.isSystemJunk })

            val extractEvents = registry.reader(format)!!
                .extract(ExtractScope.Everything(skipJunk = true), unlocked, password, PlatformFile(extractDir))
                .toList()
            val extractedFolder = extractEvents.filterIsInstance<EngineEvent.Output>().single().folder.file
            assertEquals("hello crate desktop", File(extractedFolder, "payload/hello.txt").readText())
            assertFalse(File(extractedFolder, "payload/.DS_Store").exists())
        }
    }

    @Test
    fun zipSlipProtectionAndLocalization() {
        assertNull(ArchivePaths.sanitize("../etc/passwd"))
        assertNull(ArchivePaths.sanitize("foo/../../bar"))
        assertNull(ArchivePaths.sanitize("C:\\Windows\\system32"))
        assertEquals(listOf("docs", "readme.md"), ArchivePaths.sanitize("./docs/readme.md"))

        assertEquals("INSPECT & EXTRACT", LForLanguage("en", "INSPECT & EXTRACT"))
        assertEquals("İNCELE & ÇIKAR", LForLanguage("tr", "INSPECT & EXTRACT"))
        assertEquals("INSPECCIONAR Y EXTRAER", LForLanguage("es", "INSPECT & EXTRACT"))
        assertEquals("1 ENTRY", LForLanguage("en", "%d ENTRIES", 1))
        assertEquals("3 ENTRIES", LForLanguage("en", "%d ENTRIES", 3))
        assertEquals("3 GİRDİ", LForLanguage("tr", "%d ENTRIES", 3))
    }

    @Test
    fun sampleArchiveInspectPeekAndSelectiveExtract() = runBlocking {
        val sampleFile = SampleArchive.createTempArchive()
        assertTrue(sampleFile.file.isFile)

        val descriptor = registry.inspect(sampleFile)
        assertEquals(ArchiveFormat.ZIP, descriptor.format)
        assertEquals(7, descriptor.entries.size)
        assertEquals(3, descriptor.junkCount)
        assertNotNull(descriptor.savedFraction)
        assertTrue("Expected DEFLATE sample savings 40..75%, got ${descriptor.savedFraction}", descriptor.savedFraction!! in 0.40..0.75)

        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(sampleFile.file.readBytes())
            .joinToString("") { "%02X".format(it) }
        assertEquals(expectedSha, PlatformDocuments.sha256(sampleFile))
        assertEquals(64, expectedSha.length)

        val reader = registry.reader(descriptor.format)!!
        val readmeEntry = descriptor.entries.first { it.path == "README.md" }
        val readmeContent = reader.peek(readmeEntry, descriptor, null)
        assertTrue(readmeContent is PeekContent.Text)
        assertTrue((readmeContent as PeekContent.Text).text.contains("CRATE // SAMPLE ARCHIVE"))

        val codeEntry = descriptor.entries.first { it.path == "src/ArchiveInspector.kt" }
        val codeContent = reader.peek(codeEntry, descriptor, null)
        assertTrue(codeContent is PeekContent.Text)
        assertTrue((codeContent as PeekContent.Text).text.contains("object ArchiveInspector"))

        val badgeEntry = descriptor.entries.first { it.path == "assets/crate-badge.png" }
        val badgeContent = reader.peek(badgeEntry, descriptor, null)
        assertTrue(badgeContent is PeekContent.Image)
        val pngData = (badgeContent as PeekContent.Image).data
        assertEquals(0x89.toByte(), pngData[0])
        assertEquals(0x50.toByte(), pngData[1])
        assertEquals(0x4E.toByte(), pngData[2])
        assertEquals(0x47.toByte(), pngData[3])
        val decodedImage = ImageIO.read(ByteArrayInputStream(pngData))
        assertNotNull(decodedImage)
        assertEquals(32, decodedImage.width)
        assertEquals(32, decodedImage.height)

        val extractDir = tempFolder.newFolder("sample-extracted")
        val selectiveEvents = reader.extract(
            ExtractScope.Entries(listOf(readmeEntry, badgeEntry)),
            descriptor,
            null,
            PlatformFile(extractDir)
        ).toList()
        val extractedFolder = selectiveEvents.filterIsInstance<EngineEvent.Output>().single().folder.file
        assertTrue(File(extractedFolder, "README.md").isFile)
        assertTrue(File(extractedFolder, "assets/crate-badge.png").isFile)
        assertFalse(File(extractedFolder, ".DS_Store").exists())
        assertFalse(File(extractedFolder, "__MACOSX/._README.md").exists())
    }

    @Test
    fun liveLanguageSwitchAndErrorFormatting() {
        val previous = AppSettings.languageOverride
        try {
            AppSettings.languageOverride = "en"
            assertEquals("INSPECT & EXTRACT", L("INSPECT & EXTRACT"))
            assertEquals("LOAD SAMPLE ARCHIVE", L("LOAD SAMPLE ARCHIVE"))
            assertEquals("STORE", CompressionLevel.STORE.label)

            AppSettings.languageOverride = "tr"
            assertEquals("İNCELE & ÇIKAR", L("INSPECT & EXTRACT"))
            assertEquals("ÖRNEK ARŞİV AÇ", L("LOAD SAMPLE ARCHIVE"))
            assertEquals("DEPOLA", CompressionLevel.STORE.label)
            // Technical exceptions must NOT turn English ASCII 'i' into Turkish 'İ'
            assertEquals(
                "THE COROUTINE SCOPE LEFT THE COMPOSITION",
                OperationConsole.describe(RuntimeException("The coroutine scope left the composition"))
            )
            // Localized CrateException still uses localized Turkish uppercase
            assertEquals("ARŞİV KİLİTLİ", OperationConsole.describe(CrateException("arşiv kilitli")))

            AppSettings.languageOverride = "es"
            assertEquals("INSPECCIONAR Y EXTRAER", L("INSPECT & EXTRACT"))
            assertEquals("CARGAR ARCHIVO DE MUESTRA", L("LOAD SAMPLE ARCHIVE"))
            assertEquals("ALMACENAR", CompressionLevel.STORE.label)
        } finally {
            AppSettings.languageOverride = previous
        }
    }

    @Test
    fun crateViewModelOpenArchiveCompletesOnLongLivedScope() = runBlocking {
        val model = CrateViewModel()
        try {
            for (fixture in listOf("plain.zip", "plzma-1.7z", "rar.rar", "tree.tar", "report.md.gz")) {
                model.inspect.importArchive(PlatformFile(File(fixturesDir, fixture)))
                assertNull("Unexpected banner for $fixture: ${model.inspect.banner}", model.inspect.banner)
                assertNotNull("Expected archive descriptor for $fixture", model.inspect.archive)
                assertFalse("Expected probing finished for $fixture", model.inspect.isProbing)
            }
            model.inspect.importSampleArchive()
            assertNull(model.inspect.banner)
            assertEquals(SampleArchive.FILE_NAME, model.inspect.archive?.fileName)
        } finally {
            model.appScope.cancel()
        }
    }

    @Test
    fun desktopChromeOsDetectionAndResizeBounds() {
        assertTrue(isMacOSName("Mac OS X"))
        assertTrue(isMacOSName("macOS"))
        assertFalse(isMacOSName("Windows 11"))
        assertFalse(isMacOSName("Linux"))
        assertFalse(isMacOSName(null))

        val light = awtThemeBackground(isDark = false)
        assertEquals(0xF6, light.red)
        assertEquals(0xF5, light.green)
        assertEquals(0xF0, light.blue)

        val dark = awtThemeBackground(isDark = true)
        assertEquals(0x0D, dark.red)
        assertEquals(0x0D, dark.green)
        assertEquals(0x0D, dark.blue)

        val start = WindowBounds(x = 100, y = 80, width = 1000, height = 700)
        assertEquals(
            WindowBounds(x = 100, y = 80, width = 1050, height = 740),
            computeResizedBounds(start, dx = 50, dy = 40, minWidth = 880, minHeight = 620, edge = ResizeEdge.SE)
        )
        // Clamping on NW must pin the bottom-right corner at (1100, 780) without overshooting x/y
        assertEquals(
            WindowBounds(x = 220, y = 160, width = 880, height = 620),
            computeResizedBounds(start, dx = 400, dy = 300, minWidth = 880, minHeight = 620, edge = ResizeEdge.NW)
        )
        assertEquals(
            WindowBounds(x = 60, y = 80, width = 1040, height = 700),
            computeResizedBounds(start, dx = -40, dy = 25, minWidth = 880, minHeight = 620, edge = ResizeEdge.W)
        )

        val console = OperationConsole(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        assertEquals(OperationConsole.Phase.IDLE, console.phase)
        console.logOk("SHA-256 COPIED TO CLIPBOARD")
        assertEquals(OperationConsole.Phase.COMPLETE, console.phase)
        assertEquals("[OK] SHA-256 COPIED TO CLIPBOARD", console.lines.last().text)
    }
}
