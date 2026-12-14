#pragma once
// Portable subset of the common/cpu.h mask interface used by chess.c.
// Use CHESS_CPU_HEADER to include the host project's complete cpu.h instead.
#include <stdint.h>
#define CPU_MASK_SSSE3 (1 << 3)
#define CPU_MASK_SSE41 (1 << 4)
#define CPU_MASK_AVX2 (1 << 8)
#define CPU_MASK_AVX_VNNI (1 << 9)
#define CPU_MASK_AVX512F (1 << 15)
#define CPU_MASK_AVX512BW (1 << 16)
#define CPU_MASK_AVX512_VNNI (1 << 21)
#define CPU_MASK_NEON 63
#define CPU_MASK_DOTPROD (1 << 8)
#define CPU_MASK_NeonI8MM (1 << 10)
#if defined(__x86_64__) || defined(_M_X64)
#if defined(_MSC_VER) && !defined(__clang__)
#include <intrin.h>
static inline void chess_cpuid(int a, int b, unsigned *r) {
  __cpuidex((int *)r, a, b);
}
static inline unsigned chess_xcr0(void) { return (unsigned)_xgetbv(0); }
#else
#include <cpuid.h>
static inline void chess_cpuid(int a, int b, unsigned *r) {
  __cpuid_count(a, b, r[0], r[1], r[2], r[3]);
}
static inline unsigned chess_xcr0(void) {
  unsigned lo, hi;
  __asm__ volatile("xgetbv" : "=a"(lo), "=d"(hi) : "c"(0));
  return lo;
}
#endif
#elif defined(__aarch64__) && defined(__linux__)
#include <asm/hwcap.h>
#include <sys/auxv.h>
#elif defined(__aarch64__) && defined(__APPLE__)
#include <sys/sysctl.h>
static inline int chess_feature(const char *name) {
  int enabled = 0;
  size_t size = sizeof(enabled);
  return sysctlbyname(name, &enabled, &size, 0, 0) == 0 && enabled;
}
#endif
static inline int CPU_GetMask(void) {
  int mask = 0;
#if defined(__x86_64__) || defined(_M_X64)
  unsigned r[4];
  chess_cpuid(0, 0, r);
  unsigned last = r[0];
  if (!last)
    return 0;
  chess_cpuid(1, 0, r);
  if (r[2] & (1u << 9))
    mask |= CPU_MASK_SSSE3;
  if (r[2] & (1u << 19))
    mask |= CPU_MASK_SSE41;
  if (last < 7 || (r[2] & (3u << 27)) != (3u << 27))
    return mask;
  unsigned os = chess_xcr0();
  if ((os & 6) != 6)
    return mask;
  chess_cpuid(7, 0, r);
  if (r[1] & (1u << 5))
    mask |= CPU_MASK_AVX2;
  if ((os & 0xe6) == 0xe6) {
    if (r[1] & (1u << 16))
      mask |= CPU_MASK_AVX512F;
    if (r[1] & (1u << 30))
      mask |= CPU_MASK_AVX512BW;
    if (r[2] & (1u << 11))
      mask |= CPU_MASK_AVX512_VNNI;
  }
  if (r[0] >= 1) {
    chess_cpuid(7, 1, r);
    if (r[0] & 16)
      mask |= CPU_MASK_AVX_VNNI;
  }
#elif defined(__aarch64__)
  mask = CPU_MASK_NEON;
#if defined(__linux__)
  if (getauxval(AT_HWCAP) & HWCAP_ASIMDDP)
    mask |= CPU_MASK_DOTPROD;
  if (getauxval(AT_HWCAP2) & HWCAP2_I8MM)
    mask |= CPU_MASK_NeonI8MM;
#elif defined(__APPLE__)
  if (chess_feature("hw.optional.arm.FEAT_DotProd"))
    mask |= CPU_MASK_DOTPROD;
  if (chess_feature("hw.optional.arm.FEAT_I8MM"))
    mask |= CPU_MASK_NeonI8MM;
#endif
#endif
  return mask;
}
#define GetCpuMask() CPU_GetMask()
