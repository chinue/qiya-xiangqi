#pragma once
#include <arm_neon.h>
#include <string.h>

static inline void store4(int32x4_t z, uint8_t *dst, const uint8_t *s,
                          const XQLayer *l, int o) {
  float32x4_t y = vmulq_f32(vcvtq_f32_s32(z), vld1q_f32(l->scale + o));
  if (s) {
    uint32_t tmp;
    memcpy(&tmp, s, 4);
    uint8x8_t u = vreinterpret_u8_u32(vdup_n_u32(tmp));
    uint32x4_t r = vmovl_u16(vget_low_u16(vmovl_u8(u)));
    y = vaddq_f32(y, vmulq_n_f32(vcvtq_f32_u32(r), l->skip));
  }
  y = vaddq_f32(y, vld1q_f32(l->bias + o));
  int32x4_t a = vcvtq_s32_f32(vaddq_f32(y, vdupq_n_f32(.5f)));
  uint16x4_t b = vqmovun_s32(a);
  uint32_t bits =
      vget_lane_u32(vreinterpret_u32_u8(vqmovn_u16(vcombine_u16(b, b))), 0);
  memcpy(dst, &bits, 4);
}
#if defined(__ARM_FEATURE_MATMUL_INT8)
// USMMLA: two unsigned pixel vectors times two signed output vectors.
// Each result has lanes [p0o0, p0o1, p1o0, p1o1].
#ifndef KERNEL
#define KERNEL xq_i8mm
#endif
void KERNEL(const XQLayer *l, const uint8_t *patch, const int8_t *w,
            const int32_t *corr, int n, int depth, const uint8_t *skip,
            uint8_t *dst) {
  (void)corr;
  for (int o = 0; o < l->out; o += 16)
    for (int i = 0; i < n; i += 4) {
      int32x4_t sum[2][8];
      for (int p = 0; p < 2; p++)
        for (int j = 0; j < 8; j++)
          sum[p][j] = vdupq_n_s32(0);
      for (int k = 0; k < depth; k += 8) {
        uint8x16_t a[2];
        for (int p = 0; p < 2; p++) {
          const uint8_t *s = patch + (i + 2 * p) * depth + k;
          a[p] = vcombine_u8(vld1_u8(s), vld1_u8(s + depth));
        }
        for (int j = 0; j < 8; j++) {
          int8x16_t b = vld1q_s8(w + o * depth + k * 16 + 16 * j);
          for (int p = 0; p < 2; p++)
            sum[p][j] = vusmmlaq_s32(sum[p][j], a[p], b);
        }
      }
      for (int p = 0; p < 2; p++)
        for (int j = 0; j < 4; j++) {
          int32x4_t a = sum[p][2 * j], b = sum[p][2 * j + 1];
          int ix = (i + 2 * p) * l->out + o + 4 * j;
          store4(vcombine_s32(vget_low_s32(a), vget_low_s32(b)), dst + ix,
                 skip ? skip + ix : NULL, l, o + 4 * j);
          ix += l->out;
          store4(vcombine_s32(vget_high_s32(a), vget_high_s32(b)), dst + ix,
                 skip ? skip + ix : NULL, l, o + 4 * j);
        }
    }
}
#elif !defined(__ARM_FEATURE_DOTPROD)
#ifndef KERNEL
#define KERNEL xq_neon
#endif

