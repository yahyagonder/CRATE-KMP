// A thin, aligned C layer over RARLAB's UnRAR library (dll.hpp) for the JNI layer.
// UnRAR's own structs are #pragma pack(1) and carry 1024-element name arrays;
// this shim keeps them behind an opaque handle and plain getters.
// Constants mirror dll.hpp and are checked against it at compile time in
// shim/crate_unrar.c.

#ifndef CRATE_UNRAR_H
#define CRATE_UNRAR_H

#include <stdint.h>
#include <wchar.h>

// Operations for crate_rar_process.
#define CRATE_RAR_SKIP     0
#define CRATE_RAR_TEST     1
#define CRATE_RAR_EXTRACT  2

// Result codes (ERAR_*).
#define CRATE_RAR_OK               0
#define CRATE_RAR_END_ARCHIVE     10
#define CRATE_RAR_NO_MEMORY       11
#define CRATE_RAR_BAD_DATA        12
#define CRATE_RAR_BAD_ARCHIVE     13
#define CRATE_RAR_UNKNOWN_FORMAT  14
#define CRATE_RAR_EOPEN           15
#define CRATE_RAR_ECREATE         16
#define CRATE_RAR_ECLOSE          17
#define CRATE_RAR_EREAD           18
#define CRATE_RAR_EWRITE          19
#define CRATE_RAR_SMALL_BUF       20
#define CRATE_RAR_UNKNOWN         21
#define CRATE_RAR_MISSING_PASSWORD 22
#define CRATE_RAR_EREFERENCE      23
#define CRATE_RAR_BAD_PASSWORD    24
#define CRATE_RAR_LARGE_DICT      25

// Callback messages (UCM_*).
#define CRATE_RAR_MSG_PROCESS_DATA   1
#define CRATE_RAR_MSG_CHANGE_VOLUME  3
#define CRATE_RAR_MSG_NEED_PASSWORD  4
#define CRATE_RAR_MSG_LARGE_DICT     5
#define CRATE_RAR_VOLUME_ASK         0

// Per-file flags (RHDF_*).
#define CRATE_RAR_FILE_SPLIT_BEFORE  0x01
#define CRATE_RAR_FILE_SPLIT_AFTER   0x02
#define CRATE_RAR_FILE_ENCRYPTED     0x04
#define CRATE_RAR_FILE_SOLID         0x10
#define CRATE_RAR_FILE_DIRECTORY     0x20

// Archive flags (ROADF_*).
#define CRATE_RAR_ARCHIVE_VOLUME        0x0001
#define CRATE_RAR_ARCHIVE_LOCK          0x0004
#define CRATE_RAR_ARCHIVE_SOLID         0x0008
#define CRATE_RAR_ARCHIVE_RECOVERY      0x0040
#define CRATE_RAR_ARCHIVE_ENC_HEADERS   0x0080
#define CRATE_RAR_ARCHIVE_FIRST_VOLUME  0x0100

/// message, user context, then the message's two parameters (see UCM_* in dll.hpp).
typedef int (*crate_rar_callback)(unsigned int message, long context, long p1, long p2);

typedef struct crate_rar crate_rar;

/// Archive names of the form CRATE_RAR_FD_PREFIX "<n>.rar" open descriptor <n>
/// instead of a path (see crate_rar_hook_open in crate_unrar.c).
#define CRATE_RAR_FD_PREFIX "/crate-fd/"

/// The linked UnRAR release, e.g. "7.23".
const char * _Nonnull crate_rar_version(void);

/// Opens an archive for listing (`extract` = 0) or for testing/extracting (`extract` = 1).
/// Returns NULL on failure with the reason in `result`.
crate_rar * _Nullable crate_rar_open(const wchar_t * _Nonnull path, int extract,
                                     crate_rar_callback _Nullable callback, long context,
                                     unsigned int * _Nonnull archive_flags, int * _Nonnull result);

/// Reads the next file header; CRATE_RAR_END_ARCHIVE when there are no more.
int crate_rar_read_header(crate_rar * _Nonnull rar);

/// Skips, tests or extracts the current file. `dest_name` is the full output path for EXTRACT.
int crate_rar_process(crate_rar * _Nonnull rar, int operation, const wchar_t * _Nullable dest_name);

void crate_rar_close(crate_rar * _Nullable rar);

// Getters for the most recently read header.
const wchar_t * _Nonnull crate_rar_name(const crate_rar * _Nonnull rar);
uint64_t crate_rar_unpacked_size(const crate_rar * _Nonnull rar);
uint64_t crate_rar_packed_size(const crate_rar * _Nonnull rar);
unsigned int crate_rar_flags(const crate_rar * _Nonnull rar);
unsigned int crate_rar_crc32(const crate_rar * _Nonnull rar);
unsigned int crate_rar_method(const crate_rar * _Nonnull rar);
unsigned int crate_rar_unpack_version(const crate_rar * _Nonnull rar);
/// Link type: 0 for a regular file, otherwise a symlink, junction, hard link or file copy.
unsigned int crate_rar_redirect_type(const crate_rar * _Nonnull rar);
/// Modification time as a Windows FILETIME (100 ns ticks since 1601-01-01 UTC).
uint64_t crate_rar_modified_filetime(const crate_rar * _Nonnull rar);

#endif
