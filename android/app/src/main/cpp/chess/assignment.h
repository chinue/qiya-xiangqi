#pragma once
#include "correct_impl.h"
#include <string.h>

// Do this on final grid coordinates, including any perspective correction.
static int valid_layout(int n, const uint8_t *cell, const uint8_t *label) {
  int used[90] = {0}, counts[14] = {0}, black = -1, red = -1;
  for (int j = 0; j < n; j++) {
    int k = label[j];
    if (k == 14)
      continue;
    if (k >= 14 || cell[j] >= 90 || used[cell[j]]++ || ++counts[k] > limits[k])
      return 0;
    if (k == 3)
      black = cell[j];
    if (k == 10)
      red = cell[j];
  }
  if (black < 0 || red < 0)
    return 0;
  int flipped = black > red;
  unsigned home_files[2] = {0};
  for (int j = 0; j < n; j++) {
    int k = label[j];
    if (k == 14)
      continue;
    if (!legal(k, cell[j], flipped))
      return 0;
    // Before crossing the river a pawn cannot change files. Count each
    // side separately and keep the rule invariant under 180-degree rotation.
    if (k == 6 || k == 13) {
      int side = k == 13;
      int home_bottom = side != flipped;
      if ((cell[j] >= 45) == home_bottom) {
        unsigned file = 1u << (cell[j] % 9);
        if (home_files[side] & file)
          return 0;
        home_files[side] |= file;
      }
    }
  }
  return 1;
}

#ifndef CHESS_NO_REVIEW
// Rectangular Hungarian assignment: 32 inventory slots compete for up to 90
// cells. Unused pieces go to dummy columns. Both generals must be assigned
// to real candidates with visual support. Compare both board orientations.
enum { INVENTORY = 32, COLS = 90 + INVENTORY };
static float assign_side(int n, const uint8_t *cells,
                         const float evidence[][15], int flip, uint8_t *out) {
  int types[INVENTORY + 1], size = 0;
  for (int k = 0; k < 14; k++)
    for (int j = 0; j < limits[k]; j++)
      types[++size] = k;
  int m = n + size;
  float price[14][90];
  for (int k = 0; k < 14; k++)
    for (int j = 0; j < n; j++) {
      float p = evidence[j][k], empty = evidence[j][14];
      int king = k == 3 || k == 10;
      int eligible = legal(k, cells[j], flip) && p >= (king ? .12f : .025f) &&
                     (!king || p > empty);
      if (king) {
        for (int other = 0; other < 14; other++)
          if (p < .30f * evidence[j][other])
            eligible = 0;
      }
      price[k][j] = eligible ? logf(fmaxf(empty, .002f) / p) : 2000.f;
    }
  int at[COLS + 1] = {0}, prev[COLS + 1] = {0};
  float u[INVENTORY + 1] = {0}, v[COLS + 1] = {0};
  for (int i = 1; i <= size; i++) {
    float slack[COLS + 1];
    int seen[COLS + 1] = {0};
    for (int j = 1; j <= m; j++)
      slack[j] = 1e8f;
    at[0] = i;
    int cur = 0;
    do {
      seen[cur] = 1;
      int row = at[cur], k = types[row], next = 0;
      float delta = 1e8f;
      for (int col = 1; col <= m; col++) {
        if (seen[col])
          continue;
        float cost =
            col <= n ? price[k][col - 1] : ((k == 3 || k == 10) ? 500.f : 0.f);
        float d = cost - u[row] - v[col];
        if (d < slack[col]) {
          slack[col] = d;
          prev[col] = cur;
        }
        if (slack[col] < delta) {
          delta = slack[col];
          next = col;
        }
      }
      for (int col = 0; col <= m; col++) {
        if (seen[col]) {
          u[at[col]] += delta;
          v[col] -= delta;
        } else
          slack[col] -= delta;
      }
      cur = next;
    } while (at[cur]);
    do {
      int col = prev[cur];
      at[cur] = at[col];
      cur = col;
    } while (cur);
  }
  memset(out, 14, n);
  float cost = 0;
  for (int j = 0; j < n; j++)
    if (at[j + 1]) {
      int k = types[at[j + 1]];
      out[j] = k;
      cost += price[k][j];
    }
  // A forced pairing of two ambiguous palace candidates is not enough.
  float anchor = 0;
  for (int j = 0; j < n; j++)
    if (out[j] == 3 || out[j] == 10)
      anchor = fmaxf(anchor, evidence[j][out[j]]);
  return anchor >= .45f && valid_layout(n, cells, out) ? cost : 1e8f;
}

static int assign_layout(int n, const uint8_t *cells,
                         const float evidence[][15], uint8_t *labels) {
  uint8_t normal[90], rotated[90];
  float a = assign_side(n, cells, evidence, 0, normal);
  float b = assign_side(n, cells, evidence, 1, rotated);
  if (fminf(a, b) >= 1e8f || fabsf(a - b) < .25f)
    return 0;
  memcpy(labels, a < b ? normal : rotated, n);
  return 1;
}
#endif
