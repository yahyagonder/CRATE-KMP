// LibArchiveNative: a thin binding over libarchive's C API. The logic lives in
// Kotlin (LibArchiveEngine.kt), the same way the iOS engine calls libarchive
// straight from Swift. Archives are opened by file descriptor because Android
// hands CRATE picked documents, not paths.

#include "crate_jni.h"

#include <archive.h>
#include <archive_entry.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <time.h>

// MARK: Reader

typedef struct crate_reader {
    struct archive *archive;
    struct archive_entry *entry;
    unsigned char *buffer;
    size_t capacity;
} crate_reader;

static crate_reader *reader_of(jlong handle) { return (crate_reader *)(intptr_t)handle; }

static jbyteArray native_version(JNIEnv *env, jclass type) {
    (void)type;
    return crate_new_string_bytes(env, archive_version_string());
}

/// "libarchive 3.x zlib/… liblzma/… bz2lib/… mbedtls/…": the libraries linked into this build.
static jbyteArray native_version_details(JNIEnv *env, jclass type) {
    (void)type;
    return crate_new_string_bytes(env, archive_version_details());
}

/// Returns a handle even when the open fails, so the caller can read the error; 0 only when out of memory.
static jlong read_open(JNIEnv *env, jclass type, jint fd, jbyteArray password, jboolean raw, jint block_size, jintArray status_out) {
    (void)type;
    crate_reader *reader = calloc(1, sizeof *reader);
    struct archive *archive = archive_read_new();
    if (reader == NULL || archive == NULL) {
        free(reader);
        if (archive != NULL) archive_read_free(archive);
        return 0;
    }
    reader->archive = archive;
    archive_read_support_filter_all(archive);
    if (raw) {
        archive_read_support_format_raw(archive);
    } else {
        archive_read_support_format_all(archive);
    }
    char *passphrase = crate_copy_bytes(env, password);
    if (passphrase != NULL) {
        archive_read_add_passphrase(archive, passphrase);
        memset(passphrase, 0, strlen(passphrase));
        free(passphrase);
    }
    jint status = archive_read_open_fd(archive, fd, (size_t)block_size);
    (*env)->SetIntArrayRegion(env, status_out, 0, 1, &status);
    return (jlong)(intptr_t)reader;
}

static jbyteArray read_error(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    return crate_new_string_bytes(env, archive_error_string(reader_of(handle)->archive));
}

static jint read_next_header(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    crate_reader *reader = reader_of(handle);
    reader->entry = NULL;
    return archive_read_next_header(reader->archive, &reader->entry);
}

/// The entry's path when libarchive knows its encoding; NULL for unmarked legacy names.
static jbyteArray entry_path_utf8(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_reader *reader = reader_of(handle);
    return reader->entry == NULL ? NULL : crate_new_string_bytes(env, archive_entry_pathname_utf8(reader->entry));
}

/// The entry's path as the raw bytes stored in the archive.
static jbyteArray entry_path_raw(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_reader *reader = reader_of(handle);
    return reader->entry == NULL ? NULL : crate_new_string_bytes(env, archive_entry_pathname(reader->entry));
}

/// Fills [size, mtime, file type, permissions, is encrypted].
static void entry_info(JNIEnv *env, jclass type, jlong handle, jlongArray out) {
    (void)type;
    crate_reader *reader = reader_of(handle);
    if (reader->entry == NULL) return;
    jlong values[5] = {
        (jlong)archive_entry_size(reader->entry),
        (jlong)archive_entry_mtime(reader->entry),
        (jlong)(archive_entry_filetype(reader->entry) & AE_IFMT),
        (jlong)archive_entry_perm(reader->entry),
        (jlong)(archive_entry_is_encrypted(reader->entry) != 0),
    };
    (*env)->SetLongArrayRegion(env, out, 0, 5, values);
}

static jint read_skip(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return archive_read_data_skip(reader_of(handle)->archive);
}

/// Reads the current entry's next chunk into `target`; 0 at the end of the entry, negative on error.
static jint read_data(JNIEnv *env, jclass type, jlong handle, jbyteArray target, jint length) {
    (void)type;
    crate_reader *reader = reader_of(handle);
    if (reader->capacity < (size_t)length) {
        unsigned char *grown = realloc(reader->buffer, (size_t)length);
        if (grown == NULL) return ARCHIVE_FATAL;
        reader->buffer = grown;
        reader->capacity = (size_t)length;
    }
    la_ssize_t count = archive_read_data(reader->archive, reader->buffer, (size_t)length);
    if (count > 0) (*env)->SetByteArrayRegion(env, target, 0, (jsize)count, (const jbyte *)reader->buffer);
    return (jint)count;
}

static void read_free(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    crate_reader *reader = reader_of(handle);
    if (reader == NULL) return;
    archive_read_free(reader->archive);
    free(reader->buffer);
    free(reader);
}

// MARK: Writer

static struct archive *writer_of(jlong handle) { return (struct archive *)(intptr_t)handle; }

static jlong write_new(JNIEnv *env, jclass type) {
    (void)env; (void)type;
    return (jlong)(intptr_t)archive_write_new();
}

static jint write_set_format_zip(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return archive_write_set_format_zip(writer_of(handle));
}

static jint write_set_format_pax_restricted(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return archive_write_set_format_pax_restricted(writer_of(handle));
}

