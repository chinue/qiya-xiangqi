#pragma once
#include <limits.h>
#include <math.h>
#include <stdlib.h>
#include <string.h>
enum {
  MAX_WEIGHT = 124 * 1024,
  IMAGE = 26 * 26 * 32,
  PATCH = 24 * 24 * 9 * 32
};
struct XQ8 {
  const XQModel *model;
  const char *isa;
  XQKernel *conv;
  int8_t weights[MAX_WEIGHT];
  int offset[7], depth[7];
  int32_t correction[7][64];
  uint8_t image[2][IMAGE], padded[IMAGE], patch[PATCH];
};

#ifndef CHESS_FIXED_ISA
static void scalar(const XQLayer *l, const uint8_t *patch, const int8_t *w,
                   const int32_t *corr, int n, int depth, const uint8_t *skip,
                   uint8_t *dst) {
  (void)corr;
  for (int x = 0; x < n; x++)
    for (int o = 0; o < l->out; o++) {
      int32_t sum = 0;
      const int8_t *b = w + (o / 16) * 16 * depth + (o % 16) * 4;
      for (int k = 0; k < depth; k += 4)
        for (int j = 0; j < 4; j++)
          sum += patch[x * depth + k + j] * b[k * 16 + j];
      int i = x * l->out + o;
      float v = (float)sum * l->scale[o];
      if (skip)
        v += l->skip * skip[i];
      v += l->bias[o];
      dst[i] = (v <= 0) ? 0 : (v >= 255) ? 255 : (int)(v + .5f);
    }
}
#endif
static int pack_weights(XQ8 *c, int block) {
  int offset = (int)((-(uintptr_t)c->weights) & 63u);
  for (int i = 0; i < 7; i++) {
    const XQLayer *l = c->model->layer + i;
    int k = 9 * l->in, depth = (k + 7) & ~7;
    c->offset[i] = offset;
    c->depth[i] = depth;
    if (offset + depth * l->out > MAX_WEIGHT) {
      return 0;
    }
    // [output tile][K block][16 outputs][4 or 8 input bytes].
    for (int o = 0; o < l->out; o++)
      for (int t = 0; t < k; t++) {
        int8_t w = l->weight[o * k + t];
        c->weights[offset + (o / 16) * 16 * depth + (t / block) * 16 * block +
                   (o % 16) * block + t % block] = w;
        c->correction[i][o] += 128 * (int32_t)w;
      }
    offset += depth * l->out;
  }
  return 1;
}
// Full-image NHWC patches. Zero pad the halo, not the quantized activations.
static void patches(XQ8 *c, int i, int width, int stride, int channels,
                    const uint8_t *src) {
  int pitch = (width + 2) * channels;
  uint8_t *p = c->padded;
  int pad = i ? 0 : 128;
  memset(p, pad, pitch);
  for (int y = 0; y < width; y++) {
    uint8_t *r = p + (y + 1) * pitch;
    memset(r, pad, channels);
    memset(r + pitch - channels, pad, channels);
    if (i)
      memcpy(r + channels, src + y * width * channels, width * channels);
    else
      for (int x = 0; x < width; x++) {
        memcpy(r + 4 + x * 4, src + (y * width + x) * 3, 3);
        r[7 + x * 4] = 0;
      }
  }
  memset(p + (width + 1) * pitch, pad, pitch);
  int depth = c->depth[i];
  uint8_t *d = c->patch;
  for (int y = 0; y < width; y += stride)
    for (int x = 0; x < width; x += stride) {
      const uint8_t *s = p + y * pitch + x * channels;
// All three taps of a kernel row are adjacent in NHWC.
#define COPY3(L)                                                               \
  do {                                                                         \
    memcpy(d, s, L);                                                           \
    memcpy(d + L, s + pitch, L);                                               \
    memcpy(d + 2 * L, s + 2 * pitch, L);                                       \
  } while (0)
      switch (channels) {
      case 4:
        COPY3(12);
        memset(d + 36, 0, 4);
        break;
      case 16:
        COPY3(48);
        break;
      case 32:
        COPY3(96);
        break;
      case 48:
        COPY3(144);
        break;
      case 64:
        COPY3(192);
        break;
      }
#undef COPY3
      d += depth;
    }
  // The final 3x3 map needs three dummy rows for the shared spatial tiling.
  if (width / stride == 3)
    memset(d, 0, 3 * depth);
}
static const uint8_t *run_to(XQ8 *c, const uint8_t *rgb, int last) {
  const uint8_t *src = rgb;
  int width = 48;
  for (int i = 0; i <= last; i++) {
    const XQLayer *l = c->model->layer + i;
    int stride = i % 2 ? 1 : 2;
    patches(c, i, width, stride, l->in, src);
    width /= stride;
    uint8_t *dst = c->image[i % 2];
    int n = (width * width + 3) & ~3;
    c->conv(l, c->patch, c->weights + c->offset[i], c->correction[i], n,
            c->depth[i], i % 2 ? src : NULL, dst);
    src = dst;
  }
  return src;
}
NET_SCOPE int xq8_run(XQ8 *c, const uint8_t *rgb, int count, float *logits) {
  if (!c || !rgb || !logits || count < 1 || count > INT_MAX / 6912)
    return -1;
  for (int i = 0; i < count; i++, rgb += 6912, logits += 10) {
    const uint8_t *x = run_to(c, rgb, 6);
    int32_t pool[64] = {0};
    for (int p = 0; p < 9; p++)
      for (int k = 0; k < 64; k++)
        pool[k] += x[64 * p + k];
    for (int o = 0; o < 10; o++) {
      int32_t sum = 0;
      for (int k = 0; k < 64; k++)
        sum += pool[k] * c->model->fc[64 * o + k];
      logits[o] = sum * c->model->mul[o] + c->model->bias[o];
    }
  }
  return 0;
}
// CNN label order: nbakrcpRNAKBCP. The final class is the empty cell.
static void softmax(float *x, int n) {
  float peak = x[0], sum = 0;
  for (int j = 1; j < n; j++)
    if (x[j] > peak)
      peak = x[j];
  for (int j = 0; j < n; j++) {
    x[j] = expf(x[j] - peak);
    sum += x[j];
  }
  for (int j = 0; j < n; j++)
    x[j] /= sum;
}
NET_SCOPE int xq8_predict(XQ8 *c, const uint8_t *rgb, int count, int views,
                          float *out) {
  static const int kind[] = {1, 3, 4, 5, 0, 2, 6, 0, 1, 4, 5, 3, 2, 6};
  if (!c || !rgb || !out || count < 1 || count > INT_MAX / 6912 ||
      (views != 1 && views != 4))
    return -1;
  uint8_t rotated[6912];
  for (int i = 0; i < count; i++, out += 15, rgb += 6912) {
    memset(out, 0, 15 * sizeof(float));
    for (int v = 0; v < views; v++) {
      if (v) {
        for (int y = 0; y < 48; y++)
          for (int x = 0; x < 48; x++) {
            int ix = v == 1 ? 47 - y : v == 2 ? 47 - x : y;
            int iy = v == 1 ? x : v == 2 ? 47 - y : 47 - x;
            memcpy(rotated + 3 * (y * 48 + x), rgb + 3 * (iy * 48 + ix), 3);
          }
      }
      float a[10];
      xq8_run(c, v ? rotated : rgb, 1, a);
      softmax(a, 8);
      softmax(a + 8, 2);
      for (int j = 0; j < 14; j++)
        out[j] += a[kind[j]] * a[8 + (j >= 7)] / views;
      out[14] += a[7] / views;
    }
  }
  return 0;
}
