// Android compatibility shim for the ReXGlue SDK build (workflow: -include, SDK build only).
//
// Forced into every SDK translation unit with -include, so the SDK does not need its
// upstream headers edited. Android-only: other platforms compile this file to nothing.
//
// 1. rex::GetAndroidAPILevel is used by memory_posix.cpp but is not declared by v0.12.0 for
//    Android. Bionic provides android_get_device_api_level (API 29+; the build uses API 33).
// 1b. Bionic has no robust mutexes: PTHREAD_MUTEX_ROBUST and pthread_mutex_consistent are supplied.
// 2. Unused code on Android (memory_posix.cpp: parameters `path` and `access`, the helper
//    BuildSHMName). With -Werror that is an error, so these unused-* warnings are disabled.
#pragma once

#if defined(__ANDROID__)

#include <android/api-level.h>
#include <pthread.h>

// Bionic has no robust mutexes (threading_posix.cpp uses them off Android only, but some paths
// reference the names). Without robust mutexes an owner's death is never reported, so
// pthread_mutex_consistent has nothing to do: it succeeds.
#ifndef PTHREAD_MUTEX_ROBUST
#define PTHREAD_MUTEX_ROBUST 1
#endif
static inline int pthread_mutex_consistent(pthread_mutex_t*) {
  return 0;
}

#if defined(__clang__)
// Unused code is normal here: the desktop branches of the SDK (X11, shared memory names, Win32 helpers)
// are compiled out on Android, and their helpers stay unused. These warnings are errors under -Werror.
#pragma clang diagnostic ignored "-Wunused-parameter"
#pragma clang diagnostic ignored "-Wunused-function"
#pragma clang diagnostic ignored "-Wunused-variable"
#pragma clang diagnostic ignored "-Wunused-const-variable"
#pragma clang diagnostic ignored "-Wunused-private-field"
// threading_posix.cpp reuses a lock name inside a nested scope (Android pre-API-26 thread names).
#pragma clang diagnostic ignored "-Wshadow"
#endif

namespace rex {

/// API level of the device the process runs on.
inline int GetAndroidAPILevel() {
  return android_get_device_api_level();
}

}  // namespace rex

#endif  // __ANDROID__
