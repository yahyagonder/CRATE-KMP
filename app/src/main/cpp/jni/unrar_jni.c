// UnrarNative: a binding over CRATE's UnRAR shim (unrar/crate_unrar.h), the
// same shim the iOS engine uses. UnRAR's callbacks are answered here in C —
// the key, the decoded bytes, ABORT, missing volumes — so decoded data never
// has to cross into Kotlin a chunk at a time.

#include "crate_jni.h"
#include "crate_unrar.h"

#include <errno.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

// Session state bits reported by `state`.
enum {
    STATE_MISSING_VOLUME = 1,
    STATE_LARGE_DICTIONARY = 2,
    STATE_TRUNCATED = 4,
    STATE_WRITE_FAILED = 8,
};

typedef struct crate_session {
    crate_rar *rar;
    wchar_t *password;
    size_t password_length;
    atomic_bool aborted;
    int state;

    // Where decoded bytes go during TEST: a descriptor, a capped memory buffer, or nowhere.
    int out_fd;
    unsigned char *capture;
    size_t capture_size;
    size_t capture_limit;
    bool capturing;

    crate_progress progress;
    int64_t decoded;
    int64_t total;
} crate_session;

static crate_session *session_of(jlong handle) { return (crate_session *)(intptr_t)handle; }

static bool write_all(int fd, const unsigned char *bytes, size_t count) {
    while (count > 0) {
        ssize_t written = write(fd, bytes, count);
        if (written < 0) {
            if (errno == EINTR) continue;
            return false;
        }
        bytes += written;
        count -= (size_t)written;
    }
    return true;
}

static int session_callback(unsigned int message, long context, long p1, long p2) {
    crate_session *self = (crate_session *)context;
    switch ((int)message) {
    case CRATE_RAR_MSG_PROCESS_DATA: {
        if (atomic_load(&self->aborted)) return -1;
        const unsigned char *bytes = (const unsigned char *)p1;
        size_t count = (size_t)p2;
        if (self->capturing) {
            size_t room = self->capture_limit - self->capture_size;
            size_t take = count < room ? count : room;
            if (take > 0) {
                unsigned char *grown = realloc(self->capture, self->capture_size + take);
                if (grown == NULL) return -1;
                self->capture = grown;
                memcpy(self->capture + self->capture_size, bytes, take);
                self->capture_size += take;
            }
            if (count > room) {
                // PEEK has what it needs; stopping early is not an error.
                self->state |= STATE_TRUNCATED;
                return -1;
            }
        } else if (self->out_fd >= 0 && !write_all(self->out_fd, bytes, count)) {
            self->state |= STATE_WRITE_FAILED;
            return -1;
        }
        self->decoded += (int64_t)count;
        if (self->total > 0) crate_progress_report(&self->progress, (double)self->decoded / (double)self->total);
        return 1;
    }
    case CRATE_RAR_MSG_NEED_PASSWORD: {
        // No key yet: refuse, and UnRAR reports MISSING_PASSWORD.
        wchar_t *buffer = (wchar_t *)p1;
        if (self->password == NULL || buffer == NULL || p2 <= 0) return -1;
        size_t count = self->password_length < (size_t)p2 - 1 ? self->password_length : (size_t)p2 - 1;
        memcpy(buffer, self->password, count * sizeof(wchar_t));
        buffer[count] = 0;
        return 1;
    }
    case CRATE_RAR_MSG_CHANGE_VOLUME:
        // Only the one picked document is reachable; a missing next part ends the run.
        if ((int)p2 == CRATE_RAR_VOLUME_ASK) {
            self->state |= STATE_MISSING_VOLUME;
            return -1;
        }
        return 1;
    case CRATE_RAR_MSG_LARGE_DICT:
        // RAR7 dictionaries beyond UnRAR's default cap could exhaust a phone's memory.
        self->state |= STATE_LARGE_DICTIONARY;
        return 0;
    default:
        return 0;
    }
}

/// UTF-16 (Java) to NUL-terminated UTF-32 (wchar_t on Android).
static wchar_t *wide_from_string(JNIEnv *env, jstring text, size_t *length_out) {
    jsize units = (*env)->GetStringLength(env, text);
    const jchar *chars = (*env)->GetStringChars(env, text, NULL);
    wchar_t *wide = calloc((size_t)units + 1, sizeof(wchar_t));
    size_t length = 0;
    for (jsize index = 0; chars != NULL && wide != NULL && index < units; index++) {
        uint32_t unit = chars[index];
        if (unit >= 0xD800 && unit <= 0xDBFF && index + 1 < units && chars[index + 1] >= 0xDC00 && chars[index + 1] <= 0xDFFF) {
            unit = 0x10000 + ((unit - 0xD800) << 10) + (chars[index + 1] - 0xDC00);
            index++;
        }
        wide[length++] = (wchar_t)unit;
    }
    if (chars != NULL) (*env)->ReleaseStringChars(env, text, chars);
    if (length_out != NULL) *length_out = length;
    return wide;
}

/// UTF-32 to a Java string.
static jstring string_from_wide(JNIEnv *env, const wchar_t *wide) {
    size_t length = wcslen(wide);
    jchar *units = malloc((length * 2 + 1) * sizeof(jchar));
    if (units == NULL) return NULL;
    jsize count = 0;
    for (size_t index = 0; index < length; index++) {
        uint32_t scalar = (uint32_t)wide[index];
        if (scalar >= 0x10000 && scalar <= 0x10FFFF) {
            scalar -= 0x10000;
            units[count++] = (jchar)(0xD800 + (scalar >> 10));
            units[count++] = (jchar)(0xDC00 + (scalar & 0x3FF));
        } else {
            units[count++] = (jchar)scalar;
        }
    }
    jstring result = (*env)->NewString(env, units, count);
    free(units);
    return result;
}

