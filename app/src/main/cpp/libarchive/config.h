// libarchive's build configuration for CRATE on Android: the Android platform
// header libarchive maintains itself (contrib/android/config/android.h), plus
// the codecs and crypto this build links in.

#ifndef CRATE_LIBARCHIVE_CONFIG_H
#define CRATE_LIBARCHIVE_CONFIG_H

#include "android.h"

#define __LIBARCHIVE_CONFIG_H_INCLUDED 1

// 64-bit ABIs only (arm64-v8a, x86_64).
#define SIZEOF_INT 4
#define SIZEOF_LONG 8
#define SIZEOF_SIZE_T 8
#define SIZEOF_SHORT 2
#define SIZEOF_LONG_LONG 8
#define SIZEOF_UNSIGNED 4
#define SIZEOF_UNSIGNED_LONG 8
#define SIZEOF_UNSIGNED_LONG_LONG 8
#define SIZEOF_UNSIGNED_SHORT 2

#define HAVE_INT16_T 1
#define HAVE_INT32_T 1
#define HAVE_INT64_T 1
#define HAVE_INTMAX_T 1
#define HAVE_UINT8_T 1
#define HAVE_UINT16_T 1
#define HAVE_UINT32_T 1
#define HAVE_UINT64_T 1
#define HAVE_UINTMAX_T 1

#define HAVE_FUTIMENS 1
#define HAVE_LANGINFO_H 1
#define HAVE_NL_LANGINFO 1
#define HAVE_LSEEK64 1
#define HAVE_ENDIAN_H 1
#define HAVE_STRNLEN 1
#define HAVE_WCSNLEN 1
#define HAVE_TIMEGM 1
#define HAVE_STRUCT_STAT_ST_MTIM_TV_NSEC 1

// Codecs: zlib (NDK), bzip2 and liblzma (built alongside).
#define HAVE_LIBZ 1
#define HAVE_ZLIB_H 1
#define HAVE_BZLIB_H 1
#define HAVE_LIBBZ2 1
#define HAVE_LZMA_H 1
#define HAVE_LIBLZMA 1

// Crypto for WinZip AES: Mbed TLS (AES, HMAC-SHA1, PBKDF2).
#define HAVE_LIBMBEDCRYPTO 1
#define HAVE_MBEDTLS_AES_H 1
#define HAVE_MBEDTLS_MD_H 1
#define HAVE_MBEDTLS_PKCS5_H 1
#define HAVE_MBEDTLS_VERSION_H 1

#endif
