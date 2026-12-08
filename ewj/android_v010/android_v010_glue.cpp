// Android, ReXGlue v0.10: the two pieces of the port that talk to the platform.
//
//  1. Touch controls. The Kotlin overlay (TouchControls.kt) sends the state of its buttons and the left stick as
//     XINPUT bits and -32767..32767 values (+Y up). Here it feeds an SDL3 virtual gamepad, so the game reads it as
//     an ordinary controller, through the runtime's own SDL input. No hook on the game's XInput functions is needed.
//     Same approach as Rayman Origins (rex/src/android_touch.cpp).
//  2. The game's frame. The D3D swap (sub_82C211F8, the only caller of VdSwap) marks that the game runs, so the
//     pad is attached only once the input system is up.
#if defined(__ANDROID__)

#include <SDL3/SDL.h>
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>

#include "../src/rex_compat.h"

namespace {

std::mutex g_mutex;
SDL_Joystick* g_pad = nullptr;
std::atomic<bool> g_game_running{false};

struct ButtonMap {
  uint16_t xinput;
  SDL_GamepadButton sdl;
};
// XINPUT_GAMEPAD_* bit -> SDL_GamepadButton. Only A, B, X, Start and the stick are on the overlay now; the rest
// are here so a future overlay change needs no edit in this file.
constexpr ButtonMap kButtons[] = {
    {0x1000, SDL_GAMEPAD_BUTTON_SOUTH},          // A
    {0x2000, SDL_GAMEPAD_BUTTON_EAST},           // B
    {0x4000, SDL_GAMEPAD_BUTTON_WEST},           // X
    {0x8000, SDL_GAMEPAD_BUTTON_NORTH},          // Y
    {0x0010, SDL_GAMEPAD_BUTTON_START},          // Start
    {0x0020, SDL_GAMEPAD_BUTTON_BACK},           // Back
    {0x0040, SDL_GAMEPAD_BUTTON_LEFT_STICK},     // left stick click
    {0x0080, SDL_GAMEPAD_BUTTON_RIGHT_STICK},    // right stick click
    {0x0100, SDL_GAMEPAD_BUTTON_LEFT_SHOULDER},  // LB
    {0x0200, SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER}, // RB
    {0x0001, SDL_GAMEPAD_BUTTON_DPAD_UP},
    {0x0002, SDL_GAMEPAD_BUTTON_DPAD_DOWN},
    {0x0004, SDL_GAMEPAD_BUTTON_DPAD_LEFT},
    {0x0008, SDL_GAMEPAD_BUTTON_DPAD_RIGHT},
};

// Must hold g_mutex. The joystick subsystem is started by the runtime's input driver, so the pad is attached
// once it is up. Attaching raises an SDL event that the driver handles: wait for the game's first frame, since
// before it the driver may not exist yet, or may have been torn down after a failed start.
bool EnsurePad() {
  if (g_pad) return true;
  if (!g_game_running.load(std::memory_order_relaxed) || !SDL_WasInit(SDL_INIT_JOYSTICK)) return false;
  SDL_VirtualJoystickDesc desc;
  SDL_INIT_INTERFACE(&desc);
  desc.type = SDL_JOYSTICK_TYPE_GAMEPAD;
  desc.naxes = SDL_GAMEPAD_AXIS_COUNT;
  desc.nbuttons = SDL_GAMEPAD_BUTTON_COUNT;
  desc.name = "Earthworm Jim touch controls";
  const SDL_JoystickID id = SDL_AttachVirtualJoystick(&desc);
  if (!id) return false;
  g_pad = SDL_OpenJoystick(id);
  if (!g_pad) SDL_DetachVirtualJoystick(id);
  return g_pad != nullptr;
}

Sint16 StickAxis(int value) {
  return Sint16(std::clamp(value, -32767, 32767));
}

}  // namespace

namespace ewj::android {

void MarkGameRunning() {
  g_game_running.store(true, std::memory_order_relaxed);
}

}  // namespace ewj::android

// The D3D swap, every frame: the game is running.
REX_EXTERN(__imp__sub_82C211F8);
REX_HOOK_RAW(sub_82C211F8) {
  ewj::android::MarkGameRunning();
  __imp__sub_82C211F8(ctx, base);
}