static jint write_add_filter_gzip(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return archive_write_add_filter_gzip(writer_of(handle));
}

static jint write_set_options(JNIEnv *env, jclass type, jlong handle, jbyteArray options) {
    (void)type;
    char *text = crate_copy_bytes(env, options);
    jint status = archive_write_set_options(writer_of(handle), text);
    free(text);
    return status;
}

static jint write_set_passphrase(JNIEnv *env, jclass type, jlong handle, jbyteArray password) {
    (void)type;
    char *passphrase = crate_copy_bytes(env, password);
    if (passphrase == NULL) return ARCHIVE_FATAL;
    jint status = archive_write_set_passphrase(writer_of(handle), passphrase);
    memset(passphrase, 0, strlen(passphrase));
    free(passphrase);
    return status;
}

static jint write_open_fd(JNIEnv *env, jclass type, jlong handle, jint fd) {
    (void)env; (void)type;
    return archive_write_open_fd(writer_of(handle), fd);
}

/// Writes a regular-file header. `zero_owner` also pins uid/gid to 0 (metadata scrub).
static jint write_header(JNIEnv *env, jclass type, jlong handle, jbyteArray path, jlong size, jint permissions, jlong mtime, jboolean zero_owner) {
    (void)type;
    struct archive_entry *entry = archive_entry_new();
    char *name = crate_copy_bytes(env, path);
    if (entry == NULL || name == NULL) {
        if (entry != NULL) archive_entry_free(entry);
        free(name);
        return ARCHIVE_FATAL;
    }
    archive_entry_set_pathname_utf8(entry, name);
    archive_entry_set_filetype(entry, AE_IFREG);
    archive_entry_set_size(entry, (la_int64_t)size);
    archive_entry_set_perm(entry, (mode_t)permissions);
    archive_entry_set_mtime(entry, (time_t)mtime, 0);
    if (zero_owner) {
        archive_entry_set_uid(entry, 0);
        archive_entry_set_gid(entry, 0);
    }
    jint status = archive_write_header(writer_of(handle), entry);
    archive_entry_free(entry);
    free(name);
    return status;
}

static jint write_data(JNIEnv *env, jclass type, jlong handle, jbyteArray source, jint length) {
    (void)type;
    jbyte *bytes = (*env)->GetByteArrayElements(env, source, NULL);
    if (bytes == NULL) return ARCHIVE_FATAL;
    la_ssize_t count = archive_write_data(writer_of(handle), bytes, (size_t)length);
    (*env)->ReleaseByteArrayElements(env, source, bytes, JNI_ABORT);
    return (jint)count;
}

static jint write_close(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return archive_write_close(writer_of(handle));
}

static jbyteArray write_error(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    return crate_new_string_bytes(env, archive_error_string(writer_of(handle)));
}

static void write_free(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    if (handle != 0) archive_write_free(writer_of(handle));
}

// MARK: Files

/// Stamps an open file with a modification time; the document APIs have no call for it.
static jboolean set_modified(JNIEnv *env, jclass type, jint fd, jlong seconds) {
    (void)env; (void)type;
    struct timespec times[2] = {{.tv_sec = 0, .tv_nsec = UTIME_OMIT}, {.tv_sec = (time_t)seconds, .tv_nsec = 0}};
    return futimens(fd, times) == 0;
}

bool crate_register_libarchive(JNIEnv *env) {
    static const JNINativeMethod methods[] = {
        {"version", "()[B", (void *)native_version},
        {"versionDetails", "()[B", (void *)native_version_details},
        {"readOpen", "(I[BZI[I)J", (void *)read_open},
        {"readError", "(J)[B", (void *)read_error},
        {"readNextHeader", "(J)I", (void *)read_next_header},
        {"entryPathUtf8", "(J)[B", (void *)entry_path_utf8},
        {"entryPathRaw", "(J)[B", (void *)entry_path_raw},
        {"entryInfo", "(J[J)V", (void *)entry_info},
        {"readSkip", "(J)I", (void *)read_skip},
        {"readData", "(J[BI)I", (void *)read_data},
        {"readFree", "(J)V", (void *)read_free},
        {"writeNew", "()J", (void *)write_new},
        {"writeSetFormatZip", "(J)I", (void *)write_set_format_zip},
        {"writeSetFormatPaxRestricted", "(J)I", (void *)write_set_format_pax_restricted},
        {"writeAddFilterGzip", "(J)I", (void *)write_add_filter_gzip},
        {"writeSetOptions", "(J[B)I", (void *)write_set_options},
        {"writeSetPassphrase", "(J[B)I", (void *)write_set_passphrase},
        {"writeOpenFd", "(JI)I", (void *)write_open_fd},
        {"writeHeader", "(J[BJIJZ)I", (void *)write_header},
        {"writeData", "(J[BI)I", (void *)write_data},
        {"writeClose", "(J)I", (void *)write_close},
        {"writeError", "(J)[B", (void *)write_error},
        {"writeFree", "(J)V", (void *)write_free},
        {"setModified", "(IJ)Z", (void *)set_modified},
    };
    jclass type = (*env)->FindClass(env, CRATE_PACKAGE "libarchive/LibArchiveNative");
    return type != NULL && (*env)->RegisterNatives(env, type, methods, sizeof methods / sizeof methods[0]) == JNI_OK;
}
