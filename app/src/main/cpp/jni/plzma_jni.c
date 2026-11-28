// PLzmaNative: a thin binding over libplzma's C API, the same API the iOS
// engine calls from Swift. Archives and pack sources are read through
// descriptor-backed in-streams because Android hands CRATE picked documents,
// not paths; libplzma's own path streams are still used for app-private files.

#include "crate_jni.h"

#include <libplzma.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

// MARK: Helpers

/// Reads and clears an object's pending exception.
static jbyteArray take_message(JNIEnv *env, plzma_object *object) {
    if (object->exception == NULL) return NULL;
    jbyteArray message = crate_new_string_bytes(env, plzma_exception_what_utf8_string(object->exception));
    plzma_object_exception_release(object);
    return message;
}

static void progress_callback(void *context, const char *path, const double value) {
    (void)path;
    if (context != NULL) crate_progress_report((crate_progress *)context, value);
}

// MARK: Descriptor in-stream

typedef struct fd_stream {
    int fd;
} fd_stream;

static bool fd_stream_open(void *context) {
    return lseek(((fd_stream *)context)->fd, 0, SEEK_SET) == 0;
}

static void fd_stream_close(void *context) { (void)context; }

static bool fd_stream_seek(void *context, int64_t offset, uint32_t origin, uint64_t *position) {
    off_t result = lseek(((fd_stream *)context)->fd, (off_t)offset, (int)origin);
    if (result < 0) return false;
    *position = (uint64_t)result;
    return true;
}

static bool fd_stream_read(void *context, void *data, uint32_t size, uint32_t *processed) {
    ssize_t count = read(((fd_stream *)context)->fd, data, size);
    if (count < 0) return false;
    *processed = (uint32_t)count;
    return true;
}

// MARK: Decoder

typedef struct crate_decoder {
    plzma_in_stream stream;
    plzma_decoder decoder;
    crate_progress progress;
    fd_stream source;
} crate_decoder;

static crate_decoder *decoder_of(jlong handle) { return (crate_decoder *)(intptr_t)handle; }

static jbyteArray native_version(JNIEnv *env, jclass type) {
    (void)type;
    char text[64];
    snprintf(text, sizeof text, "%d.%d.%d", LIBPLZMA_VERSION_MAJOR, LIBPLZMA_VERSION_MINOR, LIBPLZMA_VERSION_PATCH);
    return crate_new_string_bytes(env, text);
}

/// The descriptor stays owned by the caller and must outlive the decoder.
static jlong decoder_create(JNIEnv *env, jclass type, jint fd, jbyteArray password, jobject listener) {
    (void)type;
    crate_decoder *self = calloc(1, sizeof *self);
    if (self == NULL) return 0;
    self->source.fd = fd;
    crate_progress_init(env, &self->progress, listener);

    plzma_context stream_context = {.context = &self->source, .deinitializer = NULL};
    self->stream = plzma_in_stream_create_with_callbacks(fd_stream_open, fd_stream_close, fd_stream_seek, fd_stream_read, stream_context);
    plzma_context progress_context = {.context = listener != NULL ? &self->progress : NULL, .deinitializer = NULL};
    self->decoder = plzma_decoder_create(&self->stream, plzma_file_type_7z, progress_context);
    if (self->decoder.object != NULL) {
        if (listener != NULL) plzma_decoder_set_progress_delegate_utf8_callback(&self->decoder, progress_callback);
        char *passphrase = crate_copy_bytes(env, password);
        if (passphrase != NULL) {
            plzma_decoder_set_password_utf8_string(&self->decoder, passphrase);
            memset(passphrase, 0, strlen(passphrase));
            free(passphrase);
        }
    }
    return (jlong)(intptr_t)self;
}

static jboolean decoder_is_valid(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return decoder_of(handle)->decoder.object != NULL;
}

static jbyteArray decoder_error(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_decoder *self = decoder_of(handle);
    jbyteArray message = take_message(env, &self->decoder);
    return message != NULL ? message : take_message(env, &self->stream);
}

static jboolean decoder_open(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return plzma_decoder_open(&decoder_of(handle)->decoder);
}

static void decoder_abort(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    plzma_decoder_abort(&decoder_of(handle)->decoder);
}

static jint decoder_count(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return (jint)plzma_decoder_count(&decoder_of(handle)->decoder);
}

