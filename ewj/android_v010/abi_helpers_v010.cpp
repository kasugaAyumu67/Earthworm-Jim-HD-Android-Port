// Android, ReXGlue v0.10: the second copy of the compiler's register save/restore helpers (0x83250E20..0x83250EC0).
//
// The image holds the helpers twice. The codegen splits the second copy at every address the code branches to
// (about 8000 bl and 9700 b into it) and gives each piece its own function, which runs only that piece's single
// instruction and returns. So a call to 0x83250E54 saves r27 and nothing else (no r28..r31, no r12), and a tail
// jump to 0x83250EA4 restores r27 and returns with the wrong lr and stale r28..r31. Callee-saved registers then go
// wrong across the whole game, which is consistent with the odd guest values seen on the device.
//
// These hooks run each helper from its entry address to its end, as the real code does:
//   save entry N:    std rN..r31 at -0x98 + 8*(r-14) (r1); stw r12, -8(r1); blr
//   restore entry N: ld rN..r31 from the same slots; lwz r12, -8(r1); mtlr r12; blr
// Same behaviour as ewj/src/abi_helpers.cpp (v0.12). Only the entries the image uses (N = 14..29) are hooked.

#include <bit>
#include <cstdint>
#include <cstring>

#include "../src/rex_compat.h"

namespace {

template <typename T>
T LoadBE(const uint8_t* base, uint32_t addr) {
  T v;
  std::memcpy(&v, base + addr, sizeof(v));
  return std::byteswap(v);
}

template <typename T>
void StoreBE(uint8_t* base, uint32_t addr, T v) {
  v = std::byteswap(v);
  std::memcpy(base + addr, &v, sizeof(v));
}

// PPCContext does not keep the GPRs in register order.
constexpr PPCRegister PPCContext::*kGpr[] = {
    &PPCContext::r14, &PPCContext::r15, &PPCContext::r16, &PPCContext::r17, &PPCContext::r18, &PPCContext::r19,
    &PPCContext::r20, &PPCContext::r21, &PPCContext::r22, &PPCContext::r23, &PPCContext::r24, &PPCContext::r25,
    &PPCContext::r26, &PPCContext::r27, &PPCContext::r28, &PPCContext::r29, &PPCContext::r30, &PPCContext::r31,
};

// rN..r31 live at -0x98 + 8*(N-14) from r1, the same slot for each register in both directions.
template <int N>
void SaveGprLr(PPCContext& ctx, uint8_t* base) {
  const uint32_t sp = ctx.r1.u32;
  for (int r = N; r <= 31; ++r) StoreBE<uint64_t>(base, sp - 0x98 + 8 * (r - 14), (ctx.*kGpr[r - 14]).u64);
  StoreBE<uint32_t>(base, sp - 8, ctx.r12.u32);
}

template <int N>
void RestGprLr(PPCContext& ctx, uint8_t* base) {
  const uint32_t sp = ctx.r1.u32;
  for (int r = N; r <= 31; ++r) (ctx.*kGpr[r - 14]).u64 = LoadBE<uint64_t>(base, sp - 0x98 + 8 * (r - 14));
  ctx.r12.u64 = LoadBE<uint32_t>(base, sp - 8);
  ctx.lr = ctx.r12.u64;
}

}  // namespace

#define EWJ_SAVE_GPR(addr, n) \
  REX_HOOK_RAW(sub_##addr) { SaveGprLr<n>(ctx, base); }
#define EWJ_RESTORE_GPR(addr, n) \
  REX_HOOK_RAW(sub_##addr) { RestGprLr<n>(ctx, base); }

// Save entries: 0x83250E20 + 4*(N-14).
EWJ_SAVE_GPR(83250E20, 14)
EWJ_SAVE_GPR(83250E24, 15)
EWJ_SAVE_GPR(83250E28, 16)
EWJ_SAVE_GPR(83250E2C, 17)
EWJ_SAVE_GPR(83250E30, 18)
EWJ_SAVE_GPR(83250E34, 19)
EWJ_SAVE_GPR(83250E38, 20)
EWJ_SAVE_GPR(83250E3C, 21)
EWJ_SAVE_GPR(83250E40, 22)
EWJ_SAVE_GPR(83250E44, 23)
EWJ_SAVE_GPR(83250E48, 24)
EWJ_SAVE_GPR(83250E4C, 25)
EWJ_SAVE_GPR(83250E50, 26)
EWJ_SAVE_GPR(83250E54, 27)
EWJ_SAVE_GPR(83250E58, 28)
EWJ_SAVE_GPR(83250E5C, 29)

// Restore entries: 0x83250E70 + 4*(N-14).
EWJ_RESTORE_GPR(83250E70, 14)
EWJ_RESTORE_GPR(83250E74, 15)
EWJ_RESTORE_GPR(83250E78, 16)
EWJ_RESTORE_GPR(83250E7C, 17)
EWJ_RESTORE_GPR(83250E80, 18)
EWJ_RESTORE_GPR(83250E84, 19)
EWJ_RESTORE_GPR(83250E88, 20)
EWJ_RESTORE_GPR(83250E8C, 21)
EWJ_RESTORE_GPR(83250E90, 22)
EWJ_RESTORE_GPR(83250E94, 23)
EWJ_RESTORE_GPR(83250E98, 24)
EWJ_RESTORE_GPR(83250E9C, 25)
EWJ_RESTORE_GPR(83250EA0, 26)
EWJ_RESTORE_GPR(83250EA4, 27)
EWJ_RESTORE_GPR(83250EA8, 28)
EWJ_RESTORE_GPR(83250EAC, 29)
