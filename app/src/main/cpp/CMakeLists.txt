# libcrate.so: the three decoder libraries the iOS app uses, built for Android,
# plus the JNI layer that exposes them to Kotlin.
#
#   libarchive  ZIP · TAR · GZ · XZ · BZ2   (BSD 2-Clause)
#   PLzmaSDK    7z                          (MIT · LZMA SDK public domain)
#   UnRAR       RAR, read/extract only      (UnRAR license)
#
# iOS and macOS ship libarchive in the SDK; Android does not, so it is built
# here together with what the system copy brings along on Apple platforms:
# liblzma (xz), bzip2 and a small slice of Mbed TLS for WinZip AES. zlib comes
# from the NDK.

cmake_minimum_required(VERSION 3.22.1)
project(crate LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 11)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

include(cmake/FetchVendor.cmake)

# Pinned sources. PLzmaSDK and UnRAR are the exact revisions the iOS app builds.
crate_fetch(libarchive
    "https://github.com/libarchive/libarchive/releases/download/v3.8.11/libarchive-3.8.11.tar.xz"
    a3dc0872b1b39da34dc18ef1b944f0f11ffd37425d70ae04be679279f1cf43d2)
crate_fetch(xz
    "https://github.com/tukaani-project/xz/releases/download/v5.8.4/xz-5.8.4.tar.xz"
    4ce24038fd4221e0d13bc1a2de7a4db56e90b92b3bf75321f6c14be73f65de4b)
crate_fetch(bzip2
    "https://sourceware.org/pub/bzip2/bzip2-1.0.8.tar.gz"
    ab5a03176ee106d3f0fa90e381da478ddae405918153cca248e682cd0c4a2269)
crate_fetch(mbedtls
    "https://github.com/Mbed-TLS/mbedtls/releases/download/mbedtls-3.6.7/mbedtls-3.6.7.tar.bz2"
    a7e8bcbec0e6f761b4af24f25677626b35f762f68eef79c08677a363212d11f6)
# PLzmaSDK 1.6.2, the commit pinned as the iOS project's Vendor/PLzmaSDK submodule.
crate_fetch(plzma
    "https://github.com/OlehKulykov/PLzmaSDK/archive/4dbac7ac03ffd7f69ea5b03ec149683a351c37a9.tar.gz"
    9c561e22c66e1651c6d26b84568fc89b8dcb14589ad0e3b65469f4e3d17b41f9)
# Tarball 7.2.7 is UnRAR 7.23, the newest final release (RARVER_BETA 0); the
# shim's static assert refuses a beta if this pin ever moves to one.
crate_fetch(unrar
    "https://www.rarlab.com/rar/unrarsrc-7.2.7.tar.gz"
    01d903a7dcf413cb2925696d7796e48e38d471f79bfe7ef3ad2aebf6c12dbefd)

set(VENDOR "${CRATE_VENDOR_DIR}")

# MARK: liblzma (xz) — its own CMake build; only the library target is used.

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(XZ_NLS OFF CACHE BOOL "" FORCE)
set(XZ_DOC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_XZ OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_XZDEC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_LZMADEC OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_LZMAINFO OFF CACHE BOOL "" FORCE)
set(XZ_TOOL_SCRIPTS OFF CACHE BOOL "" FORCE)
add_subdirectory("${VENDOR}/xz" xz EXCLUDE_FROM_ALL)

# MARK: bzip2

add_library(crate_bz2 STATIC
    "${VENDOR}/bzip2/blocksort.c"
    "${VENDOR}/bzip2/huffman.c"
    "${VENDOR}/bzip2/crctable.c"
    "${VENDOR}/bzip2/randtable.c"
    "${VENDOR}/bzip2/compress.c"
    "${VENDOR}/bzip2/decompress.c"
    "${VENDOR}/bzip2/bzlib.c")
target_include_directories(crate_bz2 PUBLIC "${VENDOR}/bzip2")
target_compile_options(crate_bz2 PRIVATE -w)

# MARK: Mbed TLS — only what WinZip AES needs: AES, HMAC-SHA1 and PBKDF2.

add_library(crate_mbedcrypto STATIC
    "${VENDOR}/mbedtls/library/aes.c"
    "${VENDOR}/mbedtls/library/aesce.c"
    "${VENDOR}/mbedtls/library/aesni.c"
    "${VENDOR}/mbedtls/library/constant_time.c"
    "${VENDOR}/mbedtls/library/md.c"
    "${VENDOR}/mbedtls/library/pkcs5.c"
    "${VENDOR}/mbedtls/library/platform_util.c"
    "${VENDOR}/mbedtls/library/sha1.c"
    "${VENDOR}/mbedtls/library/version.c")
target_include_directories(crate_mbedcrypto PUBLIC "${VENDOR}/mbedtls/include" "${CMAKE_CURRENT_SOURCE_DIR}/mbedtls")
target_compile_definitions(crate_mbedcrypto PUBLIC MBEDTLS_CONFIG_FILE="crate_mbedtls_config.h")
target_compile_options(crate_mbedcrypto PRIVATE -w)