static jbyteArray decoder_item_path(JNIEnv *env, jclass type, jlong handle, jint index) {
    (void)type;
    plzma_item item = plzma_decoder_item_at(&decoder_of(handle)->decoder, (plzma_size_t)index);
    if (item.object == NULL) {
        plzma_item_release(&item);
        return NULL;
    }
    plzma_path path = plzma_item_path(&item);
    jbyteArray result = crate_new_string_bytes(env, plzma_path_utf8_string(&path));
    plzma_path_release(&path);
    plzma_item_release(&item);
    return result;
}

/// Fills [size, packed size, CRC-32, modification time, is encrypted, is directory]; false if there is no such item.
static jboolean decoder_item_info(JNIEnv *env, jclass type, jlong handle, jint index, jlongArray out) {
    (void)type;
    plzma_item item = plzma_decoder_item_at(&decoder_of(handle)->decoder, (plzma_size_t)index);
    if (item.object == NULL) {
        plzma_item_release(&item);
        return JNI_FALSE;
    }
    jlong values[6] = {
        (jlong)plzma_item_size(&item),
        (jlong)plzma_item_pack_size(&item),
        (jlong)plzma_item_crc32(&item),
        (jlong)plzma_item_modification_time(&item),
        (jlong)plzma_item_encrypted(&item),
        (jlong)plzma_item_is_dir(&item),
    };
    plzma_item_release(&item);
    (*env)->SetLongArrayRegion(env, out, 0, 6, values);
    return JNI_TRUE;
}

static plzma_item_array item_array(JNIEnv *env, crate_decoder *self, jintArray indices) {
    jsize count = (*env)->GetArrayLength(env, indices);
    plzma_item_array array = plzma_item_array_create((plzma_size_t)count);
    jint *values = (*env)->GetIntArrayElements(env, indices, NULL);
    for (jsize position = 0; values != NULL && position < count; position++) {
        plzma_item item = plzma_decoder_item_at(&self->decoder, (plzma_size_t)values[position]);
        plzma_item_array_add(&array, &item);
        plzma_item_release(&item);
    }
    if (values != NULL) (*env)->ReleaseIntArrayElements(env, indices, values, JNI_ABORT);
    return array;
}

/// Extracts the given items under an app-private folder, keeping their archive paths.
static jboolean decoder_extract(JNIEnv *env, jclass type, jlong handle, jintArray indices, jbyteArray folder) {
    (void)type;
    crate_decoder *self = decoder_of(handle);
    plzma_item_array array = item_array(env, self, indices);
    char *target_path = crate_copy_bytes(env, folder);
    plzma_path target = plzma_path_create_with_utf8_string(target_path);
    bool succeeded = plzma_decoder_extract_items_to_path(&self->decoder, &array, &target, true);
    plzma_path_release(&target);
    plzma_item_array_release(&array);
    free(target_path);
    return succeeded;
}

/// Test-decodes the given items, or every item when `indices` is null.
static jboolean decoder_test(JNIEnv *env, jclass type, jlong handle, jintArray indices) {
    (void)type;
    crate_decoder *self = decoder_of(handle);
    if (indices == NULL) return plzma_decoder_test(&self->decoder);
    plzma_item_array array = item_array(env, self, indices);
    bool succeeded = plzma_decoder_test_items(&self->decoder, &array);
    plzma_item_array_release(&array);
    return succeeded;
}

/// Decodes one item into memory; null if decoding failed.
static jbyteArray decoder_read(JNIEnv *env, jclass type, jlong handle, jint index) {
    (void)type;
    crate_decoder *self = decoder_of(handle);
    plzma_item item = plzma_decoder_item_at(&self->decoder, (plzma_size_t)index);
    plzma_item_out_stream_array map = plzma_item_out_stream_array_create(1);
    plzma_out_stream output = plzma_out_stream_create_memory_stream();
    plzma_item_out_stream_array_add(&map, &item, &output);

    jbyteArray result = NULL;
    if (plzma_decoder_extract_item_out_stream_array(&self->decoder, &map)) {
        plzma_memory content = plzma_out_stream_copy_content(&output);
        if (content.exception != NULL) plzma_exception_release(content.exception);
        if (content.memory != NULL) {
            result = crate_new_bytes(env, content.memory, content.size);
            plzma_free(content.memory);
        } else {
            result = (*env)->NewByteArray(env, 0);
        }
    }
    plzma_out_stream_release(&output);
    plzma_item_out_stream_array_release(&map);
    plzma_item_release(&item);
    return result;
}

