#pragma once
#include <math.h>
#include <stdint.h>

enum { RIM_DIM = 40 };
// A piece has a circular rim with a continuous radial edge. Text tends
// to cross the same annulus only in a few sectors and in mixed directions.
static void rim_features(const uint8_t *rgb, float *f) {
  float sector[8][8] = {{0}}, along[8] = {0}, across[8] = {0},
        polarity[8] = {0};
  int count[8] = {0};
  for (int y = 1; y < 47; y++)
    for (int x = 1; x < 47; x++) {
      int dx = 2 * x - 47, dy = 2 * y - 47;
      float r = sqrtf((float)(dx * dx + dy * dy));
      int bin = (int)(r / 6);
      if (bin >= 8)
        continue;
      int oct = (dx < 0) * 4 + (dy < 0) * 2 + (dx * dx > dy * dy);
      const uint8_t *p = rgb + 3 * (48 * y + x);
      float gx = 0, gy = 0;
      for (int k = 0; k < 3; k++) {
        float a = p[k + 3] - p[k - 3], b = p[k + 144] - p[k - 144];
        if (a * a + b * b > gx * gx + gy * gy) {
          gx = a;
          gy = b;
        }
      }
      float norm = 1.f / (r * sqrtf(gx * gx + gy * gy + 32.f * 32.f));
      float radial = (dx * gx + dy * gy) * norm;
      float tangent = (dx * gy - dy * gx) * norm;
      sector[bin][oct] += fabsf(radial);
      along[bin] += fabsf(radial);
      across[bin] += fabsf(tangent);
      polarity[bin] += radial;
      count[bin]++;
    }
  for (int i = 0; i < 8; i++) {
    float low = sector[i][0], high = low;
    for (int j = 1; j < 8; j++) {
      low = fminf(low, sector[i][j]);
      high = fmaxf(high, sector[i][j]);
    }
    float a = 4.f / count[i];
    *f++ = along[i] * a;
    *f++ = across[i] * a;
    *f++ = fabsf(polarity[i]) * a;
    *f++ = low * 8 * a;
    *f++ = high * 8 * a;
  }
}
