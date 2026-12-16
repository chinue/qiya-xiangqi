#pragma once
// Keep the extractor identical between the offline miner and the C runtime.
// No board coordinates, filenames or template IDs enter the network.
enum { FEATURES = 88 };
static void features(const uint8_t *rgb, const XqPiece *p, const float *scores,
                     float *f) {
  for (int i = 0; i < 15; ++i)
    f[i] = 3 * scores[i];
  Ink color = ink(rgb);
  f[15] = color.rg / 64;
  f[16] = color.bg / 64;
  f[17] = (p->score - .55f) * 5;
  f[18] = (p->radius - 24) / 6;
  f[19] = fabsf(p->x - (p->col + 1) * PITCH) / 16;
  f[20] = fabsf(p->y - (p->row + 1) * PITCH) / 24;
  int sum[3] = {0}, blocks[64] = {0};
  for (int y = 0; y < 48; ++y)
    for (int x = 0; x < 48; ++x, rgb += 3) {
      for (int k = 0; k < 3; ++k)
        sum[k] += rgb[k];
      blocks[y / 6 * 8 + x / 6] += rgb[1];
    }
  for (int k = 0; k < 3; ++k)
    f[21 + k] = (sum[k] / 2304.f - 128) / 96;
  for (int i = 0; i < 64; ++i)
    f[24 + i] = (blocks[i] / 36.f - sum[1] / 2304.f) / 64;
}
