#pragma once
#include "weights/print.h"

// Sample an upright, monochrome glyph within a disc. Average the binary ink
// area into 16x16 bins. Each pixel can intersect multiple bins.
static void print_match(const uint8_t *center, int radius, int threshold,
                        int reverse, float score[8]) {
  int left = radius, top = radius, right = -radius, bottom = -radius;
  uint8_t ink[67][67];
  for (int y = -radius; y <= radius; y++)
    for (int x = -radius; x <= radius; x++) {
      int dark = center[3 * (y * PW + x) + 1] <= threshold;
      ink[y + 33][x + 33] =
          (x * x + y * y < radius * radius && dark != reverse);
      if (!ink[y + 33][x + 33])
        continue;
      if (x < left)
        left = x;
      if (x > right)
        right = x;
      if (y < top)
        top = y;
      if (y > bottom)
        bottom = y;
    }
  int w = right - left + 1, h = bottom - top + 1;
  if (w < 10 || h < 10)
    return;
  int tile[256] = {0};
  float sum = 0, sq = 0;
  for (int y = 0; y < 16; y++)
    for (int x = 0; x < 16; x++) {
      int area = 0;
      for (int j = y * h / 16; j * 16 < (y + 1) * h; j++) {
        int v = (j + 1) * 16 < (y + 1) * h ? (j + 1) * 16 : (y + 1) * h;
        v -= j * 16 > y * h ? j * 16 : y * h;
        for (int i = x * w / 16; i * 16 < (x + 1) * w; i++) {
          if (!ink[top + j + 33][left + i + 33])
            continue;
          int u = (i + 1) * 16 < (x + 1) * w ? (i + 1) * 16 : (x + 1) * w;
          u -= i * 16 > x * w ? i * 16 : x * w;
          area += u * v;
        }
      }
      tile[y * 16 + x] = area;
      sum += area;
      sq += (float)area * area;
    }
  float norm = sqrtf(fmaxf(1, sq - sum * sum / 256)) * 480;
  for (size_t k = 0; k < sizeof(glyphs) / sizeof(*glyphs); k++) {
    int dot = 0, bias = 0;
    for (int j = 0; j < 256; j++) {
      dot += tile[j] * glyphs[k].data[j];
      bias += glyphs[k].data[j];
    }
    int type = glyphs[k].type;
    score[type] = fmaxf(score[type], (dot - bias * sum / 256) / norm);
  }
}

// Only try this after the color model has failed to find both kings.
// Black paper discs are not necessarily the black player.
static void printed_board(Chess *ctx, int n, const uint8_t *cells,
                          const XqPiece *points, uint8_t *labels) {
  if (n < 5 || n > 50)
    return;
  int chrome = 0;
  for (int i = 0; i < PW * PH; i += 67) {
    const uint8_t *p = ctx->board + i * 3;
    chrome += abs(p[0] - p[1]) + abs(p[1] - p[2]);
  }
  if (chrome > 20 * (PW * PH / 67))
    return;
  float prob[90][8] = {{0}};
  int side[90] = {0}, king[2] = {-1, -1}, counts[2] = {0};
  for (int j = 0; j < n; j++) {
    const XqPiece *p = points + cells[j];
    if (p->score < .52f)
      continue;
    int r = (int)p->radius;
    int cx = (int)p->x, cy = (int)p->y;
    if (cx < 40 || cy < 40 || cx >= PW - 40 || cy >= PH - 40)
      return;
    const uint8_t *mid = ctx->board + 3 * (cy * PW + cx);
    int hist[256] = {0}, face = 0, ring = 0, nr = 0, outer = 0, no = 0;
    for (int y = -39; y <= 39; y++)
      for (int x = -39; x <= 39; x++) {
        float d = (float)(x * x + y * y) / (r * r);
        int g = mid[3 * (y * PW + x) + 1];
        if (d < .64f) {
          hist[g]++;
          face++;
        }
        if (d > .58f && d < .77f) {
          ring += g;
          nr++;
        }
        if (d > 1 && d < 1.44f) {
          outer += g;
          no++;
        }
      }
    if (!nr || !no || !face)
      return;
    int lo = 0, hi = 255, acc = 0;
    while (lo < 255 && (acc += hist[lo]) < face * .12f)
      lo++;
    acc = 0;
    while (hi > 0 && (acc += hist[hi]) < face * .16f)
      hi--;
    if (hi - lo < 65)
      return;
    int dark = ring / nr < .74f * (outer / no);
    side[j] = dark;
    counts[dark]++;
    for (int scale = 65; scale <= 86; scale += 7)
      print_match(mid, (r * scale + 50) / 100, (lo + hi) / 2, dark, prob[j]);
    for (int team = 0; team < 2; team++) {
      int t = team ? 7 : 3;
      if (prob[j][t] > .50f &&
          (legal(3, cells[j], 0) || legal(3, cells[j], 1)) &&
          (king[team] < 0 || prob[j][t] > prob[king[team]][t]))
        king[team] = j;
    }
  }
  if (counts[0] < 2 || counts[1] < 2 || king[0] < 0 || king[1] < 0 ||
      side[king[0]] == side[king[1]])
    return;
  int flip = cells[king[0]] > cells[king[1]];
  if (!legal(3, cells[king[0]], flip) || !legal(10, cells[king[1]], flip))
    return;
  uint8_t proposed[90];
  int freq[14] = {0};
  for (int j = 0; j < n; j++) {
    proposed[j] = 14;
    if (points[cells[j]].score < .52f)
      continue;
    int red = side[j] == side[king[1]];
    if (j == king[red]) {
      proposed[j] = red ? 10 : 3;
      continue;
    }
    float best = .43f;
    for (int k = 0; k < 7; k++) {
      int id = red ? opposite[k] : k;
      if (k != 3 && prob[j][k] > best && legal(id, cells[j], flip)) {
        proposed[j] = id;
        best = prob[j][k];
      }
    }
    if (proposed[j] == 14 || ++freq[proposed[j]] > limits[proposed[j]])
      return;
  }
  memcpy(labels, proposed, n);
}
