//
//  ArchiveEngine.kt
//  crate
//
//  The engine interface, its events and errors, and the registry that routes formats.
//

package com.inkcreative.crate.engine

import android.net.Uri
import com.inkcreative.crate.engine.libarchive.LibArchiveEngine
import com.inkcreative.crate.engine.plzma.PLzmaEngine
import com.inkcreative.crate.engine.probe.ArchiveProbe
import com.inkcreative.crate.engine.unrar.UnrarEngine
import com.inkcreative.crate.models.ArchiveDescriptor
import com.inkcreative.crate.models.ArchiveEntry
import com.inkcreative.crate.models.ArchiveFormat
import com.inkcreative.crate.models.PackOptions
import com.inkcreative.crate.models.PeekContent
import com.inkcreative.crate.models.StagedFile
import com.inkcreative.crate.utilities.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

sealed interface EngineEvent {
    class Log(val text: String) : EngineEvent
    class Progress(val value: Double) : EngineEvent

    /// What a successful run wrote: [folder] is where to look for it (the extracted
    /// folder, or the one a sealed archive went into); [file] is the sealed archive.
    class Output(val folder: Uri, val file: Uri? = null) : EngineEvent
}

/// An error whose message is already localized and ready for the console or a banner.
open class CrateException(message: String) : Exception(message)

sealed class EngineError(message: String) : CrateException(message) {
    class NoReader(format: String) : EngineError(L("NO ENGINE REGISTERED FOR %s", format))
    class ReadOnly(format: String) : EngineError(L("%s IS READ/EXTRACT ONLY", format))
    class Locked : EngineError(L("ARCHIVE IS LOCKED · KEY REQUIRED"))
}

/// The seam between CRATE's UI and a decoder library.
interface ArchiveEngine {
    val backingLibrary: String
    val readableFormats: Set<ArchiveFormat>
    val writableFormats: Set<ArchiveFormat>

    suspend fun inspect(uri: Uri): ArchiveDescriptor

    /// Re-reads an archive whose file list is itself encrypted, now that the key is known.
    /// Returns `null` when the engine has nothing more to reveal.
    suspend fun reindex(archive: ArchiveDescriptor, password: String): ArchiveDescriptor? = null

    suspend fun verify(password: String, archive: ArchiveDescriptor): Boolean
    suspend fun peek(entry: ArchiveEntry, archive: ArchiveDescriptor, password: String?): PeekContent
    fun extract(scope: ExtractScope, archive: ArchiveDescriptor, password: String?, destination: Uri): Flow<EngineEvent>
    fun pack(files: List<StagedFile>, options: PackOptions, destination: Uri): Flow<EngineEvent>
}

class ArchiveEngineRegistry {
    val engines: List<ArchiveEngine> = listOf(
        LibArchiveEngine(),
        PLzmaEngine(),
        UnrarEngine()
    )

    fun reader(format: ArchiveFormat): ArchiveEngine? = engines.firstOrNull { format in it.readableFormats }

    fun writer(format: ArchiveFormat): ArchiveEngine? = engines.firstOrNull { format in it.writableFormats }

    suspend fun inspect(picked: Uri): ArchiveDescriptor {
        val (uri, format) = withContext(Dispatchers.IO) {
            val local = Documents.localize(picked)
            local to ArchiveProbe.sniff(local)
        }
        val engine = reader(format) ?: throw EngineError.NoReader(format.badge)
        return engine.inspect(uri)
    }
}
