#pragma once
/* 90 entries, row-major in screen orientation. cx,cy are source pixels.
   x,y,radius are in rectified pixels (64px margin and grid spacing).
   score is geometric support, not a calibrated probability. */
typedef struct {
  float cx, cy, x, y, radius, score;
  int row, col, occupied;
} XqPiece;
