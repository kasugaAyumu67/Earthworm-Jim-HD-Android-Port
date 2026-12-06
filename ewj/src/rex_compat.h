// Includes that differ between the two ReXGlue versions this port builds against:
//   v0.12.0  the desktop build (ewj/CMakeLists.txt)
//   v0.10.0  the Android build (ewj/android_v010, defines EWJ_REX_V010)
// Code that only needs REX_HOOK_RAW / REX_EXTERN / logging includes this instead of the version's own headers.
#pragma once

#if defined(EWJ_REX_V010)
#include <rex/hook.h>
#include <rex/logging.h>
#include <rex/ppc/func.h>
#else
#include <rex/logging/logger.h>
#include <rex/ppc/hook.h>
#include <rex/ppc/recompiled_code.h>
#endif