// Two pixels x eight channels. Accumulate four signed products in each
// i16 lane before widening, then reduce the remaining pairs only once.
// For hidden layers PTQ bounds the positive/negative weight sums per lane
// to 128 each, so even signed inputs in [-128,127] stay in [-32640,32640].
// The first layer only groups two products (weights in [-127,127]).
static inline __attribute__((always_inline)) void
neon_tile(const XQLayer *l, const uint8_t *patch, const int8_t *w,
          const int32_t *corr, int n, int depth, const uint8_t *skip,
          uint8_t *dst, int group) {
  const int channels = l->out;
  for (int o = 0; o < channels; o += 8) {
    const int8_t *weights = w + (o / 16) * 16 * depth + 4 * (o % 16);
    for (int i = 0; i < n; i += 2) {
      int32x4_t acc[2][2][2] = {0};
      for (int k = 0; k < depth; k += 4 * group) {
        int16x8_t tmp[2][2][2] = {0};
#pragma clang loop unroll(full)
        for (int u = 0; u < group; u++) {
          int8x16_t b0 = vld1q_s8(weights + (k + 4 * u) * 16);
          int8x16_t b1 = vld1q_s8(weights + (k + 4 * u) * 16 + 16);
#pragma clang loop unroll(full)
          for (int p = 0; p < 2; p++) {
            uint32_t bits;
            memcpy(&bits, patch + (i + p) * depth + k + 4 * u, 4);
            int8x16_t a = vreinterpretq_s8_u32(vdupq_n_u32(bits ^ 0x80808080u));
            tmp[p][0][0] =
                vmlal_s8(tmp[p][0][0], vget_low_s8(a), vget_low_s8(b0));
            tmp[p][0][1] = vmlal_high_s8(tmp[p][0][1], a, b0);
            tmp[p][1][0] =
                vmlal_s8(tmp[p][1][0], vget_low_s8(a), vget_low_s8(b1));
            tmp[p][1][1] = vmlal_high_s8(tmp[p][1][1], a, b1);
          }
        }
#pragma clang loop unroll(full)
        for (int p = 0; p < 2; p++)
          for (int j = 0; j < 2; j++)
            for (int t = 0; t < 2; t++)
              acc[p][j][t] = vpadalq_s16(acc[p][j][t], tmp[p][j][t]);
      }
      for (int p = 0; p < 2; p++)
        for (int j = 0; j < 2; j++) {
          int ch = o + 4 * j, ix = (i + p) * channels + ch;
          int32x4_t v = vpaddq_s32(acc[p][j][0], acc[p][j][1]);
          store4(vaddq_s32(v, vld1q_s32(corr + ch)), dst + ix,
                 skip ? skip + ix : NULL, l, ch);
        }
    }
  }
}
void KERNEL(const XQLayer *l, const uint8_t *patch, const int8_t *w,
            const int32_t *corr, int n, int depth, const uint8_t *skip,
            uint8_t *dst) {
  if (l->in == 4)
    neon_tile(l, patch, w, corr, n, depth, skip, dst, 2);
  else
    neon_tile(l, patch, w, corr, n, depth, skip, dst, 4);
}
#else
#ifndef KERNEL
#define KERNEL xq_dotprod
#endif
void KERNEL(const XQLayer *l, const uint8_t *patch, const int8_t *w,
            const int32_t *corr, int n, int depth, const uint8_t *skip,
            uint8_t *dst) {
  for (int o = 0; o < l->out; o += 16)
    for (int i = 0; i < n; i += 4) {
      int32x4_t sum[4][4];
      // Signed dots use (x - 128), so start at 128 * sum(weights).
      for (int p = 0; p < 4; p++)
        for (int j = 0; j < 4; j++)
          sum[p][j] = vld1q_s32(corr + o + 4 * j);
      for (int k = 0; k < depth; k += 4) {
        int8x16_t b[4];
        for (int j = 0; j < 4; j++)
          b[j] = vld1q_s8(w + o * depth + k * 16 + j * 16);
        for (int p = 0; p < 4; p++) {
          uint32_t x;
          memcpy(&x, patch + (i + p) * depth + k, 4);
          int8x16_t a = vreinterpretq_s8_u32(vdupq_n_u32(x ^ 0x80808080u));
          for (int j = 0; j < 4; j++)
            sum[p][j] = vdotq_s32(sum[p][j], a, b[j]);
        }
      }
      for (int p = 0; p < 4; p++)
        for (int j = 0; j < 4; j++) {
          int ix = (i + p) * l->out + o + 4 * j;
          store4(sum[p][j], dst + ix, skip ? skip + ix : NULL, l, o + 4 * j);
        }
    }
}
#endif