static void decoder_release(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_decoder *self = decoder_of(handle);
    if (self == NULL) return;
    plzma_decoder_release(&self->decoder);
    plzma_in_stream_release(&self->stream);
    crate_progress_free(env, &self->progress);
    free(self);
}

// MARK: Encoder

typedef struct crate_encoder {
    plzma_out_stream stream;
    plzma_encoder encoder;
    crate_progress progress;
    /// A Kotlin `PackSourceOpener`; opens pack sources one at a time, when libplzma asks.
    jobject opener;
    jmethodID open_method;
} crate_encoder;

/// One pack source: opened on demand so thousands of files never hold thousands of descriptors.
typedef struct source_stream {
    crate_encoder *owner;
    jint index;
    int fd;
} source_stream;

static crate_encoder *encoder_of(jlong handle) { return (crate_encoder *)(intptr_t)handle; }

static bool source_stream_open(void *context) {
    source_stream *self = context;
    if (self->fd >= 0) return lseek(self->fd, 0, SEEK_SET) == 0;
    JNIEnv *env = crate_env();
    if (env == NULL) return false;
    jint fd = (*env)->CallIntMethod(env, self->owner->opener, self->owner->open_method, self->index);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        return false;
    }
    self->fd = fd;
    return fd >= 0;
}

static void source_stream_close(void *context) {
    source_stream *self = context;
    if (self->fd >= 0) close(self->fd);
    self->fd = -1;
}

static bool source_stream_seek(void *context, int64_t offset, uint32_t origin, uint64_t *position) {
    off_t result = lseek(((source_stream *)context)->fd, (off_t)offset, (int)origin);
    if (result < 0) return false;
    *position = (uint64_t)result;
    return true;
}

static bool source_stream_read(void *context, void *data, uint32_t size, uint32_t *processed) {
    ssize_t count = read(((source_stream *)context)->fd, data, size);
    if (count < 0) return false;
    *processed = (uint32_t)count;
    return true;
}

static void source_stream_free(void *context) {
    source_stream_close(context);
    free(context);
}

/// `output` is an app-private path: 7z rewrites its start header last, so the file must be seekable.
static jlong encoder_create(JNIEnv *env, jclass type, jbyteArray output, jobject listener, jobject opener) {
    (void)type;
    crate_encoder *self = calloc(1, sizeof *self);
    if (self == NULL) return 0;
    crate_progress_init(env, &self->progress, listener);
    self->opener = (*env)->NewGlobalRef(env, opener);
    self->open_method = (*env)->GetMethodID(env, (*env)->GetObjectClass(env, opener), "open", "(I)I");

    char *output_path = crate_copy_bytes(env, output);
    plzma_path path = plzma_path_create_with_utf8_string(output_path);
    self->stream = plzma_out_stream_create_with_path(&path);
    plzma_path_release(&path);
    free(output_path);

    plzma_context context = {.context = &self->progress, .deinitializer = NULL};
    self->encoder = plzma_encoder_create(&self->stream, plzma_file_type_7z, plzma_method_LZMA2, context);
    if (self->encoder.object != NULL) plzma_encoder_set_progress_delegate_utf8_callback(&self->encoder, progress_callback);
    return (jlong)(intptr_t)self;
}

static jboolean encoder_is_valid(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    return encoder_of(handle)->encoder.object != NULL && encoder_of(handle)->open_method != NULL;
}

static jbyteArray encoder_error(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_encoder *self = encoder_of(handle);
    jbyteArray message = take_message(env, &self->encoder);
    return message != NULL ? message : take_message(env, &self->stream);
}

static void encoder_configure(JNIEnv *env, jclass type, jlong handle, jint level, jbyteArray password, jboolean store_timestamps) {
    (void)type;
    plzma_encoder *encoder = &encoder_of(handle)->encoder;
    plzma_encoder_set_compression_level(encoder, (uint8_t)level);
    plzma_encoder_set_should_create_solid_archive(encoder, true);
    plzma_encoder_set_should_compress_header(encoder, true);
    plzma_encoder_set_should_compress_header_full(encoder, true);
    char *passphrase = crate_copy_bytes(env, password);
    if (passphrase != NULL) {
        plzma_encoder_set_password_utf8_string(encoder, passphrase);
        plzma_encoder_set_should_encrypt_content(encoder, true);
        plzma_encoder_set_should_encrypt_header(encoder, true);
        memset(passphrase, 0, strlen(passphrase));
        free(passphrase);
    }
    if (!store_timestamps) {
        plzma_encoder_set_should_store_creation_time(encoder, false);
        plzma_encoder_set_should_store_access_time(encoder, false);
        plzma_encoder_set_should_store_modification_time(encoder, false);
    }
}