extern "C" {

// NativeBridge.setPad(buttons, lt, rt, lx, ly): buttons are XINPUT bits, triggers 0..255, sticks -32767..32767
// with +Y up (SDL's +Y is down, so it is flipped here).
JNIEXPORT void JNICALL Java_com_ewj_hd_NativeBridge_setPad(JNIEnv*, jclass, jint buttons, jint lt, jint rt, jint lx,
                                                           jint ly) {
  std::lock_guard lock(g_mutex);
  if (!EnsurePad()) return;
  for (const ButtonMap& m : kButtons) {
    SDL_SetJoystickVirtualButton(g_pad, m.sdl, (buttons & m.xinput) != 0);
  }
  SDL_SetJoystickVirtualAxis(g_pad, SDL_GAMEPAD_AXIS_LEFTX, StickAxis(lx));
  SDL_SetJoystickVirtualAxis(g_pad, SDL_GAMEPAD_AXIS_LEFTY, StickAxis(-ly));
  // A virtual pad's trigger axes span the whole joystick range: released is SDL_JOYSTICK_AXIS_MIN.
  auto trigger = [](int v) {
    const float t = std::clamp(v, 0, 255) / 255.0f;
    const float lo = static_cast<float>(SDL_JOYSTICK_AXIS_MIN), hi = static_cast<float>(SDL_JOYSTICK_AXIS_MAX);
    return Sint16(lo + t * (hi - lo));
  };
  SDL_SetJoystickVirtualAxis(g_pad, SDL_GAMEPAD_AXIS_LEFT_TRIGGER, trigger(lt));
  SDL_SetJoystickVirtualAxis(g_pad, SDL_GAMEPAD_AXIS_RIGHT_TRIGGER, trigger(rt));
  // The pad's state reaches the game on the next event pump; that thread sleeps in SDL_WaitEvent, so wake it.
  SDL_Event wake{};
  wake.type = SDL_EVENT_USER;
  SDL_PushEvent(&wake);
}

// NativeBridge.probeGpu(): the GPU check is not used on this port (the runtime reports GPU problems itself).
JNIEXPORT jboolean JNICALL Java_com_ewj_hd_NativeBridge_probeGpuNative(JNIEnv*, jclass) {
  return JNI_TRUE;
}

}  // extern "C"

// Diagnostic (EWJ). sub_82DA84B0 reads 36(r4) and r4 arrives as 0xD8 (last-fault.txt: the 0xFC read). Its caller is an
// indirect call, so the return address (ctx.lr at entry, the value the caller set before bctrl) names it. The first 16
// calls with a small r4 go to bogus-calls.txt in the app folder: return address, r3, r4.
namespace ewj::android {
void LogBogusCall(const char* who, uint32_t lr, uint32_t r3, uint32_t r4) {
  const char* folder = std::getenv("REX_APP_FOLDER");
  if (!folder || !*folder) return;
  const std::string path = std::string(folder) + "/bogus-calls.txt";
  if (FILE* f = std::fopen(path.c_str(), "a")) {
    std::fprintf(f, "%s: return address 0x%08X, r3 0x%08X, r4 0x%08X\n", who, lr, r3, r4);
    std::fclose(f);
  }
}
}  // namespace ewj::android

// Guest memory read for the diagnostics: big-endian 32-bit load at a guest address. Equal to the generated load for
// addresses below 0xE0000000, which is the only range the stack walk uses. The generated load macro is not visible here.
inline uint32_t ReadGuest32(const uint8_t* base, uint32_t addr) {
  uint32_t v;
  std::memcpy(&v, base + addr, sizeof(v));
  return __builtin_bswap32(v);
}

