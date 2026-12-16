#pragma once
#include "rim.h"
#include "weights/rim.h"
// Use a conservative logit cutoff only on weak circles near the river.
static int likely_text(const uint8_t *rgb) {
  float features[RIM_DIM];
  rim_features(rgb, features);
  float score = rim_b2[0];
  for (int i = 0; i < 24; i++) {
    float z = rim_b1[i];
    for (int j = 0; j < RIM_DIM; j++)
      z += rim_w1[i * RIM_DIM + j] * features[j];
    score += fmaxf(0, z) * rim_w2[i];
  }
  return score > 4;
}
// Compare a borderline detection with other pieces on this board.
static int top_class(const float *a) {
  int k = 0;
  for (int i = 1; i < 15; i++)
    if (a[i] > a[k])
      k = i;
  return k;
}

static void rescore(Chess *ctx, XqPiece p, float radius, float *a) {
  uint8_t crop[6912];
  p.radius = fminf(33, fmaxf(15, radius));
  crop_piece(ctx->board, &p, crop);
  xq8_predict(&ctx->primary, crop, 1, 4, a);
}

static XQ8 *angle_net(Chess *ctx);
static void review_board(Chess *ctx, int n, const uint8_t *cells,
                         const XqPiece *points, float *scores,
                         uint8_t *labels) {
  float sizes[90];
  int m = 0, weak = 0;
  for (int j = 0; j < n; j++) {
    const XqPiece *p = points + cells[j];
    if (p->score > .55f && labels[j] != 14)
      sizes[m++] = p->radius;
    if (p->row >= 4 && p->row <= 5 && p->score < .50f)
      weak++;
  }
  float radius = m >= 3 ? median(sizes, m) : 0;
  int kings[2] = {0}, pos[2] = {0};
  for (int j = 0; j < n; j++) {
    int k = labels[j];
    if (k == 3 || k == 10) {
      kings[k == 10]++;
      pos[k == 10] = cells[j];
    }
  }
  for (int j = 0; j < n; j++) {
    const XqPiece *p = points + cells[j];
    int id = labels[j];
    if (id == 3 || id == 10)
      continue;
    float *s = scores + 15 * j;
    // River lettering and captions create small loops in a band of clutter.
    if (p->row >= 4 && p->row <= 5 && p->score < .56f &&
        (likely_text(ctx->crops + j * 6912) ||
         (radius && (p->radius < .73f * radius ||
                     (weak >= 3 && p->score < .45f &&
                      fabsf(p->y - 64 * (1 + p->row)) < 12))))) {
      labels[j] = 14;
      continue;
    }
    if (id == 14 && radius && p->score >= .47f && p->radius < .9f * radius) {
      XqPiece grid = *p;
      grid.x = (1 + p->col) * 64;
      grid.y = (1 + p->row) * 64;
      float a[15];
      rescore(ctx, grid, radius, a);
      int k = top_class(a);
      if (k != 3 && k != 10 && k != 14 && a[k] > .94f)
        labels[j] = k;
    }
    // A clipped outer file can hide one side of the rim. Check a grid-centered
    // crop at two scales before admitting a weak candidate.
    if (id == 14 && radius && (p->col == 0 || p->col == 8) &&
        p->radius >= .85f * radius && p->radius <= 1.2f * radius &&
        p->score >= .35f && kings[0] == 1 && kings[1] == 1) {
      XqPiece grid = *p;
      grid.x = (1 + p->col) * 64;
      grid.y = (1 + p->row) * 64;
      float a[15], b[15];
      rescore(ctx, grid, radius, a);
      rescore(ctx, grid, radius * 1.2f, b);
      int k = top_class(b);
      if (k != 3 && k != 10 && k != 14 && top_class(a) == k && a[k] > .5f &&
          b[k] > .55f && legal(k, cells[j], pos[0] > pos[1]) &&
          !likely_text(ctx->crops + j * 6912))
        labels[j] = k;
    }
    // A weak circle in a contiguous group can share a rim with its neighbours.
    if (id == 14 && p->score >= .42f && !p->occupied && p->row != 4 &&
        p->row != 5) {
      int adjacent = 0;
      float local[8];
      for (int t = 0; t < n; t++) {
        const XqPiece *v = points + cells[t];
        if (v->occupied && labels[t] != 14 && abs(p->row - v->row) <= 1 &&
            abs(p->col - v->col) <= 1)
          local[adjacent++] = v->radius;
      }
      if (adjacent >= 2) {
        float a[15], b[15];
        XqPiece grid = *p;
        grid.x = 64 * (1 + p->col);
        grid.y = 64 * (1 + p->row);
        float size = median(local, adjacent);
        rescore(ctx, *p, size, a);
        rescore(ctx, grid, size, b);
        int k = top_class(a);
        if (k != 14 && k != 3 && k != 10 && top_class(b) == k && a[k] > .50f &&
            b[k] > .50f)
          labels[j] = k;
      }
    }
    if (id == 14)
      continue;
    // A clipped rim can displace the center on either back rank. Cross-check
    // a grid-centered patch with both networks before changing the type.
    if (radius && (p->row == 0 || p->row == 9) && p->occupied && s[id] < .55f &&
        kings[0] == 1 && kings[1] == 1 &&
        fabsf(p->y - (p->row + 1) * PITCH) > .2f * radius && angle_net(ctx)) {
      XqPiece grid = *p;
      grid.x = (1 + p->col) * PITCH;
      grid.y = (1 + p->row) * PITCH;
      grid.radius = radius;
      uint8_t tile[6912];
      float a[15], b[15];
      crop_piece(ctx->board, &grid, tile);
      xq8_predict(&ctx->primary, tile, 1, 4, a);
      xq8_predict(ctx->angles, tile, 1, 4, b);
      int k = top_class(a);
      if (k != id && k != 14 && k != 3 && k != 10 && (k < 7) == (id < 7) &&
          top_class(b) == k && a[k] > .65f && b[k] > .85f &&
          legal(k, cells[j], pos[0] > pos[1])) {
        labels[j] = k;
        continue;
      }
    }
    // A loop in the character can be mistaken for a small disc. Require
    // two larger, independently scored crops to agree on a replacement.
    if (radius && p->occupied && p->score < .56f && p->radius < .94f * radius &&
        s[id] < .80f && kings[0] == 1 && kings[1] == 1) {
      float a[15], b[15];
      XqPiece mid = *p;
      mid.x = roundf(.5f * (mid.x + (p->col + 1) * PITCH));
      mid.y = roundf(.5f * (mid.y + (p->row + 1) * PITCH));
      rescore(ctx, *p, radius, a);
      rescore(ctx, mid, radius * 1.13f, b);
      int k = top_class(a);
      if (k != id && k != 3 && k != 10 && k != 14 && (k < 7) == (id < 7) &&
          top_class(b) == k && a[k] > .60f && b[k] > .60f &&
          a[k] + b[k] > 1.5f && legal(k, cells[j], pos[0] > pos[1])) {
        labels[j] = k;
        continue;
      }
    }
    if (kings[0] == 1 && kings[1] == 1 &&
        !legal(id, cells[j], pos[0] > pos[1])) {
      float a[15];
      rescore(ctx, *p, p->radius * 1.22f, a);
      int k = top_class(a);
      if (k != 14 && k != 3 && k != 10 && legal(k, cells[j], pos[0] > pos[1]) &&
          a[k] > .75f && s[k] > .12f)
        labels[j] = k;
    }
  }
  // If exactly one king is missing, check a tighter crop in the opposite
  // palace.
  for (int side = 0; side < 2; side++) {
    if (kings[side] || kings[!side] != 1)
      continue;
    int flip = side ? pos[0] >= 45 : pos[1] < 45;
    int king = side ? 10 : 3;
    int pick = -1;
    for (int j = 0; j < n; j++) {
      const XqPiece *p = points + cells[j];
      if (!legal(king, cells[j], flip) || p->score < .6f || labels[j] == 14 ||
          labels[j] == 3 || labels[j] == 10)
        continue;
      float *s = scores + 15 * j;
      if (s[top_class(s)] > .55f || s[king] < .02f)
        continue;
      float a[15], b[15];
      rescore(ctx, *p, p->radius * .65f, a);
      rescore(ctx, *p, p->radius * .75f, b);
      int agree =
          top_class(a) == king && top_class(b) == king && a[king] + b[king] > 1;
      if (!agree && s[top_class(s)] < .45f && p->score > .65f) {
        uint8_t crop[6912];
        XqPiece tight = *p;
        tight.radius = fmaxf(15, p->radius * .65f);
        crop_piece(ctx->board, &tight, crop);
        xq8_predict(ctx->fallback, crop, 1, 4, a);
        tight.radius = fmaxf(15, p->radius * .75f);
        crop_piece(ctx->board, &tight, crop);
        xq8_predict(ctx->fallback, crop, 1, 4, b);
        agree = top_class(a) == king && top_class(b) == king &&
                a[king] + b[king] > .65f;
      }
      if (agree) {
        if (pick >= 0) {
          pick = -1;
          break;
        }
        pick = j;
      }
    }
    if (pick >= 0)
      labels[pick] = king;
  }
}
