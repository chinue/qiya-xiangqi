#pragma once
#include "model.h"
#include "piece.h"

typedef void XQKernel(const XQLayer *, const uint8_t *, const int8_t *,
                      const int32_t *, int, int, const uint8_t *, uint8_t *);
typedef int BoardFn(const uint8_t *rgb, int w, int h, float *corners,
                    XqPiece *pieces, uint8_t *rectified, void *workspace);
typedef struct {
  BoardFn *board;
  XQKernel *conv;
  int mask, block;
} Backend;
#define CHESS_CAT2(x, y) x##y
#define CHESS_CAT(x, y) CHESS_CAT2(x, y)
#define FN(x) CHESS_CAT(x, CHESS_SUFFIX)
#define DECLARE_BRANCH(suffix)                                                 \
  BoardFn CHESS_CAT(chess_run_, suffix);                                       \
  XQKernel CHESS_CAT(chess_conv_, suffix)
DECLARE_BRANCH(sse4);
DECLARE_BRANCH(avx2);
DECLARE_BRANCH(avxvnni);
DECLARE_BRANCH(vnni);
DECLARE_BRANCH(neon);
DECLARE_BRANCH(dotp);
DECLARE_BRANCH(i8mm);
