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
std::atomic<bool> g_active{false};
uint32_t g_packet = 0;  // only touched on the game thread

template <typename T>
void StoreBE(uint8_t* p, T v) {
  v = std::byteswap(v);
  std::memcpy(p, &v, sizeof(v));
}

}  // namespace

void SetPad(uint16_t buttons, uint8_t lt, uint8_t rt, int16_t lx, int16_t ly) {
  const uint64_t packed = uint64_t{buttons} | (uint64_t{lt} << 16) | (uint64_t{rt} << 24) |
                          (uint64_t{std::bit_cast<uint16_t>(lx)} << 32) |
                          (uint64_t{std::bit_cast<uint16_t>(ly)} << 48);
  g_pad.store(packed, std::memory_order_relaxed);
  g_active.store(true, std::memory_order_release);
}

bool FillPad(uint8_t* state) {
  if (!g_active.load(std::memory_order_acquire)) return false;
  const uint64_t v = g_pad.load(std::memory_order_relaxed);
  StoreBE<uint32_t>(state + 0, ++g_packet);
  StoreBE<uint16_t>(state + 4, static_cast<uint16_t>(v));
  state[6] = static_cast<uint8_t>(v >> 16);
  state[7] = static_cast<uint8_t>(v >> 24);
  StoreBE<int16_t>(state + 8, std::bit_cast<int16_t>(static_cast<uint16_t>(v >> 32)));
  StoreBE<int16_t>(state + 10, std::bit_cast<int16_t>(static_cast<uint16_t>(v >> 48)));
  StoreBE<int16_t>(state + 12, 0);  // right stick: not used by the touch layout
  StoreBE<int16_t>(state + 14, 0);
  return true;
}

}  // namespace ewj::android