/// Queues pack source `index` under `archive_path`; its bytes are pulled through the opener while compressing.
static void encoder_add(JNIEnv *env, jclass type, jlong handle, jint index, jbyteArray archive_path) {
    (void)type;
    crate_encoder *self = encoder_of(handle);
    source_stream *source = calloc(1, sizeof *source);
    if (source == NULL) return;
    source->owner = self;
    source->index = index;
    source->fd = -1;

    plzma_context context = {.context = source, .deinitializer = source_stream_free};
    plzma_in_stream stream = plzma_in_stream_create_with_callbacks(source_stream_open, source_stream_close, source_stream_seek, source_stream_read, context);
    char *name_text = crate_copy_bytes(env, archive_path);
    plzma_path name = plzma_path_create_with_utf8_string(name_text);
    plzma_encoder_add_stream(&self->encoder, &stream, &name);
    plzma_path_release(&name);
    plzma_in_stream_release(&stream);
    free(name_text);
}

static jboolean encoder_compress(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    plzma_encoder *encoder = &encoder_of(handle)->encoder;
    return plzma_encoder_open(encoder) && plzma_encoder_compress(encoder);
}

static void encoder_abort(JNIEnv *env, jclass type, jlong handle) {
    (void)env; (void)type;
    plzma_encoder_abort(&encoder_of(handle)->encoder);
}

static void encoder_release(JNIEnv *env, jclass type, jlong handle) {
    (void)type;
    crate_encoder *self = encoder_of(handle);
    if (self == NULL) return;
    plzma_encoder_release(&self->encoder);
    plzma_out_stream_release(&self->stream);
    crate_progress_free(env, &self->progress);
    if (self->opener != NULL) (*env)->DeleteGlobalRef(env, self->opener);
    free(self);
}

bool crate_register_plzma(JNIEnv *env) {
    static const JNINativeMethod methods[] = {
        {"version", "()[B", (void *)native_version},
        {"decoderCreate", "(I[BL" CRATE_PACKAGE "NativeProgress;)J", (void *)decoder_create},
        {"decoderIsValid", "(J)Z", (void *)decoder_is_valid},
        {"decoderError", "(J)[B", (void *)decoder_error},
        {"decoderOpen", "(J)Z", (void *)decoder_open},
        {"decoderAbort", "(J)V", (void *)decoder_abort},
        {"decoderCount", "(J)I", (void *)decoder_count},
        {"decoderItemPath", "(JI)[B", (void *)decoder_item_path},
        {"decoderItemInfo", "(JI[J)Z", (void *)decoder_item_info},
        {"decoderExtract", "(J[I[B)Z", (void *)decoder_extract},
        {"decoderTest", "(J[I)Z", (void *)decoder_test},
        {"decoderRead", "(JI)[B", (void *)decoder_read},
        {"decoderRelease", "(J)V", (void *)decoder_release},
        {"encoderCreate", "([BL" CRATE_PACKAGE "NativeProgress;L" CRATE_PACKAGE "plzma/PackSourceOpener;)J", (void *)encoder_create},
        {"encoderIsValid", "(J)Z", (void *)encoder_is_valid},
        {"encoderError", "(J)[B", (void *)encoder_error},
        {"encoderConfigure", "(JI[BZ)V", (void *)encoder_configure},
        {"encoderAdd", "(JI[B)V", (void *)encoder_add},
        {"encoderCompress", "(J)Z", (void *)encoder_compress},
        {"encoderAbort", "(J)V", (void *)encoder_abort},
        {"encoderRelease", "(J)V", (void *)encoder_release},
    };
    jclass type = (*env)->FindClass(env, CRATE_PACKAGE "plzma/PLzmaNative");
    return type != NULL && (*env)->RegisterNatives(env, type, methods, sizeof methods / sizeof methods[0]) == JNI_OK;
}
