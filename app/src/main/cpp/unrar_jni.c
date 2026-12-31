/* The bridge between Bookworm and dmc_unrar, for comics in RAR files.
 *
 * Bookworm is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License, version 3. See the file LICENSE. */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

/* a comic page is never this large; keeps a broken or hostile file from filling the memory */
#define DMC_UNRAR_MAX_FILE_SIZE ((uint64_t)256 * 1024u * 1024u)
#include "dmc_unrar.c"

/* a damaged file can keep the unpacking busy for ever: it stops when nothing has come out for this many seconds */
#ifndef PATIENCE
#define PATIENCE 30
#endif
typedef struct { dmc_unrar_archive a; time_t since; unsigned polls; } rar;
typedef struct { rar *r; JNIEnv *env; jobject out; jmethodID write; jbyteArray part; jsize size; } sink;

static time_t now(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec; }
static bool go_on(void *opaque) { rar *r = (rar *)opaque; return (++r->polls & 255) || now() - r->since < PATIENCE; }
static void begin(rar *r) { r->since = now(); r->a.cancel.func = go_on; r->a.cancel.opaque = r; }

static bool give(void *opaque, void **buffer, dmc_unrar_size_t *size, dmc_unrar_size_t n, dmc_unrar_return *err) {
	sink *s = (sink *)opaque; dmc_unrar_size_t at = 0; (void)size;
	while (at < n) {
		jsize k = (n - at) > (dmc_unrar_size_t)s->size ? s->size : (jsize)(n - at);
		(*s->env)->SetByteArrayRegion(s->env, s->part, 0, k, (const jbyte *)*buffer + at);
		(*s->env)->CallVoidMethod(s->env, s->out, s->write, s->part, 0, k);
		if ((*s->env)->ExceptionCheck(s->env)) { *err = DMC_UNRAR_USER_CANCEL; return false; }
		at += k;
	}
	s->r->since = now();
	return true;
}

/* the open archive, or minus the reason why it cannot be opened */
JNIEXPORT jlong JNICALL Java_app_bookworm_data_Rar_open(JNIEnv *env, jclass c, jbyteArray path) {
	(void)c; jsize n = (*env)->GetArrayLength(env, path); char *p = (char *)malloc((size_t)n + 1); rar *r = (rar *)calloc(1, sizeof(rar)); dmc_unrar_return e;
	if (!p || !r) { free(p); free(r); return -(jlong)DMC_UNRAR_ALLOC_FAIL; }
	(*env)->GetByteArrayRegion(env, path, 0, n, (jbyte *)p); p[n] = 0;
	e = dmc_unrar_archive_init(&r->a); begin(r); if (e == DMC_UNRAR_OK) e = dmc_unrar_archive_open_path(&r->a, p);
	if (e == DMC_UNRAR_INVALID_DATA) { /* RAR 2 counts the checksum of some headers differently. The files themselves are still checked. */
		dmc_unrar_archive_close(&r->a); e = dmc_unrar_archive_init(&r->a); begin(r); r->a.disable_header_crc_check = true;
		if (e == DMC_UNRAR_OK) e = dmc_unrar_archive_open_path(&r->a, p);
	}
	free(p); if (e != DMC_UNRAR_OK) { dmc_unrar_archive_close(&r->a); free(r); return -(jlong)e; }
	return (jlong)(intptr_t)r;
}

JNIEXPORT void JNICALL Java_app_bookworm_data_Rar_close(JNIEnv *env, jclass c, jlong h) {
	(void)env; (void)c; rar *r = (rar *)(intptr_t)h; dmc_unrar_archive_close(&r->a); free(r);
}

JNIEXPORT jint JNICALL Java_app_bookworm_data_Rar_count(JNIEnv *env, jclass c, jlong h) {
	(void)env; (void)c; return (jint)dmc_unrar_get_file_count(&((rar *)(intptr_t)h)->a);
}

/* the name in UTF-8, or null for a folder */
JNIEXPORT jbyteArray JNICALL Java_app_bookworm_data_Rar_name(JNIEnv *env, jclass c, jlong h, jint i) {
	(void)c; dmc_unrar_archive *a = &((rar *)(intptr_t)h)->a; dmc_unrar_size_t n; char *p; jbyteArray out = NULL;
	if (dmc_unrar_file_is_directory(a, i) || !(n = dmc_unrar_get_filename(a, i, NULL, 0)) || !(p = (char *)malloc(n + 1))) return NULL;
	n = dmc_unrar_get_filename(a, i, p, n); p[n] = 0; n = strlen(p);
	if ((out = (*env)->NewByteArray(env, (jsize)n))) (*env)->SetByteArrayRegion(env, out, 0, (jsize)n, (const jbyte *)p);
	free(p); return out;
}

/* 0 when this file can be taken out, or the reason why not */
JNIEXPORT jint JNICALL Java_app_bookworm_data_Rar_check(JNIEnv *env, jclass c, jlong h, jint i) {
	(void)env; (void)c; return (jint)dmc_unrar_file_is_supported(&((rar *)(intptr_t)h)->a, i);
}

JNIEXPORT jint JNICALL Java_app_bookworm_data_Rar_extract(JNIEnv *env, jclass c, jlong h, jint i, jobject out) {
	(void)c; sink s; rar *r = (rar *)(intptr_t)h; s.r = r; s.env = env; s.out = out; s.size = 65536;
	s.write = (*env)->GetMethodID(env, (*env)->GetObjectClass(env, out), "write", "([BII)V"); if (!s.write) return DMC_UNRAR_WRITE_FAIL;
	s.part = (*env)->NewByteArray(env, s.size); if (!s.part) return DMC_UNRAR_ALLOC_FAIL;
	begin(r); return (jint)dmc_unrar_extract_file_with_callback(&r->a, i, NULL, 65536, NULL, true, &s, give);
}

/* 1 when the reason is a password, 2 when a part of a set is missing or split, 3 for a link, else 0 */
JNIEXPORT jint JNICALL Java_app_bookworm_data_Rar_kind(JNIEnv *env, jclass c, jint e) {
	(void)env; (void)c;
	switch ((dmc_unrar_return)e) {
	case DMC_UNRAR_ARCHIVE_UNSUPPORTED_ENCRYPTED: case DMC_UNRAR_FILE_UNSUPPORTED_ENCRYPTED: return 1;
	case DMC_UNRAR_ARCHIVE_UNSUPPORTED_VOLUMES: case DMC_UNRAR_FILE_UNSUPPORTED_SPLIT: return 2;
	case DMC_UNRAR_FILE_UNSUPPORTED_LINK: return 3;
	default: return 0;
	}
}

JNIEXPORT jstring JNICALL Java_app_bookworm_data_Rar_reason(JNIEnv *env, jclass c, jint e) {
	(void)c; return (*env)->NewStringUTF(env, dmc_unrar_strerror((dmc_unrar_return)e));
}
