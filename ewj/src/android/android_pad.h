// Touch-controller state for the Android build.
//
// The Kotlin app (android/) writes the on-screen pad state here through JNI
// (android_jni.cpp). The XInputGetState hook (hooks_input.cpp) merges it into
// guest pad 0, so the game sees one pad whether the buttons are touched or a
// real controller is in use.
#pragma once

#include <cstdint>

namespace ewj::android {

// Values use the XINPUT layout: buttons are XINPUT_GAMEPAD_* bits, sticks are
// -32767..32767 with +Y up. Triggers are 0..255.
void SetPad(uint16_t buttons, uint8_t lt, uint8_t rt, int16_t lx, int16_t ly);

// Merges the touch state into a big-endian guest XINPUT_STATE at `state`.
// pad_connected: whether the game's own read found a pad. When it did not, the
// state is cleared first, so the touch pad is the only input.
// Buttons and triggers are OR-ed with the real pad; a touched left stick
// replaces the real one, and an untouched stick keeps it.
void MergePad(uint8_t* state, bool pad_connected);

}  // namespace ewj::android
