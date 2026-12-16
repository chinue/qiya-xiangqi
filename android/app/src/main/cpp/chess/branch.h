#pragma once
#include "chess.h"
// Each translation unit instantiates the same geometry with its own lane width.
#include "internal.h"
#define GRID_SCOPE static
#define xq_locate_scratch FN(chess_grid_)
#define xq_centers_scratch FN(chess_centers_)
#define xq_warp FN(chess_warp_)
#include "grid_impl.h"

#ifdef CHESS_LANES
#define KERNEL FN(chess_conv_)
#if defined(__aarch64__)
#include "conv_arm.h"
#else
#include "conv_x86.h"
#endif
#define BRANCH_SCOPE
#else
#define BRANCH_SCOPE static
#endif
BRANCH_SCOPE int FN(chess_run_)(const uint8_t *rgb, int w, int h,
                                float *corners, XqPiece *pieces,
                                uint8_t *rectified, void *workspace) {
  float quality = xq_locate_scratch(rgb, w, h, corners, workspace, 0);
  float wide[8], fit = 0;
  int searched = 0;
  if (quality >= .43f) {
    float span = corners[2] - corners[0] + corners[4] - corners[6];
    float height = corners[5] - corners[3] + corners[7] - corners[1];
    // Repeating grid lines can produce a half-width lattice. Keep the
    // alternate geometry even if it does not win on the first comparison.
    if (span < .72f * height) {
      fit = xq_locate_scratch(rgb, w, h, wide, workspace, 1);
      searched = 1;
      if (fit > .60f && fit > quality &&
          wide[2] - wide[0] > 1.5f * (corners[2] - corners[0])) {
        XqPiece alternate[90];
        int hits = xq_centers_scratch(rgb, w, h, wide, alternate, rectified,
                                      workspace);
        if (hits < 3) {
          int n = xq_centers_scratch(rgb, w, h, corners, pieces, rectified,
                                     workspace);
          if (n > 0)
            return n;
          // The narrow pass overwrote the pixels. Restore just the warp,
          // without another grid search, edge pass or circle detection.
          if (hits <= 0 || !xq_warp(rgb, w, h, wide, rectified, PW, PH, PITCH,
                                    PITCH, PITCH, -1))
            return CHESS_NO_PIECES;
        }
        memcpy(corners, wide, sizeof(wide));
        memcpy(pieces, alternate, sizeof(alternate));
        return hits;
      }
    }
    int n =
        xq_centers_scratch(rgb, w, h, corners, pieces, rectified, workspace);
    if (n > 0)
      return n;
  }
  if (!searched)
    fit = xq_locate_scratch(rgb, w, h, wide, workspace, 1);
  if (fit >= .60f && fit > quality) {
    int n = xq_centers_scratch(rgb, w, h, wide, pieces, rectified, workspace);
    if (n > 0) {
      memcpy(corners, wide, sizeof(wide));
      return n;
    }
  }
  return quality < .43f ? CHESS_NO_GRID : CHESS_NO_PIECES;
}
