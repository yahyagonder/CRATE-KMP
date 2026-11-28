// Force-included into UnRAR's file.cpp only (see CMakeLists.txt): routes its
// open(2) calls through CRATE's descriptor-aware hook.

#ifndef CRATE_UNRAR_HOOK_H
#define CRATE_UNRAR_HOOK_H

#include <fcntl.h>

#ifdef __cplusplus
extern "C" {
#endif
int crate_rar_hook_open(const char *path, int flags, ...);
#ifdef __cplusplus
}
#endif

#define open crate_rar_hook_open

#endif
