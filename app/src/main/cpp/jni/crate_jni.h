// Shared plumbing for CRATE's JNI layer.
//
// Strings cross the boundary as UTF-8 byte arrays, never as jstring: JNI's
// "modified UTF-8" cannot carry every file name an archive can hold.

#ifndef CRATE_JNI_H
#define CRATE_JNI_H

#include <jni.h>
#include <stdbool.h>
#include <stddef.h>

#define CRATE_PACKAGE "com/inkcreative/crate/engine/"

/// The calling thread's JNIEnv, attaching the thread to the VM if a library called back on its own.
JNIEnv *crate_env(void);

/// A NUL-terminated copy of a byte array; NULL for a null array. Free with free().
char *crate_copy_bytes(JNIEnv *env, jbyteArray bytes);

/// A byte array holding `length` bytes; NULL if `data` is NULL.
jbyteArray crate_new_bytes(JNIEnv *env, const void *data, size_t length);

/// A byte array holding a C string without its terminator; NULL for NULL.
jbyteArray crate_new_string_bytes(JNIEnv *env, const char *text);

/// Forwards library progress to a Kotlin `NativeProgress`, at most once per 0.5%.
typedef struct crate_progress {
    jobject listener;
    double last;
} crate_progress;

void crate_progress_init(JNIEnv *env, crate_progress *progress, jobject listener);
void crate_progress_report(crate_progress *progress, double value);
void crate_progress_free(JNIEnv *env, crate_progress *progress);

bool crate_register_libarchive(JNIEnv *env);
bool crate_register_plzma(JNIEnv *env);
bool crate_register_unrar(JNIEnv *env);

#endif
