// The slice of Mbed TLS libarchive needs to read and write WinZip AES entries:
// AES (CTR is built on the block cipher), HMAC-SHA1 and PBKDF2-HMAC-SHA1.
// Nothing here touches the network; CRATE has no INTERNET permission.

#ifndef CRATE_MBEDTLS_CONFIG_H
#define CRATE_MBEDTLS_CONFIG_H

#define MBEDTLS_AES_C
#define MBEDTLS_MD_C
#define MBEDTLS_SHA1_C
#define MBEDTLS_PKCS5_C
// libarchive reports the linked version in its version details.
#define MBEDTLS_VERSION_C

// Hardware AES where the CPU has it (runtime-detected), portable C otherwise.
#define MBEDTLS_HAVE_ASM
#define MBEDTLS_AESCE_C
#define MBEDTLS_AESNI_C

#endif