// Diagnostic (EWJ). Walks the guest stack from the caller of sub_82DA84B0. ReXGlue's prologue stores the return address
// at (caller sp - 8) and chains the sp at [sp], so each frame gives one return address. Written as one line to
// bogus-calls.txt: "stack: 0x..., 0x..." (innermost first). Bounds keep the walk inside plausible stack addresses.
void LogGuestStack(PPCContext& ctx, uint8_t* base) {
  std::string line = "stack:";
  uint32_t sp = ctx.r1.u32;
  for (int i = 0; i < 16; ++i) {
    if (sp < 0x10000u || sp >= 0x80000000u || (sp & 3u)) break;
    uint32_t next = ReadGuest32(base, sp);
    if (next < 0x10000u || next >= 0x80000000u || next <= sp) break;
    uint32_t ret = ReadGuest32(base, next - 8);
    char buf[16];
    std::snprintf(buf, sizeof(buf), " 0x%08X", ret);
    line += buf;
    sp = next;
  }
  const char* folder = std::getenv("REX_APP_FOLDER");
  if (!folder || !*folder) return;
  const std::string path = std::string(folder) + "/bogus-calls.txt";
  if (FILE* f = std::fopen(path.c_str(), "a")) {
    std::fprintf(f, "%s\n", line.c_str());
    std::fclose(f);
  }
}

REX_EXTERN(__imp__sub_82DA84B0);
REX_HOOK_RAW(sub_82DA84B0) {
  // The first 16 calls, whatever r4 is: if this file never appears, the hook is not reached at all.
  static int logged = 0;
  if (logged < 16) {
    ++logged;
    ewj::android::LogBogusCall("82DA84B0", static_cast<uint32_t>(ctx.lr), ctx.r3.u32, ctx.r4.u32);

  }
  static int stacks = 0;
  if (ctx.r4.u32 < 0x10000 && stacks < 4) {
    ++stacks;
    LogGuestStack(ctx, base);
  }
  // Android compatibility guard (EWJ). With r4 below 0x10000 the function reads 36(r4) = 0xFC and the game spins in a
  // fault loop (about 100000 faults per run, the screen stays black). Skip that call so the game can run past it;
  // the skipped calls are counted in bogus-calls.txt. Remove this guard once the real cause is fixed.
  if (ctx.r4.u32 < 0x10000) {
    static int skipped = 0;
    if (skipped++ < 16) {
      ewj::android::LogBogusCall("82DA84B0 SKIPPED", static_cast<uint32_t>(ctx.lr), ctx.r3.u32, ctx.r4.u32);
    }
    return;
  }
  __imp__sub_82DA84B0(ctx, base);
}

// Diagnostic (EWJ): the caller of the caller. sub_82DA84B0 is reached from sub_82D95EC0 through the thunk sub_827A7E20
// (a tail jump, so lr stays the return address inside sub_82D95EC0), and sub_82D95EC0 passes r4 through untouched.
// Its own caller is indirect; the first 16 entries log lr, r3 and r4 here.
REX_EXTERN(__imp__sub_82D95EC0);
REX_HOOK_RAW(sub_82D95EC0) {
  static int logged = 0;
  if (logged < 16) {
    ++logged;
    ewj::android::LogBogusCall("82D95EC0", static_cast<uint32_t>(ctx.lr), ctx.r3.u32, ctx.r4.u32);
  }
  __imp__sub_82D95EC0(ctx, base);
}

// Diagnostic (EWJ): sub_82D96098 allocates 216 bytes, then calls sub_8274ABF0 (a thunk to sub_82D95EC0) with r4 = its own
// r3 ("this"). The 0xD8 that reaches sub_82DA84B0 is that r3, so the first 16 entries log lr and r3 here.
REX_EXTERN(__imp__sub_82D96098);
REX_HOOK_RAW(sub_82D96098) {
  // The first 16 calls, and every call whose r3 (this) is small: those are the ones that lead to the 0xD8.
  static int logged = 0;
  static int bogus = 0;
  if (logged < 16) {
    ++logged;
    ewj::android::LogBogusCall("82D96098", static_cast<uint32_t>(ctx.lr), ctx.r3.u32, ctx.r4.u32);
  } else if (ctx.r3.u32 < 0x10000 && bogus < 16) {
    ++bogus;
    ewj::android::LogBogusCall("82D96098 BOGUS", static_cast<uint32_t>(ctx.lr), ctx.r3.u32, ctx.r4.u32);
    LogGuestStack(ctx, base);
  }
  __imp__sub_82D96098(ctx, base);
}

#endif  // __ANDROID__
