//
//  FileKind.kt
//  crate
//
//  File-type inference and compressibility. Icons live in the design system
//  (`FileKind.icon`), so the model stays free of UI types.
//

package com.inkcreative.crate.models

enum class FileKind {
    SCREENPLAY, TEXT, MARKDOWN, PDF, AUDIO_PCM, AUDIO_COMPRESSED, VIDEO, IMAGE, DESIGN,
    CONFIG, CHECKSUM, LIBRARY, CODE, ARCHIVE, BINARY, PROJECT, JUNK, FOLDER, GENERIC;

    /// Fraction a perfect codec could save on this kind of payload.
    val compressibility: Double
        get() = when (this) {
            SCREENPLAY, TEXT, MARKDOWN, CONFIG, CODE, CHECKSUM -> 0.74
            JUNK -> 0.9
            PROJECT -> 0.6
            BINARY, LIBRARY -> 0.55
            DESIGN, FOLDER -> 0.42
            AUDIO_PCM -> 0.22
            GENERIC -> 0.3
            PDF -> 0.08
            AUDIO_COMPRESSED, IMAGE, VIDEO, ARCHIVE -> 0.02
        }

    companion object {
        fun isSystemJunk(path: String): Boolean {
            val name = path.split('/').lastOrNull { it.isNotEmpty() } ?: path
            return name == ".DS_Store" || name == "Thumbs.db" || name == "desktop.ini" ||
                name.startsWith("._") || path.startsWith("__MACOSX/") || path.contains("/__MACOSX/")
        }

        fun infer(fileName: String): FileKind {
            if (isSystemJunk(fileName)) return JUNK
            // Like NSString.pathExtension: a leading dot is a hidden file, not an extension.
            val dot = fileName.lastIndexOf('.')
            val extension = if (dot > 0) fileName.substring(dot + 1).lowercase() else ""
            return when (extension) {
                "fdx", "fountain", "celtx" -> SCREENPLAY
                "txt", "rtf", "log" -> TEXT
                "md", "markdown" -> MARKDOWN
                "pdf" -> PDF
                "wav", "aif", "aiff" -> AUDIO_PCM
                "m4a", "mp3", "aac", "flac", "ogg", "opus" -> AUDIO_COMPRESSED
                "mov", "mp4", "m4v" -> VIDEO
                "png", "jpg", "jpeg", "heic", "gif", "tiff", "webp" -> IMAGE
                "psd", "key", "sketch", "fig", "ai" -> DESIGN
                "plist", "json", "xml", "yaml", "yml" -> CONFIG
                "sha256", "sha1", "md5", "sig" -> CHECKSUM
                "dylib", "so", "a" -> LIBRARY
                "swift", "kt", "c", "h", "m", "py", "js", "ts", "sh" -> CODE
                "zip", "rar", "7z", "gz", "tgz", "tar", "xz", "bz2" -> ARCHIVE
                "syx", "bin", "dat", "db" -> BINARY
                "logicx", "als", "ptx" -> PROJECT
                "" -> if (fileName == "ProjectData") PROJECT else BINARY
                else -> GENERIC
            }
        }
    }
}
