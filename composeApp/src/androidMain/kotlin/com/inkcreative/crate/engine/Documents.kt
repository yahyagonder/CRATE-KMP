//
//  Documents.kt
//  crate
//
//  Android's counterpart to the iOS app's security-scoped URLs: picked files and
//  folders are documents (`content://` URIs) reached through the Storage Access
//  Framework, never raw paths. Engines open them as file descriptors.
//

package com.inkcreative.crate.engine

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.inkcreative.crate.app.AndroidAppContext
import com.inkcreative.crate.engine.libarchive.LibArchiveNative
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID

object Documents {
    private val resolver: ContentResolver get() = AndroidAppContext.application.contentResolver

    /// A file found while walking a picked folder.
    class WalkedFile(val uri: Uri, val relativePath: List<String>, val size: Long, val modifiedMillis: Long)

    private class Child(val id: String, val name: String, val isDirectory: Boolean, val size: Long, val modifiedMillis: Long)

    // MARK: Single documents

    fun isTree(uri: Uri): Boolean = uri.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(uri)

    fun displayName(uri: Uri): String {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.lastPathSegment ?: "file"
        return queryString(uri, OpenableColumns.DISPLAY_NAME)
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "file"
    }

    fun size(uri: Uri): Long {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.path?.let { File(it).length() } ?: 0
        queryLong(uri, OpenableColumns.SIZE)?.let { return it }
        return try {
            openRead(uri).use { maxOf(it.statSize, 0) }
        } catch (_: Exception) {
            0
        }
    }

    /// Milliseconds since 1970, or `null` when the provider doesn't say.
    fun modifiedMillis(uri: Uri): Long? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.path?.let { File(it).lastModified() }?.takeIf { it > 0 }
        return queryLong(uri, Document.COLUMN_LAST_MODIFIED)?.takeIf { it > 0 }
    }

    fun openRead(uri: Uri): ParcelFileDescriptor = open(uri, "r")

    fun openWrite(uri: Uri): ParcelFileDescriptor = open(uri, "w")

    private fun open(uri: Uri, mode: String): ParcelFileDescriptor = try {
        resolver.openFileDescriptor(uri, mode)
    } catch (error: SecurityException) {
        throw IOException(error.message ?: "PERMISSION DENIED", error)
    } catch (error: IllegalArgumentException) {
        throw IOException(error.message ?: "DOCUMENT NOT FOUND", error)
    } ?: throw IOException("DOCUMENT PROVIDER RETURNED NOTHING")

    /// Stamps a document that was just written with a modification time (seconds since
    /// 1970). Best effort: the document APIs have no call for this, and a provider that
    /// owns the file itself (the system's own storage provider does) keeps "now".
    fun stamp(descriptor: ParcelFileDescriptor, seconds: Long) {
        if (seconds > 0) LibArchiveNative.setModified(descriptor.fd, seconds)
    }

    fun delete(uri: Uri) {
        try {
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                uri.path?.let { File(it).deleteRecursively() }
            } else {
                DocumentsContract.deleteDocument(resolver, uri)
            }
        } catch (_: Exception) {
            // Best effort: cleanup after a failed run must not mask the real error.
        }
    }

    /// The engines seek inside archives, so the document must be a real file. Cloud
    /// providers may hand out a pipe instead; those are copied into the app's cache once.
    fun localize(uri: Uri): Uri {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri
        openRead(uri).use { descriptor ->
            val seekable = try {
                Os.lseek(descriptor.fileDescriptor, 0, OsConstants.SEEK_CUR)
                OsConstants.S_ISREG(Os.fstat(descriptor.fileDescriptor).st_mode)
            } catch (_: ErrnoException) {
                false
            }
            if (seekable) return uri
            val folder = File(importCache, UUID.randomUUID().toString()).apply { mkdirs() }
            val copy = File(folder, displayName(uri).replace('/', '_'))
            FileInputStream(descriptor.fileDescriptor).use { input ->
                copy.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            }
            return Uri.fromFile(copy)
        }
    }

    // MARK: App-private scratch space

    private val importCache: File get() = File(AndroidAppContext.application.cacheDir, "imports")
    private val workCache: File get() = File(AndroidAppContext.application.cacheDir, "work")

    /// A fresh, empty app-private folder for an operation's temporary files.
    fun newWorkFolder(): File = File(workCache, UUID.randomUUID().toString()).apply { mkdirs() }

    /// Clears leftovers from a previous run; nothing in the cache outlives the process.
    fun purgeCaches() {
        importCache.deleteRecursively()
        workCache.deleteRecursively()
        File(AndroidAppContext.application.cacheDir, "samples").deleteRecursively()
    }

    // MARK: Folders

    fun rootDocument(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    fun treeName(tree: Uri): String {
        queryString(rootDocument(tree), Document.COLUMN_DISPLAY_NAME)?.let { return it }
        val id = DocumentsContract.getTreeDocumentId(tree)
        return id.substringAfterLast('/').substringAfterLast(':').ifEmpty { "folder" }
    }

    /// Visits every regular file under a picked folder, hidden files included.
    fun walk(tree: Uri, visit: (WalkedFile) -> Unit) {
        fun descend(parentId: String, prefix: List<String>) {
            for (child in children(tree, parentId)) {
                val path = prefix + child.name
                if (child.isDirectory) {
                    descend(child.id, path)
                } else {
                    visit(WalkedFile(DocumentsContract.buildDocumentUriUsingTree(tree, child.id), path, child.size, child.modifiedMillis))
                }
            }
        }
        descend(DocumentsContract.getTreeDocumentId(tree), emptyList())
    }

    fun childNames(tree: Uri, folder: Uri): Set<String> =
        children(tree, DocumentsContract.getDocumentId(folder)).mapTo(HashSet()) { it.name }

    private fun children(tree: Uri, parentId: String): List<Child> {
        val listing = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED
        )
        val result = ArrayList<Child>()
        try {
            resolver.query(listing, columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    result += Child(
                        id = id,
                        name = name,
                        isDirectory = cursor.getString(2) == Document.MIME_TYPE_DIR,
                        size = if (cursor.isNull(3)) 0 else cursor.getLong(3),
                        modifiedMillis = if (cursor.isNull(4)) 0 else cursor.getLong(4)
                    )
                }
            }
        } catch (_: Exception) {
            // An unreadable folder contributes nothing, like FileManager's enumerator.
        }
        return result
    }

    private fun queryString(uri: Uri, column: String): String? = try {
        resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun queryLong(uri: Uri, column: String): Long? = try {
        resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    } catch (_: Exception) {
        null
    }
}

