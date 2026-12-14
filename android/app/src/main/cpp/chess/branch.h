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
  float quality = xq_locate_scratch(rgb, w, h, corners, workspace);
  if (quality < .43f)
    return CHESS_NO_GRID;
  int n = xq_centers_scratch(rgb, w, h, corners, pieces, rectified, workspace);
  return n > 0 ? n : CHESS_NO_PIECES;
}
