#pragma once
#include "weights/recovery.h"

// Estimate the ink and face from the center, excluding the outer rim.
// Use the same gain on all channels to preserve the red/black distinction.
static void tone_range(const uint8_t *a, int *low, int *high) {
  int hist[256] = {0};
  for (int y = 10; y < 38; y++)
    for (int x = 10; x < 38; x++)
      hist[a[(y * 48 + x) * 3 + 1]]++;
  int lo = 0, hi = 255, n = 0;
  while (lo < 255 && (n += hist[lo]) < 79)
    lo++;
  n = 0;
  while (hi > 0 && (n += hist[hi]) < 79)
    hi--;
  *low = lo;
  *high = hi;
}

static void adjust_tone(uint8_t *a, float board_lo, float board_hi) {
  int lo, hi;
  tone_range(a, &lo, &hi);
  float lower = .7f * lo + .3f * board_lo;
  float upper = .7f * hi + .3f * board_hi;
  float gain = fminf(2.8f, 180.f / fmaxf(upper - lower, 1));
  for (int j = 0; j < 6912; j++) {
    float v = (a[j] - lower) * gain + 35;
    a[j] = (uint8_t)fmaxf(0, fminf(255, v + .5f));
  }
}

// Normalized correlation of the interior strokes, allowing for displaced
// centers. Reject flat patches. Compare only likely pieces of the same side.
static float matched_ink(const uint8_t *a, const uint8_t *b) {
  float high = 0;
  for (int dy = -8; dy <= 8; dy++)
    for (int dx = -8; dx <= 8; dx++) {
      int ab = 0, aa = 0, bb = 0, sa = 0, sb = 0;
      for (int y = 11; y < 37; y += 2)
        for (int x = 11; x < 37; x += 2) {
          int u = a[48 * y + x], v = b[48 * (y + dy) + x + dx];
          sa += u;
          sb += v;
          ab += u * v;
          aa += u * u;
          bb += v * v;
        }
      float va = aa - sa * sa / 169.f, vb = bb - sb * sb / 169.f;
      if (va > 169 * 64 && vb > 169 * 64)
        high = fmaxf(high, (ab - sa * sb / 169.f) / sqrtf(va * vb));
    }
  return high;
}
static void glyph_patch(Chess *ctx, XqPiece p, float radius, uint8_t *im) {

  p.radius = radius;

  crop_piece(ctx->board, &p, im);
  int lo, hi;
  tone_range(im, &lo, &hi);
  for (int k = 0; k < 2304; k++) {
    int v = (hi - im[3 * k + 1]) * 255 / (hi > lo ? hi - lo : 1);
    im[k] = v < 0 ? 0 : v > 255 ? 255 : v;
  }
}
// A legal but weak type prediction may still hide a matching pair of
// defenders. Require a visual match and independent evidence at both cells.
static void review_pairs(Chess *ctx, int n, const uint8_t *cells,
                         const XqPiece *points, const float *scores,
                         uint8_t *labels) {
  int flipped = 0;
  for (int i = 0; i < n; i++)
    if (labels[i] == 3)
      flipped = cells[i] >= 45;
  const int roles[] = {1, 2, 9, 11};
  for (int t = 0; t < 4; t++) {
    int k = roles[t], pair[2], count = 0;
    for (int i = 0; i < n; i++) {
      const float *p = scores + i * 15;
      if (!legal(k, cells[i], flipped) || labels[i] == 14 || labels[i] == 3 ||
          labels[i] == 10 || p[k] < .035f || p[top_class(p)] > .60f)
        continue;
      if (count < 2)
        pair[count] = i;
      count++;
    }
    if (count != 2)
      continue;
    int i = pair[0], j = pair[1];
    if ((labels[i] == k && labels[j] == k) ||
        scores[15 * i + k] + scores[15 * j + k] < .20f)
      continue;
    XqPiece a = points[cells[i]], b = points[cells[j]];
    if (!a.occupied || !b.occupied)
      continue;
    uint8_t x[6912], y[6912];
    float radius = (a.radius + b.radius) * .5f;
    glyph_patch(ctx, a, radius, x);
    glyph_patch(ctx, b, radius, y);
    if (matched_ink(x, y) + matched_ink(y, x) < 1.20f)
      continue;
    int old_i = labels[i], old_j = labels[j];
    labels[i] = labels[j] = k;
    if (!valid_layout(n, cells, labels)) {
      labels[i] = old_i;
      labels[j] = old_j;
    }
  }
}