static jbyteArray native_version(JNIEnv *env, jclass type) {
    (void)type;
    return crate_new_string_bytes(env, crate_rar_version());
}

/// Opens descriptor `fd` for listing or for testing/extracting. Fills `out` with
/// [archive flags, result code]; returns 0 on failure with the reason in the result code.
static jlong session_open(JNIEnv *env, jclass type, jint fd, jboolean extract, jstring password, jobject listener, jlong total, jintArray out) {
    (void)type;
    crate_session *self = calloc(1, sizeof *self);
    if (self == NULL) return 0;
    self->out_fd = -1;
    self->total = total;
    atomic_init(&self->aborted, false);
    if (password != NULL) self->password = wide_from_string(env, password, &self->password_length);
    crate_progress_init(env, &self->progress, listener);

    wchar_t name[64];
    swprintf(name, sizeof name / sizeof name[0], L"" CRATE_RAR_FD_PREFIX "%d.rar", (int)fd);
    unsigned int flags = 0;
    int result = 0;
    self->rar = crate_rar_open(name, extract ? 1 : 0, session_callback, (long)self, &flags, &result);
    jint values[2] = {(jint)flags, (jint)result};
    (*env)->SetIntArrayRegion(env, out, 0, 2, values);
    if (self->rar == NULL) {
        crate_progress_free(env, &self->progress);
        free(self->password);
        free(self);
        return 0;
    }
    return (jlong)(intptr_t)self;
}

static jint session_read_header(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return crate_rar_read_header(session_of(handle)->rar);
}

static jstring session_name(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    return string_from_wide(env, crate_rar_name(session_of(handle)->rar));
}

/// Fills [unpacked size, packed size, flags, CRC-32, method, unpack version, redirect type, FILETIME].
static void session_info(JNIEnv *env, jclass type, jlong handle, jlongArray out) {
    (void)type;
    const crate_rar *rar = session_of(handle)->rar;
    jlong values[8] = {
        (jlong)crate_rar_unpacked_size(rar),
        (jlong)crate_rar_packed_size(rar),
        (jlong)crate_rar_flags(rar),
        (jlong)crate_rar_crc32(rar),
        (jlong)crate_rar_method(rar),
        (jlong)crate_rar_unpack_version(rar),
        (jlong)crate_rar_redirect_type(rar),
        (jlong)crate_rar_modified_filetime(rar),
    };
    (*env)->SetLongArrayRegion(env, out, 0, 8, values);
}

static jint session_skip(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return crate_rar_process(session_of(handle)->rar, CRATE_RAR_SKIP, NULL);
}

/// Test-decodes the current file, checking its checksum. With `out_fd` >= 0 the
/// decoded bytes are written there, which is how CRATE extracts into a document.
static jint session_test(JNIEnv *env, jclass type, jlong handle, jint out_fd) {
    (void)env; (void)type;
    crate_session *self = session_of(handle);
    self->out_fd = out_fd;
    int result = crate_rar_process(self->rar, CRATE_RAR_TEST, NULL);
    self->out_fd = -1;
    return result;
}

/// Decodes up to `limit` bytes of the current file into memory. Fills `out` with the result code.
static jbyteArray session_capture(JNIEnv *env, jclass type, jlong handle, jint limit, jintArray out) {
    (void)type;
    crate_session *self = session_of(handle);
    self->capturing = true;
    self->capture_limit = (size_t)limit;
    self->capture_size = 0;
    jint result = crate_rar_process(self->rar, CRATE_RAR_TEST, NULL);
    self->capturing = false;
    (*env)->SetIntArrayRegion(env, out, 0, 1, &result);
    jbyteArray bytes = crate_new_bytes(env, self->capture != NULL ? self->capture : (const unsigned char *)"", self->capture_size);
    free(self->capture);
    self->capture = NULL;
    self->capture_size = 0;
    return bytes;
}

static void session_abort(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    atomic_store(&session_of(handle)->aborted, true);
}

static jint session_state(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return session_of(handle)->state;
}

static void session_close(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_session *self = session_of(handle);
    if (self == NULL) return;
    crate_rar_close(self->rar);
    crate_progress_free(env, &self->progress);
    if (self->password != NULL) {
        memset(self->password, 0, self->password_length * sizeof(wchar_t));
        free(self->password);
    }
    free(self->capture);
    free(self);
}

bool crate_register_unrar(JNIEnv *env) {
    static const JNINativeMethod methods[] = {
        {"version", "()[B", (void *)native_version},
        {"open", "(IZLjava/lang/String;L" CRATE_PACKAGE "NativeProgress;J[I)J", (void *)session_open},
        {"readHeader", "(J)I", (void *)session_read_header},
        {"name", "(J)Ljava/lang/String;", (void *)session_name},
        {"info", "(J[J)V", (void *)session_info},
        {"skip", "(J)I", (void *)session_skip},
        {"test", "(JI)I", (void *)session_test},
        {"capture", "(JI[I)[B", (void *)session_capture},
        {"abort", "(J)V", (void *)session_abort},
        {"state", "(J)I", (void *)session_state},
        {"close", "(J)V", (void *)session_close},
    };
    jclass type = (*env)->FindClass(env, CRATE_PACKAGE "unrar/UnrarNative");
    return type != NULL && (*env)->RegisterNatives(env, type, methods, sizeof methods / sizeof methods[0]) == JNI_OK;
}
