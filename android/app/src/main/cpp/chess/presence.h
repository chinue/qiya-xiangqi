#pragma once
#include "projection.h"
#include "recovery.h"
#include "weights/presence.h"

// Same CHW layout as train_presence.py. Pooling and color conversion commute.
static void disc_conv(const float *src, float *dst, int w, int ci, int co,
                      const float *weights, const float *bias) {
  for (int k = 0; k < co; k++)
    for (int y = 0; y < w; y += 2)
      for (int x = 0; x < w; x += 2) {
        float z = bias[k];
        for (int c = 0; c < ci; c++) {
          const float *p = src + c * w * w;
          const float *a = weights + 9 * (k * ci + c);
          for (int u = -1; u <= 1; u++)
            if ((unsigned)(y + u) < (unsigned)w) {
              int i = (y + u) * w + x;
              if (x)
                z += a[3 * (u + 1)] * p[i - 1];
              z += a[3 * (u + 1) + 1] * p[i];
              z += a[3 * (u + 1) + 2] * p[i + 1];
            }
        }
        *dst++ = fmaxf(0, z);
      }
}

static float disc_logit(const uint8_t *im) {
  float a[576], b[1152];
  for (int y = 0; y < 24; y++)
    for (int x = 0; x < 24; x++) {
      int sum = 0;
      for (int j = 0; j < 2; j++) {
        const uint8_t *p = im + 3 * ((2 * y + j) * 48 + 2 * x);
        sum += p[0] + 2 * p[1] + p[2] + p[3] + 2 * p[4] + p[5];
      }
      a[y * 24 + x] = sum / 2040.f - 1.f;
    }
  disc_conv(a, b, 24, 1, 8, disc_w0, disc_b0);
  disc_conv(b, a, 12, 8, 12, disc_w1, disc_b1);
  disc_conv(a, b, 6, 12, 16, disc_w2, disc_b2);
  float score = disc_b3[0];
  for (int i = 0; i < 144; i++)
    score += b[i] * disc_w3[i];
  return score;
}

// Re-examine a weak intersection at a board-relative radius. Retain its
// measured center unless both the presence test and type predictions agree.
static void check_presence(Chess *ctx, int n, const uint8_t *cells,
                           XqPiece *points, const Project *proj,
                           uint8_t *labels) {
  float radii[90];
  int cnt = 0;
  for (int j = 0; j < n; j++) {
    const XqPiece *p = points + cells[j];
    if (p->occupied && labels[j] != 14)
      radii[cnt++] = p->radius;
  }
  if (cnt < 3) {
    cnt = 0;
    for (int i = 0; i < 90; i++)
      if (points[i].occupied)
        radii[cnt++] = points[i].radius;
    if (cnt < 3)
      return;
  }
  float radius = median(radii, cnt);
  for (int j = 0; j < n; j++) {
    XqPiece *p = points + cells[j];
    int id = labels[j];
    // An off-palace king may be a partly cropped piece with a clear rim.
    if ((id == 3 || id == 10) && !legal(id, cells[j], 0) &&
        !legal(id, cells[j], 1) && p->occupied &&
        disc_logit(ctx->crops + j * 6912) > 3 && ensure_recovery(ctx)) {
      float alt[15];
      xq8_predict(ctx->recovery, ctx->crops + j * 6912, 1, 4, alt);
      int k = top_class(alt);
      if (k < 14 && k != 3 && k != 10 && (k < 7) == (id < 7) && alt[k] > .80f)
        labels[j] = k;
      continue;
    }
    if (p->score > .56f || p->col == 0 || p->col == 8)
      continue;
    int middle = p->row >= 3 && p->row <= 6;
    if (middle && (id == 14 || (p->radius >= .85f * radius &&
                                disc_logit(ctx->crops + j * 6912) >= -3.f)))
      continue;
    if (!middle && id != 14)
      continue;
    XqPiece q = *p;
    q.radius = radius;
    float gx = (p->col + 1) * PITCH, gy = (p->row + 1) * PITCH;
    uint8_t tile[6912];
    float peak = -1000;
    int good = 0;
    XqPiece best = q;
    int edge = p->row == 0 || p->row == 9;
    int reach = edge ? 16 : 8;
    // A single plausible placement is enough to retain a middle-rank piece.
    for (int y = p->row == 0 ? -24 : -16;
         y <= (p->row == 9 ? 24 : 16) && (!middle || peak < .5f); y += 8)
      for (int x = -reach; x <= reach; x += 8) {
        q.x = gx + x;
        q.y = gy + y;
        crop_piece(ctx->board, &q, tile);
        float z = disc_logit(tile);
        if (z > 3)
          good++;
        if (z > peak) {
          peak = z;
          best = q;
        }
        if (middle && peak >= .5f)
          break;
      }
    if (middle) {
      if (peak < .5f)
        labels[j] = 14;
      continue;
    }
    if (peak < 4 || good < 2) {
      // A hand or caption can cover the rim. Require stronger type support
      // at two scales if only the center stroke of the disc is visible.
      if (p->score < .40f || peak < 1.5f || p->radius > .8f * radius)
        continue;
      float a[15], b[15];
      rescore(ctx, *p, radius, a);
      rescore(ctx, *p, fminf(33, radius * 1.1f), b);
      int k = top_class(a);
      if (k != 14 && k != 3 && k != 10 && top_class(b) == k && a[k] > .90f &&
          b[k] > .8f)
        labels[j] = k;
      continue;
    }
    if (best.x != p->x || best.y != p->y) {
      float original = disc_logit(ctx->crops + j * 6912);
      if (original > peak)
        best = *p;
    }
    float a[15], b[15];
    rescore(ctx, best, best.radius, a);
    rescore(ctx, best, radius * .93f, b);
    int k = top_class(a);
    if (k == 14 || k == 3 || k == 10 || top_class(b) != k || a[k] < .5f ||
        b[k] < .45f) {
      if (!edge)
        continue;
      // The presence peak is not necessarily the best center for the glyph.
      // Refine a back-rank candidate if the two type predictions disagree.
      float support = .80f;
      k = 14;
      for (int y = -24; y <= 24; y += 4)
        for (int x = -16; x <= 16; x += 4) {
          q.x = gx + x;
          q.y = gy + y;
          if (fabsf(q.x - best.x) > 8 || fabsf(q.y - best.y) > 8)
            continue;
          crop_piece(ctx->board, &q, tile);
          if (disc_logit(tile) < 3)
            continue;
          rescore(ctx, q, radius, a);
          int id2 = top_class(a);
          if (id2 == 14 || id2 == 3 || id2 == 10 || a[id2] < support)
            continue;
          rescore(ctx, q, radius * .93f, b);
          if (top_class(b) == id2 && b[id2] > .75f) {
            support = a[id2];
            k = id2;
            best = q;
          }
        }
      if (k == 14)
        continue;
    }
    if (!legal(k, cells[j], 0) && !legal(k, cells[j], 1))
      continue;
    Point loc = apply(proj, best.x / 64 - 1, best.y / 64 - 1);
    if (!isfinite(loc.x) || !isfinite(loc.y))
      continue;
    best.cx = loc.x;
    best.cy = loc.y;
    *p = best;
    crop_piece(ctx->board, p, ctx->crops + 6912 * j);
    labels[j] = k;
  }
}