static void shared_ink(Chess *ctx, int n, const uint8_t *cells,
                       const XqPiece *points, float radius,
                       float evidence[][15]) {
  int side[90], nearest[90];
  float similarity[90];
  for (int j = 0; j < n; j++) {
    side[j] = -1;
    nearest[j] = -1;
    similarity[j] = .60f;
    if (evidence[j][14] > .15f)
      continue;
    float red = 0;
    for (int k = 7; k < 14; k++)
      red += evidence[j][k];
    if (red > .28f && red < .72f)
      continue;
    side[j] = red > .5f;
    uint8_t *im = ctx->crops + j * 6912;
    glyph_patch(ctx, points[cells[j]], radius, im);
    for (int i = 0; i < j; i++)
      if (side[i] == side[j]) {
        float s = .5f * (matched_ink(im, ctx->crops + i * 6912) +
                         matched_ink(ctx->crops + i * 6912, im));
        if (s > similarity[i]) {
          similarity[i] = s;
          nearest[i] = j;
        }
        if (s > similarity[j]) {
          similarity[j] = s;
          nearest[j] = i;
        }
      }
  }
  for (int i = 0; i < n; i++) {
    int j = nearest[i];
    if (j <= i || nearest[j] != i)
      continue;
    // Matching glyphs on two separate cells cannot both be the same king.
    // A pair on two legal advisor or elephant squares supplies extra evidence.
    int flip = side[i] ? cells[i] < 45 : cells[i] >= 45;
    for (int k = 0; k < 14; k++) {
      float a = evidence[i][k], b = evidence[j][k];
      int type = k >= 7 ? opposite[k] : k;
      int common =
          type != 3 && legal(k, cells[i], flip) && legal(k, cells[j], flip);
      float pair = common ? sqrtf(a * b) : 0;
      if ((type == 1 || type == 2) && pair > .08f)
        pair *= 3;
      evidence[i][k] = .08f * a + .92f * pair;
      evidence[j][k] = .08f * b + .92f * pair;
    }
  }
}

static int ensure_recovery(Chess *ctx) {
  if (!ctx->recovery) {
    XQ8 *net = calloc(1, sizeof(*net));
    if (!net || !init_net(net, &xq_recovery, ctx->backend)) {
      free(net);
      return 0;
    }
    ctx->recovery = net;
  }
  return 1;
}

// Execute only for otherwise invalid layouts. Never create a new occupied
// location that was not proposed by the geometry detector.
static int recover_layout(Chess *ctx, int n, const uint8_t *cells,
                          const XqPiece *points, uint8_t *labels) {
  if (n < 2 || !ctx->fallback)
    return 0;
  if (!ensure_recovery(ctx))
    return 0;
  float lows[90], highs[90], radii[90];
  int m = 0;
  for (int j = 0; j < n; j++) {
    const XqPiece *p = points + cells[j];
    if (!p->occupied)
      continue;
    int lo, hi;
    tone_range(ctx->crops + j * 6912, &lo, &hi);
    lows[m] = lo;
    highs[m] = hi;
    radii[m++] = p->radius;
  }
  if (!m)
    return 0;
  float low = median(lows, m), high = median(highs, m),
        radius = median(radii, m);
  float evidence[90][15] = {0};
  for (int j = 0; j < n; j++) {
    XqPiece p = points[cells[j]];
    float *e = evidence[j];
    if (p.score < .40f || (p.score < .55f && p.radius < radius * .67f &&
                           (p.row == 4 || p.row == 5))) {
      e[14] = 1;
      continue;
    }
    const uint8_t *a = ctx->crops + j * 6912;
    // A small loop may outline only the character. Try the typical disc size
    // at a center bounded by the grid spacing before declaring the cell empty.
    int partial = p.radius < .75f * radius && p.row != 4 && p.row != 5;
    if (partial) {
      p.radius = radius;
      float gx = (1 + p.col) * PITCH, gy = (1 + p.row) * PITCH;
      if (fabsf(p.x - gx) > .20f * PITCH)
        p.x = gx;
      if (fabsf(p.y - gy) > .20f * PITCH)
        p.y = gy;
      crop_piece(ctx->board, &p, ctx->crops + j * 6912);
    }
    float primary[15], raw[15], norm[15], grid[15];
    uint8_t adjusted[6912];
    xq8_predict(&ctx->primary, a, 1, ctx->views, primary);
    xq8_predict(ctx->recovery, a, 1, ctx->views, raw);
    memcpy(adjusted, a, sizeof(adjusted));
    adjust_tone(adjusted, low, high);
    xq8_predict(ctx->recovery, adjusted, 1, ctx->views, norm);
    p.x = (p.col + 1) * PITCH;
    p.y = (p.row + 1) * PITCH;
    p.radius = radius;
    crop_piece(ctx->board, &p, adjusted);
    xq8_predict(ctx->recovery, adjusted, 1, ctx->views, grid);
    for (int k = 0; k < 15; k++)
      e[k] =
          .15f * primary[k] + .35f * raw[k] + .25f * norm[k] + .25f * grid[k];
    if (!p.occupied && !partial && points[cells[j]].radius < .70f * radius)
      e[14] = fmaxf(.38f, e[14]);
    else
      e[14] = fmaxf(e[14], p.occupied ? .008f : .04f);
  }
  shared_ink(ctx, n, cells, points, radius, evidence);
  return assign_layout(n, cells, evidence, labels);
}