/// A folder the user picked as a destination (or one created inside it). Creates
/// nested folders and files by archive path, remembering what it already made.
class DocumentFolder private constructor(private val tree: Uri, val uri: Uri, val name: String) {
    private val folders = HashMap<String, DocumentFolder>()
    private val resolver: ContentResolver get() = AndroidAppContext.application.contentResolver

    /// `name`, then `name 2`, `name 3`… until nothing in this folder is in the way.
    fun uniqueName(stem: String, suffix: String): String {
        val taken = Documents.childNames(tree, uri)
        var candidate = stem + suffix
        var attempt = 2
        while (candidate in taken) {
            candidate = "$stem $attempt$suffix"
            attempt += 1
        }
        return candidate
    }

    fun createFolder(name: String): DocumentFolder {
        val created = try {
            DocumentsContract.createDocument(resolver, uri, Document.MIME_TYPE_DIR, name)
        } catch (error: Exception) {
            throw IOException(error.message ?: name, error)
        } ?: throw IOException(name)
        return DocumentFolder(tree, created, name)
    }

    /// The nested folder at `parts`, creating whatever is missing.
    fun folder(parts: List<String>): DocumentFolder {
        var current = this
        for (part in parts) {
            current = current.folders.getOrPut(part) { current.createFolder(part) }
        }
        return current
    }

    fun createFile(name: String): Uri = try {
        DocumentsContract.createDocument(resolver, uri, "application/octet-stream", name)
    } catch (error: Exception) {
        throw IOException(error.message ?: name, error)
    } ?: throw IOException(name)

    /// Creates the file at an archive path, making its parent folders first.
    fun createFile(parts: List<String>): Uri = folder(parts.dropLast(1)).createFile(parts.last())

    fun delete() = Documents.delete(uri)

    /// `…/parent/name` for console output, when the provider's document ids are paths.
    fun displayPath(child: String? = null): String {
        val id = DocumentsContract.getDocumentId(uri)
        val known = if (':' in id) id.substringAfter(':').split('/').filter { it.isNotEmpty() } else listOf(name)
        val components = if (child != null) known + child else known
        return "…/" + components.takeLast(2).joinToString("/")
    }

    companion object {
        fun root(tree: Uri): DocumentFolder = DocumentFolder(tree, Documents.rootDocument(tree), Documents.treeName(tree))
    }
}
