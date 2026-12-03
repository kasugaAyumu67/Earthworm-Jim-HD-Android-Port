// Touch-controller state for the Android build.
//
// The Kotlin app (android/) writes the on-screen pad state here through JNI
// (android_jni.cpp). The XInputGetState hook (input_remap.cpp) reads it and
// fills the guest XINPUT_STATE, so the game sees a normal pad and the usual
// remapping, deadzone and inversion settings still apply.
#pragma once

#include <cstdint>

namespace ewj::android {

// Values use the XINPUT layout: buttons are XINPUT_GAMEPAD_* bits, sticks are
// -32767..32767 with +Y up. Triggers are 0..255.
void SetPad(uint16_t buttons, uint8_t lt, uint8_t rt, int16_t lx, int16_t ly);

// Writes the current state into a big-endian guest XINPUT_STATE at `state`.
// Returns false until SetPad has been called once (no touch controls active).
bool FillPad(uint8_t* state);

}  // namespace ewj::android
