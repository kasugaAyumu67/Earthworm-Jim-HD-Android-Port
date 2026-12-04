// Android compatibility shim for the ReXGlue SDK build (workflow: -include, SDK build only).
//
// Forced into every SDK translation unit with -include, so the SDK does not need its
// upstream headers edited. Android-only: other platforms compile this file to nothing.
//
// 1. rex::GetAndroidAPILevel is used by memory_posix.cpp but is not declared by v0.12.0 for
//    Android. Bionic provides android_get_device_api_level (API 29+; the build uses API 33).
// 2. memory_posix.cpp has parameters that are unused on Android (path, access). With -Werror
//    that is an error, so the warning is disabled for the translation unit.
#pragma once

#if defined(__ANDROID__)

#include <android/api-level.h>

#if defined(__clang__)
#pragma clang diagnostic ignored "-Wunused-parameter"
#endif

namespace rex {

/// API level of the device the process runs on.
inline int GetAndroidAPILevel() {
  return android_get_device_api_level();
}

}  // namespace rex

#endif  // __ANDROID__
