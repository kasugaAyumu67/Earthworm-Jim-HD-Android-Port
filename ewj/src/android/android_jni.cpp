// JNI entry points called by android/app/.../NativeBridge.kt.
#if defined(__ANDROID__)

#include <android/log.h>
#include <jni.h>

#include "android_pad.h"
#include "mali_probe.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_ewj_hd_NativeBridge_setPad(JNIEnv*, jclass, jint buttons, jint lt, jint rt, jint lx, jint ly) {
  ewj::android::SetPad(static_cast<uint16_t>(buttons), static_cast<uint8_t>(lt), static_cast<uint8_t>(rt),
                       static_cast<int16_t>(lx), static_cast<int16_t>(ly));
}

// Not implemented yet: the runtime entry point that takes the ANativeWindow
// and the game folder. See docs/ANDROID.md, section "Pendiente".
JNIEXPORT jboolean JNICALL
Java_com_ewj_hd_NativeBridge_start(JNIEnv*, jclass, jobject /*surface*/, jstring /*game_dir*/) {
  // Log the GPU capabilities first; the runtime itself is still pending.
  ewj::android::RunMaliProbe();
  __android_log_write(ANDROID_LOG_WARN, "EWJ", "runtime entry not implemented yet (docs/ANDROID.md)");
  return JNI_FALSE;
}

}  // extern "C"

#endif  // __ANDROID__