# MARK: libarchive — configured by libarchive/config.h instead of its own CMake checks.

file(GLOB LIBARCHIVE_SOURCES "${VENDOR}/libarchive/libarchive/*.c")
list(FILTER LIBARCHIVE_SOURCES EXCLUDE REGEX "windows|archive_disk_acl_|archive_entry_copy_bhfi")
add_library(crate_archive STATIC ${LIBARCHIVE_SOURCES})
target_include_directories(crate_archive
    PUBLIC "${VENDOR}/libarchive/libarchive"
    PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/libarchive" "${VENDOR}/libarchive/contrib/android/config"
    # xz only exports its public header folder to installed packages.
    PRIVATE "${VENDOR}/xz/src/liblzma/api"
    # archive.h pulls in android_lf.h (large-file shims) on Android.
    PUBLIC "${VENDOR}/libarchive/contrib/android/include")
target_compile_definitions(crate_archive PRIVATE HAVE_CONFIG_H=1 LZMA_API_STATIC=1 PUBLIC LIBARCHIVE_STATIC=1)
target_compile_options(crate_archive PRIVATE -w)
target_link_libraries(crate_archive PRIVATE liblzma crate_bz2 crate_mbedcrypto z)

# MARK: libplzma — the same sources and settings as the iOS build script.

file(GLOB_RECURSE PLZMA_SOURCES "${VENDOR}/plzma/src/*.c" "${VENDOR}/plzma/src/*.cpp")
list(FILTER PLZMA_SOURCES EXCLUDE REGEX "/CPP/7zip/Archive/Tar/|/LzmaLib\\.c$")
add_library(crate_plzma STATIC ${PLZMA_SOURCES})
target_include_directories(crate_plzma
    PUBLIC "${VENDOR}/plzma"
    PRIVATE "${VENDOR}/plzma/src" "${VENDOR}/plzma/src/include")
target_compile_definitions(crate_plzma PRIVATE
    LIBPLZMA_VERSION_BUILD=1464 LIBPLZMA_NO_TAR=1 LIBPLZMA_NO_CPP_RTTI=1 LIBPLZMA_BUILD=1
    HAVE_ANDROID_API_LEVEL_H=1 HAVE_PTHREAD_H=1 HAVE_UNISTD_H=1 HAVE_UTIME_H=1 HAVE_SEMAPHORE_H=1
    HAVE_SYS_SYSMACROS_H=1)
target_compile_options(crate_plzma PRIVATE -w $<$<COMPILE_LANGUAGE:CXX>:-fno-rtti>)

# MARK: UnRAR — its makefile's library object list (OBJECTS + LIB_OBJ), built with RARDLL.

set(UNRAR_OBJECTS
    rar strlist strfn pathfn smallfn global file filefn filcreat
    archive arcread unicode system crypt crc rawread encname
    resource match timefn rdwrfn consio options errhnd rarvm secpassword
    rijndael getbits sha1 sha256 blake2s hash extinfo extract volume
    list find unpack headers threadpool rs16 cmddata ui largepage
    filestr scantree dll qopen)
set(UNRAR_SOURCES)
foreach(object ${UNRAR_OBJECTS})
    list(APPEND UNRAR_SOURCES "${VENDOR}/unrar/${object}.cpp")
endforeach()
add_library(crate_unrar STATIC ${UNRAR_SOURCES} unrar/crate_unrar.c)
target_include_directories(crate_unrar PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/unrar" PRIVATE "${VENDOR}/unrar")
target_compile_definitions(crate_unrar PRIVATE RARDLL _FILE_OFFSET_BITS=64 _LARGEFILE_SOURCE RAR_SMP)
set_source_files_properties(${UNRAR_SOURCES} PROPERTIES COMPILE_OPTIONS "-w")
# CRATE's own shim keeps its warnings on.
set_source_files_properties(unrar/crate_unrar.c PROPERTIES COMPILE_OPTIONS "-Wall;-Werror")
# Picked archives arrive as descriptors: file.cpp opens them through the shim's hook.
set_source_files_properties("${VENDOR}/unrar/file.cpp" PROPERTIES
    COMPILE_OPTIONS "-w;-include;${CMAKE_CURRENT_SOURCE_DIR}/unrar/crate_unrar_hook.h")

# MARK: JNI

add_library(crate SHARED
    jni/crate_jni.c
    jni/libarchive_jni.c
    jni/plzma_jni.c
    jni/unrar_jni.c)
target_compile_options(crate PRIVATE -Wall -Werror -Wno-unused-function)
target_link_libraries(crate PRIVATE crate_archive crate_plzma crate_unrar log)
# Only the JNI entry point leaves the library; unused decoder code is dropped.
target_link_options(crate PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
