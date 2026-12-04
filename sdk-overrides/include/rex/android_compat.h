// Android compatibility shim for the ReXGlue SDK build (workflow: -include, SDK build only).
//
// Forced into every SDK translation unit with -include, so the SDK does not need its
// upstream headers edited. Android-only: other platforms compile this file to nothing.
//
// 1. rex::GetAndroidAPILevel is used by memory_posix.cpp but is not declared by v0.12.0 for
//    Android. Bionic provides android_get_device_api_level (API 29+; the build uses API 33).
// 2. Unused code on Android (memory_posix.cpp: parameters `path` and `access`, the helper
//    BuildSHMName). With -Werror that is an error, so these unused-* warnings are disabled.
#pragma once

#if defined(__ANDROID__)

#include <android/api-level.h>

#if defined(__clang__)
// Unused code is normal here: the desktop branches of the SDK (X11, shared memory names, Win32 helpers)
// are compiled out on Android, and their helpers stay unused. These warnings are errors under -Werror.
#pragma clang diagnostic ignored "-Wunused-parameter"
#pragma clang diagnostic ignored "-Wunused-function"
#pragma clang diagnostic ignored "-Wunused-variable"
#pragma clang diagnostic ignored "-Wunused-const-variable"
#pragma clang diagnostic ignored "-Wunused-private-field"
#endif

namespace rex {

/// API level of the device the process runs on.
inline int GetAndroidAPILevel() {
  return android_get_device_api_level();
}

}  // namespace rex

#endif  // __ANDROID__
