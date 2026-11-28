# Downloads the pinned native sources CRATE links against into cpp/vendor/
# (git-ignored), mirroring the iOS project's pre-build fetch scripts. Every
# tarball is verified against its SHA-256 before it is unpacked, so a fresh
# clone builds without any manual step and a tampered download fails the build.

set(CRATE_VENDOR_DIR "${CMAKE_CURRENT_LIST_DIR}/../vendor")

# crate_fetch(<name> <url> <sha256>)
# Leaves the unpacked source tree in ${CRATE_VENDOR_DIR}/<name>.
function(crate_fetch name url sha256)
    set(destination "${CRATE_VENDOR_DIR}/${name}")
    set(stamp "${destination}/.crate-sha256")

    file(MAKE_DIRECTORY "${CRATE_VENDOR_DIR}")
    # One ABI configures at a time; the lock keeps parallel configures from racing.
    file(LOCK "${CRATE_VENDOR_DIR}" DIRECTORY GUARD FUNCTION TIMEOUT 900)

    if(EXISTS "${stamp}")
        file(READ "${stamp}" current)
        if(current STREQUAL sha256)
            return()
        endif()
    endif()

    get_filename_component(file_name "${url}" NAME)
    set(download "${CRATE_VENDOR_DIR}/.download/${name}-${file_name}")
    set(staging "${CRATE_VENDOR_DIR}/.download/${name}")

    message(STATUS "CRATE: fetching ${name} · ${url}")
    file(DOWNLOAD "${url}" "${download}"
        EXPECTED_HASH SHA256=${sha256}
        TLS_VERIFY ON
        STATUS status)
    list(GET status 0 code)
    if(NOT code EQUAL 0)
        file(REMOVE "${download}")
        message(FATAL_ERROR "CRATE: could not fetch ${name} from ${url}: ${status}")
    endif()

    file(REMOVE_RECURSE "${staging}" "${destination}")
    file(ARCHIVE_EXTRACT INPUT "${download}" DESTINATION "${staging}")
    # Release tarballs hold a single top-level folder; that folder becomes vendor/<name>.
    file(GLOB children "${staging}/*")
    list(LENGTH children count)
    if(count EQUAL 1 AND IS_DIRECTORY "${children}")
        file(RENAME "${children}" "${destination}")
    else()
        file(RENAME "${staging}" "${destination}")
    endif()
    file(REMOVE_RECURSE "${staging}")
    file(REMOVE "${download}")
    file(WRITE "${stamp}" "${sha256}")
endfunction()
