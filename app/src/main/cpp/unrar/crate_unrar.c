// Implementation of include/crate_unrar.h on top of UnRAR's dll.hpp.
// Compiled into libcrate.so by CMakeLists.txt together with the UnRAR sources.

#define _UNIX 1
#include <stdlib.h>
#include <string.h>
#include <wchar.h>
#include "dll.hpp"
#include "version.hpp"
#include "crate_unrar.h"

#define CRATE_STRINGIFY_(value) #value
#define CRATE_STRINGIFY(value) CRATE_STRINGIFY_(value)

// Keep the Swift-facing constants in lockstep with the pinned UnRAR release.
_Static_assert(CRATE_RAR_SKIP == RAR_SKIP && CRATE_RAR_TEST == RAR_TEST && CRATE_RAR_EXTRACT == RAR_EXTRACT, "operations");
_Static_assert(CRATE_RAR_END_ARCHIVE == ERAR_END_ARCHIVE && CRATE_RAR_BAD_DATA == ERAR_BAD_DATA, "result codes");
_Static_assert(CRATE_RAR_MISSING_PASSWORD == ERAR_MISSING_PASSWORD && CRATE_RAR_BAD_PASSWORD == ERAR_BAD_PASSWORD, "result codes");
_Static_assert(CRATE_RAR_LARGE_DICT == ERAR_LARGE_DICT && CRATE_RAR_BAD_ARCHIVE == ERAR_BAD_ARCHIVE, "result codes");
_Static_assert(RARVER_BETA == 0, "pin a final UnRAR release, not a beta");
_Static_assert(CRATE_RAR_MSG_PROCESS_DATA == UCM_PROCESSDATA && CRATE_RAR_MSG_CHANGE_VOLUME == UCM_CHANGEVOLUMEW, "messages");
_Static_assert(CRATE_RAR_MSG_NEED_PASSWORD == UCM_NEEDPASSWORDW && CRATE_RAR_MSG_LARGE_DICT == UCM_LARGEDICT, "messages");
_Static_assert(CRATE_RAR_VOLUME_ASK == RAR_VOL_ASK, "volume mode");
_Static_assert(CRATE_RAR_FILE_ENCRYPTED == RHDF_ENCRYPTED && CRATE_RAR_FILE_DIRECTORY == RHDF_DIRECTORY, "file flags");
_Static_assert(CRATE_RAR_ARCHIVE_SOLID == ROADF_SOLID && CRATE_RAR_ARCHIVE_ENC_HEADERS == ROADF_ENCHEADERS, "archive flags");

const char *crate_rar_version(void) {
    return CRATE_STRINGIFY(RARVER_MAJOR) "." CRATE_STRINGIFY(RARVER_MINOR);
}

/// Long enough for any RAR5 path; UnRAR fills it via FileNameEx.
enum { CRATE_RAR_NAME_CAPACITY = 32768 };

struct crate_rar {
    HANDLE handle;
    struct RARHeaderDataEx header;
    wchar_t *name;
};

crate_rar *crate_rar_open(const wchar_t *path, int extract, crate_rar_callback callback, long context,
                          unsigned int *archive_flags, int *result) {
    struct RAROpenArchiveDataEx data;
    memset(&data, 0, sizeof data);
    data.ArcNameW = (wchar_t *)path;
    data.OpenMode = extract ? RAR_OM_EXTRACT : RAR_OM_LIST;
    data.Callback = (UNRARCALLBACK)callback;
    data.UserData = context;

    HANDLE handle = RAROpenArchiveEx(&data);
    *result = (int)data.OpenResult;
    *archive_flags = data.Flags;
    if (handle == NULL) return NULL;

    crate_rar *rar = calloc(1, sizeof *rar);
    wchar_t *name = calloc(CRATE_RAR_NAME_CAPACITY, sizeof(wchar_t));
    if (rar == NULL || name == NULL) {
        free(rar);
        free(name);
        RARCloseArchive(handle);
        *result = ERAR_NO_MEMORY;
        return NULL;
    }
    rar->handle = handle;
    rar->name = name;
    return rar;
}

int crate_rar_read_header(crate_rar *rar) {
    memset(&rar->header, 0, sizeof rar->header);
    rar->name[0] = 0;
    rar->header.FileNameEx = rar->name;
    rar->header.FileNameExSize = CRATE_RAR_NAME_CAPACITY;
    return RARReadHeaderEx(rar->handle, &rar->header);
}

int crate_rar_process(crate_rar *rar, int operation, const wchar_t *dest_name) {
    return RARProcessFileW(rar->handle, operation, NULL, (wchar_t *)dest_name);
}

void crate_rar_close(crate_rar *rar) {
    if (rar == NULL) return;
    RARCloseArchive(rar->handle);
    free(rar->name);
    free(rar);
}

const wchar_t *crate_rar_name(const crate_rar *rar) {
    return rar->name[0] != 0 ? rar->name : rar->header.FileNameW;
}

uint64_t crate_rar_unpacked_size(const crate_rar *rar) {
    return ((uint64_t)rar->header.UnpSizeHigh << 32) | rar->header.UnpSize;
}

uint64_t crate_rar_packed_size(const crate_rar *rar) {
    return ((uint64_t)rar->header.PackSizeHigh << 32) | rar->header.PackSize;
}

unsigned int crate_rar_flags(const crate_rar *rar) { return rar->header.Flags; }
unsigned int crate_rar_crc32(const crate_rar *rar) { return rar->header.FileCRC; }
unsigned int crate_rar_method(const crate_rar *rar) { return rar->header.Method; }
unsigned int crate_rar_unpack_version(const crate_rar *rar) { return rar->header.UnpVer; }
unsigned int crate_rar_redirect_type(const crate_rar *rar) { return rar->header.RedirType; }

uint64_t crate_rar_modified_filetime(const crate_rar *rar) {
    return ((uint64_t)rar->header.MtimeHigh << 32) | rar->header.MtimeLow;
}

// MARK: - Descriptor-backed archives (Android)

#include <fcntl.h>
#include <stdarg.h>
#include <stdio.h>
#include <unistd.h>

// Android hands CRATE a picked archive as a file descriptor, not a path, and
// UnRAR only opens archives by name. CMake compiles UnRAR's file.cpp with
// `open` routed here: a name of the form /crate-fd/<n>.rar resolves to a
// duplicate of descriptor <n>; every other name goes to the real open(2).
int crate_rar_hook_open(const char *path, int flags, ...) {
    int fd = -1;
    char tail = 0;
    if (path != NULL && sscanf(path, CRATE_RAR_FD_PREFIX "%d.ra%c", &fd, &tail) == 2 && tail == 'r' && fd >= 0) {
        int copy = fcntl(fd, F_DUPFD_CLOEXEC, 0);
        if (copy >= 0) lseek(copy, 0, SEEK_SET);
        return copy;
    }
    mode_t mode = 0;
    if (flags & O_CREAT) {
        va_list arguments;
        va_start(arguments, flags);
        mode = (mode_t)va_arg(arguments, int);
        va_end(arguments);
    }
    return open(path, flags, mode);
}
