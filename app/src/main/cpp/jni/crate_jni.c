// JNI entry point and helpers shared by the three engine bindings.

#include "crate_jni.h"

#include <locale.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>

static JavaVM *crate_vm;
static pthread_key_t crate_thread_key;
static jmethodID crate_progress_method;

static void crate_detach_thread(void *unused) {
    (void)unused;
    (*crate_vm)->DetachCurrentThread(crate_vm);
}

JNIEnv *crate_env(void) {
    JNIEnv *env = NULL;
    if ((*crate_vm)->GetEnv(crate_vm, (void **)&env, JNI_VERSION_1_6) == JNI_OK) return env;
    if ((*crate_vm)->AttachCurrentThread(crate_vm, &env, NULL) != JNI_OK) return NULL;
    // Detach when the library's worker thread exits.
    pthread_setspecific(crate_thread_key, (void *)1);
    return env;
}

char *crate_copy_bytes(JNIEnv *env, jbyteArray bytes) {
    if (bytes == NULL) return NULL;
    jsize length = (*env)->GetArrayLength(env, bytes);
    char *copy = malloc((size_t)length + 1);
    if (copy == NULL) return NULL;
    (*env)->GetByteArrayRegion(env, bytes, 0, length, (jbyte *)copy);
    copy[length] = 0;
    return copy;
}

jbyteArray crate_new_bytes(JNIEnv *env, const void *data, size_t length) {
    if (data == NULL) return NULL;
    jbyteArray array = (*env)->NewByteArray(env, (jsize)length);
    if (array != NULL && length > 0) (*env)->SetByteArrayRegion(env, array, 0, (jsize)length, (const jbyte *)data);
    return array;
}

jbyteArray crate_new_string_bytes(JNIEnv *env, const char *text) {
    return text == NULL ? NULL : crate_new_bytes(env, text, strlen(text));
}

void crate_progress_init(JNIEnv *env, crate_progress *progress, jobject listener) {
    progress->listener = listener != NULL ? (*env)->NewGlobalRef(env, listener) : NULL;
    progress->last = -1;
}

void crate_progress_report(crate_progress *progress, double value) {
    if (progress->listener == NULL) return;
    if (value < 0) value = 0;
    if (value > 1) value = 1;
    if (value - progress->last < 0.005) return;
    progress->last = value;
    JNIEnv *env = crate_env();
    if (env == NULL) return;
    (*env)->CallVoidMethod(env, progress->listener, crate_progress_method, (jdouble)value);
    if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
}

void crate_progress_free(JNIEnv *env, crate_progress *progress) {
    if (progress->listener != NULL) (*env)->DeleteGlobalRef(env, progress->listener);
    progress->listener = NULL;
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)reserved;
    crate_vm = vm;
    JNIEnv *env = NULL;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    pthread_key_create(&crate_thread_key, crate_detach_thread);

    // bionic's default "C" locale is ASCII-only; libarchive and UnRAR convert
    // file names through the C library and need it to speak UTF-8.
    setlocale(LC_CTYPE, "C.UTF-8");

    jclass listener = (*env)->FindClass(env, CRATE_PACKAGE "NativeProgress");
    if (listener == NULL) return JNI_ERR;
    crate_progress_method = (*env)->GetMethodID(env, listener, "report", "(D)V");
    if (crate_progress_method == NULL) return JNI_ERR;

    if (!crate_register_libarchive(env) || !crate_register_plzma(env) || !crate_register_unrar(env)) return JNI_ERR;
    return JNI_VERSION_1_6;
}
