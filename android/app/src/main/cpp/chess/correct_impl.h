#pragma once
#include <math.h>
#include <stdint.h>
#include <stdlib.h>

// Indices follow nbakrcpRNAKBCP. Empty is the last class.
static const int opposite[14] = {8, 11, 9, 10, 7, 12, 13, 4, 0, 2, 3, 1, 5, 6};
static const int limits[14] = {2, 2, 2, 1, 2, 2, 5, 2, 2, 2, 1, 2, 2, 5};
typedef struct {
  float rg, bg;
} Ink;
static int cmp(const void *a, const void *b) {
  float x = *(const float *)a, y = *(const float *)b;
  return (x > y) - (x < y);
}
static float median(float *values, int n) {
  qsort(values, n, sizeof(float), cmp);
  return (values[n / 2] + values[(n - 1) / 2]) * .5f;
}

// Select the lowest green values inside the face to downweight the light
// background. Fractional weights at the cutoff avoid orientation bias.
static Ink ink(const uint8_t *crop) {
  int freq[256] = {0}, rg[256] = {0}, bg[256] = {0};
  for (int y = -14; y <= 14; y++)
    for (int x = -14; x <= 14; x++) {
      if (x * x + y * y >= 225)
        continue;
      const uint8_t *p = crop + 3 * ((24 + y) * 48 + 24 + x);
      int g = p[1];
      freq[g]++;
      rg[g] += p[0] - g;
      bg[g] += p[2] - g;
    }
  int left = 128;
  Ink result = {0};
  for (int i = 0; i < 256 && left > 0; i++)
    if (freq[i]) {
      int take = freq[i] < left ? freq[i] : left;
      float weight = (float)take / freq[i] / 128;
      result.rg += rg[i] * weight;
      result.bg += bg[i] * weight;
      left -= take;
    }
  return result;
}
static float dist(Ink a, Ink b) {
  float u = a.rg - b.rg, v = a.bg - b.bg;
  return sqrtf(u * u + v * v);
}
static int legal(int id, int cell, int flipped) {
  int x = cell % 9, y = cell / 9;
  // rank relative to that side's home edge
  if ((id >= 7) != flipped)
    y = 9 - y;
  switch (id >= 7 ? opposite[id] : id) {
  case 3:
    return x >= 3 && x <= 5 && y <= 2;
  case 2:
    return (x == 4 && y == 1) || ((x == 3 || x == 5) && (y == 0 || y == 2));
  case 1:
    return ((y == 0 || y == 4) && (x == 2 || x == 6)) ||
           (y == 2 && (x == 0 || x == 4 || x == 8));
  case 6:
    return y >= 3 && (y >= 5 || x % 2 == 0);
  default:
    return 1;
  }
}
CORRECT_SCOPE int xq_correct(int n, const uint8_t *cells, const uint8_t *crops,
                             const float *probs, int flags, uint8_t *labels,
                             uint8_t *reasons) {
  if (n < 0 || n > 90 || !cells || !crops || !probs || !labels || !reasons)
    return -1;
  int counts[15] = {0}, king[2] = {-1, -1}, anchors[2] = {0};
  float rg[2][90], bg[2][90], red[90] = {0};
  Ink colors[90], ref[2];
  int seen[90] = {0};
  for (int i = 0; i < n; i++) {
    if (cells[i] >= 90 || seen[cells[i]]++)
      return -1;
    const float *p = probs + i * 15;
    int id = 0;
    for (int k = 0; k < 15; k++) {
      if (!isfinite(p[k]) || p[k] < 0 || p[k] > 1.0001f)
        return -1;
      if (p[k] > p[id])
        id = k;
      if (k >= 7 && k < 14)
        red[i] += p[k];
    }
    counts[id]++;
    labels[i] = id;
    reasons[i] = 0;
    if (id == 14)
      continue;
    int side = id >= 7;
    if ((id == 3 || id == 10) && p[id] >= .65f)
      king[side] = cells[i];
    if (flags & 1) {
      colors[i] = ink(crops + i * 48 * 48 * 3);
      if (p[id] > .90f) {
        int j = anchors[side]++;
        rg[side][j] = colors[i].rg;
        bg[side][j] = colors[i].bg;
      }
    }
  }
  int rules = (flags & 2) && counts[3] == 1 && counts[10] == 1 &&
              king[0] >= 0 && king[1] >= 0;
  int flip = king[0] > king[1];
  rules = rules && legal(3, king[0], flip) && legal(10, king[1], flip);
  if (anchors[0] >= 3 && anchors[1] >= 3) {
    for (int s = 0; s < 2; s++)
      ref[s] = (Ink){median(rg[s], anchors[s]), median(bg[s], anchors[s])};
    float sep = dist(ref[0], ref[1]);
    if (sep >= 18)
      for (int i = 0; i < n; i++) {
        int old = labels[i], side = old >= 7;
        if (old == 14 || old == 3 || old == 10)
          continue;
        int alt = opposite[old];
        float confidence = side ? red[i] : 1 - red[i] - probs[i * 15 + 14];
        if (confidence >= .90f || counts[alt] >= limits[alt])
          continue;
        if (rules && !legal(alt, cells[i], flip))
          continue;
        if (dist(colors[i], ref[!side]) < .34f * sep &&
            dist(colors[i], ref[side]) > .60f * sep) {
          labels[i] = alt;
          counts[old]--;
          counts[alt]++;
          reasons[i] = 1;
        }
      }
  }
  if (rules)
    for (int i = 0; i < n; i++) {
      int old = labels[i];
      if (old == 14 || old == 3 || old == 10 || legal(old, cells[i], flip))
        continue;
      const float *p = probs + i * 15;
      int alt = opposite[old];
      if (!legal(alt, cells[i], flip) || counts[alt] >= limits[alt] ||
          p[alt] < .025f) {
        alt = -1;
        for (int k = 0; k < 14; k++) {
          if (k == 3 || k == 10 || counts[k] >= limits[k] ||
              !legal(k, cells[i], flip))
            continue;
          if (p[k] >= .12f && p[k] >= .35f * p[old] &&
              (alt < 0 || p[k] > p[alt]))
            alt = k;
        }
      }
      if (alt >= 0) {
        labels[i] = alt;
        counts[old]--;
        counts[alt]++;
        reasons[i] = 2;
      }
    }
  return 0;
}
