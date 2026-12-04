// JNI entry points called by android/app/.../NativeBridge.kt. They live in
// libmain.so next to the game (SDLActivity loads that library).
#if defined(__ANDROID__)

#include <jni.h>

#include "android_pad.h"
#include "mali_probe.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_ewj_hd_NativeBridge_setPad(JNIEnv*, jclass, jint buttons, jint lt, jint rt, jint lx, jint ly) {
  ewj::android::SetPad(static_cast<uint16_t>(buttons), static_cast<uint8_t>(lt), static_cast<uint8_t>(rt),
                       static_cast<int16_t>(lx), static_cast<int16_t>(ly));
}

// True when the GPU has what the renderer needs (Vulkan 1.1+, descriptor indexing, 4 sets).
// The probe logs its full report (MALI_PROBE) to logcat.
JNIEXPORT jboolean JNICALL
Java_com_ewj_hd_NativeBridge_probeGpuNative(JNIEnv*, jclass) {
  return ewj::android::RunMaliProbe().meets_minimum ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"

#endif  // __ANDROID__
