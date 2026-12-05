#include "android_pad.h"

#include <atomic>
#include <bit>
#include <cstring>

namespace ewj::android {
namespace {

// The whole pad state in one atomic word, so the UI thread and the game thread
// never see a torn update. Layout: bits 0-15 buttons, 16-23 LT, 24-31 RT,
// 32-47 LX, 48-63 LY.
std::atomic<uint64_t> g_pad{0};
uint32_t g_packet = 0;  // only touched on the game thread

uint16_t LoadBE16(const uint8_t* p) {
  uint16_t v;
  std::memcpy(&v, p, sizeof(v));
  return std::byteswap(v);
}

void StoreBE16(uint8_t* p, uint16_t v) {
  v = std::byteswap(v);
  std::memcpy(p, &v, sizeof(v));
}

void StoreBE32(uint8_t* p, uint32_t v) {
  v = std::byteswap(v);
  std::memcpy(p, &v, sizeof(v));
}

}  // namespace

void SetPad(uint16_t buttons, uint8_t lt, uint8_t rt, int16_t lx, int16_t ly) {
  const uint64_t packed = uint64_t{buttons} | (uint64_t{lt} << 16) | (uint64_t{rt} << 24) |
                          (uint64_t{std::bit_cast<uint16_t>(lx)} << 32) |
                          (uint64_t{std::bit_cast<uint16_t>(ly)} << 48);
  g_pad.store(packed, std::memory_order_relaxed);
}

void MergePad(uint8_t* state, bool pad_connected) {
  if (!pad_connected) std::memset(state, 0, 16);

  const uint64_t v = g_pad.load(std::memory_order_relaxed);
  const uint16_t touch_buttons = static_cast<uint16_t>(v);
  const uint8_t touch_lt = static_cast<uint8_t>(v >> 16);
  const uint8_t touch_rt = static_cast<uint8_t>(v >> 24);
  const uint16_t touch_lx = static_cast<uint16_t>(v >> 32);
  const uint16_t touch_ly = static_cast<uint16_t>(v >> 48);

  StoreBE32(state + 0, ++g_packet);
  StoreBE16(state + 4, static_cast<uint16_t>(LoadBE16(state + 4) | touch_buttons));
  if (touch_lt > state[6]) state[6] = touch_lt;
  if (touch_rt > state[7]) state[7] = touch_rt;
  if (touch_lx != 0 || touch_ly != 0) {  // touched stick wins over the real one
    StoreBE16(state + 8, touch_lx);
    StoreBE16(state + 10, touch_ly);
  }
}

}  // namespace ewj::android
