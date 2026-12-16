#ifdef NDEBUG
#error Tests require assertions
#endif
#include <assert.h>
#include "chess.h"
#define CORRECT_SCOPE static inline
#include "assignment.h"

static void test_pawns(void) {
  for (int flipped = 0; flipped <= 1; ++flipped)
    for (int red = 0; red <= 1; ++red)
      for (int file = 0; file < 9; file += 2) {
        int pawn = red ? 13 : 6, step = red ? -9 : 9;
        uint8_t cells[] = {3, 85, (red ? 54 : 27) + file, (red ? 45 : 36) + file};
        uint8_t labels[] = {3, 10, pawn, pawn}, out[4];
        float scores[4][15] = {0};
        for (int i = 0; i < 4; i++) {
          if (flipped)
            cells[i] = 89 - cells[i];
          scores[i][labels[i]] = 1;
        }
        assert(!valid_layout(4, cells, labels));
        assert(!assign_layout(4, cells, scores, out) || valid_layout(4, cells, out));
        int home = cells[3];
        cells[3] += cells[3] % 9 ? -2 : 2;
        assert(valid_layout(4, cells, labels));
        cells[3] = home + (flipped ? -step : step);
        assert(valid_layout(4, cells, labels));
        labels[3] = red ? 6 : 13;
        assert(valid_layout(4, cells, labels));
      }
}

// Instantiate the production branch with deterministic geometry and counters.
#define GRID_SCOPE static inline
#include "grid_impl.h"
#undef GRID_SCOPE
#define CHESS_SUFFIX test
static int grids[2], centers[2], hits[2], warps;
static float fit;

static float chess_grid_test(const uint8_t *rgb, int w, int h, float *q,
                             uint8_t *work, int wide) {
  assert(++grids[wide] == 1);
  float width = wide ? 120 : 60;
  float quad[] = {0, 0, width, 0, width, 100, 0, 100};
  memcpy(q, quad, sizeof(quad));
  return wide ? fit : .55f;
}

static int chess_centers_test(const uint8_t *rgb, int w, int h, const float *q,
                              XqPiece *pieces, uint8_t *pixels, Gradient *work) {
  int wide = q[2] == 120;
  assert(++centers[wide] == 1);
  memset(pieces, 0, 90 * sizeof(*pieces));
  pieces[0].x = pixels[0] = q[2];
  return hits[wide];
}

static int chess_warp_test(const uint8_t *rgb, int w, int h, const float *q,
                           uint8_t *pixels, int pw, int ph, float step, float left,
                           float top, int fill) {
  assert(pw == PW && ph == PH && step == PITCH && left == PITCH &&
         top == PITCH && fill == -1);
  ++warps;
  pixels[0] = q[2];
  return 1;
}
#include "branch.h"

static void test_grid(float score, int narrow, int wide, int expected, int width) {
  fit = score;
  hits[0] = narrow;
  hits[1] = wide;
  grids[0] = grids[1] = centers[0] = centers[1] = warps = 0;
  float q[8];
  XqPiece pieces[90];
  uint8_t pixel_value;
  int n = chess_run_test(NULL, 0, 0, q, pieces, &pixel_value, NULL);
  assert(n == expected && grids[0] == 1 && grids[1] == 1);
  assert(warps == (width == 120 && wide < 3 && score > .60f));
  if (n > 0)
    assert(q[2] == width && pieces[0].x == width && pixel_value == width);
}

int main(void) {
  test_pawns();
  test_grid(.8f, 4, 3, 3, 120);
  test_grid(.8f, 0, 1, 1, 120);
  test_grid(.8f, 3, 2, 3, 60);
  test_grid(.8f, 0, 0, CHESS_NO_PIECES, 0);
  test_grid(.6f, 0, 2, 2, 120);
  test_grid(.5f, 0, 3, CHESS_NO_PIECES, 0);
  return 0;
}
