#define CHESS_BUILD_DLL
#include "chess.h"
#include "grid_layout.h"
#include "internal.h"

#if defined(CHESS_SCALAR_ONLY) && defined(CHESS_FIXED_ISA)
#error "Choose scalar or a single SIMD backend, not both"
#endif
#if !defined(CHESS_FIXED_MODEL) || CHESS_FIXED_MODEL == CHESS_DUAL ||          \
    CHESS_FIXED_MODEL == CHESS_DUAL_FALLBACK
#define CHESS_HAS_DUAL
#include "weights/dual.h"
#endif
#if !defined(CHESS_FIXED_MODEL) || CHESS_FIXED_MODEL == CHESS_ALIGN32 ||       \
    CHESS_FIXED_MODEL == CHESS_DUAL_FALLBACK
#include "weights/align32.h"
#endif
#if !defined(CHESS_FIXED_MODEL) || CHESS_FIXED_MODEL == CHESS_WIDE64
#define CHESS_HAS_WIDE64
#include "weights/wide64.h"
#endif

#ifndef CHESS_FIXED_ISA
#define CHESS_SUFFIX c
#include "branch.h"
#endif
#define CORRECT_SCOPE static
#include "assignment.h"
#include "correct_impl.h"
typedef struct XQ8 XQ8;
#define NET_SCOPE static
#define scalar chess_conv_c
#include "net_impl.h"
#undef scalar

// The host cpu.h can be selected without changing a line in the module.
#if !defined(CHESS_SCALAR_ONLY)
#ifdef CHESS_CPU_HEADER
#include CHESS_CPU_HEADER
#else
#include "cpu.h"
#endif
#endif

typedef struct {
  Backend backend;
  int views, uncertain, disputed, right_edge;
  XQ8 primary, *fallback, *recovery, *angles;
  uint8_t board[PW * PH * 3], crops[90 * 48 * 48 * 3];
  void *workspace;
  size_t capacity;
} Chess;
static int select_backend(Backend *b, int allowed) {
#ifndef CHESS_FIXED_ISA
  *b = (Backend){chess_run_c, chess_conv_c, CHESS_C, 4};
  if (allowed == CHESS_C)
    return 1;
#endif
#ifndef CHESS_SCALAR_ONLY
  const int features = GetCpuMask();
#define TRY(name, bit, required, pack)                                         \
  if ((allowed & (bit)) && (features & (required)) == (required)) {            \
    *b = (Backend){chess_run_##name, chess_conv_##name, bit, pack};            \
    return 1;                                                                  \
  }
#if defined(__aarch64__)
#define PICK_i8mm TRY(i8mm, CPU_MASK_NeonI8MM, CPU_MASK_NeonI8MM, 8)
#define PICK_dotp TRY(dotp, CPU_MASK_DOTPROD, CPU_MASK_DOTPROD, 4)
#define PICK_neon TRY(neon, CPU_MASK_NEON, CPU_MASK_NEON, 4)
#define PICK_ALL PICK_i8mm PICK_dotp PICK_neon
#elif defined(__x86_64__) || defined(_M_X64)
#define PICK_vnni                                                              \
  TRY(vnni, CPU_MASK_AVX512_VNNI,                                              \
      CPU_MASK_AVX512F | CPU_MASK_AVX512BW | CPU_MASK_AVX512_VNNI, 4)
#define PICK_avxvnni                                                           \
  TRY(avxvnni, CPU_MASK_AVX_VNNI, CPU_MASK_AVX2 | CPU_MASK_AVX_VNNI, 4)
#define PICK_avx2 TRY(avx2, CPU_MASK_AVX2, CPU_MASK_AVX2, 4)
#define PICK_sse4 TRY(sse4, CPU_MASK_SSE41, CPU_MASK_SSSE3 | CPU_MASK_SSE41, 4)
#define PICK_ALL PICK_vnni PICK_avxvnni PICK_avx2 PICK_sse4
#else
#define PICK_ALL (void)features;
#endif
#ifdef CHESS_FIXED_ISA
  CHESS_CAT(PICK_, CHESS_FIXED_ISA)
  return 0; // No scalar fallback is linked into a single-ISA build.
#else
  PICK_ALL
#endif
#undef TRY
#endif
#ifndef CHESS_FIXED_ISA
  return allowed == CHESS_AUTO;
#endif
}

static const XQModel *primary_model(int model) {
#ifdef CHESS_FIXED_MODEL
  if (model != CHESS_FIXED_MODEL)
    return NULL;
#endif
  switch (model) {
#ifdef CHESS_HAS_DUAL
  case CHESS_DUAL_FALLBACK:
  case CHESS_DUAL:
    return &xq_dual;
#endif
#ifdef CHESS_HAS_WIDE64
  case CHESS_WIDE64:
    return &xq_wide64;
#endif
#if !defined(CHESS_FIXED_MODEL) || CHESS_FIXED_MODEL == CHESS_ALIGN32
  case CHESS_ALIGN32:
    return &xq_align32;
#endif
  default:
    return NULL;
  }
}

static int init_net(XQ8 *net, const XQModel *model, Backend backend) {
  net->conv = backend.conv;
  net->model = model;
  return pack_weights(net, backend.block);
}
void *chess_create(int cpu_mask, int model, int rotations, int *selected) {
  const XQModel *primary = primary_model(model);
  Backend backend;
  if (cpu_mask < CHESS_AUTO || !primary || (rotations != 1 && rotations != 4) ||
      !select_backend(&backend, cpu_mask))
    return NULL;
  Chess *ctx = calloc(1, sizeof(*ctx));
  if (!ctx)
    return NULL;
  ctx->backend = backend;
  ctx->views = rotations;
  if (!init_net(&ctx->primary, primary, backend))
    goto fail;
#if !defined(CHESS_FIXED_MODEL) || CHESS_FIXED_MODEL == CHESS_DUAL_FALLBACK
  if (model == CHESS_DUAL_FALLBACK) {
    ctx->fallback = calloc(1, sizeof(XQ8));
    if (!ctx->fallback || !init_net(ctx->fallback, &xq_align32, backend))
      goto fail;
  }
#endif
  if (selected)
    *selected = backend.mask;
  return ctx;
fail:
  chess_free(ctx);
  return NULL;
}
void chess_free(void *handle) {
  Chess *ctx = handle;
  if (ctx) {
    free(ctx->workspace);
    free(ctx->angles);
    free(ctx->recovery);
    free(ctx->fallback);
    free(ctx);
  }
}

// Separable antialiased bilinear resize, matching the training crop convention.
// The detector returns integral centers and radii 15..33, so at most four taps.
enum { SIDE = 48, MAX_CROP = 80, Q = 22 };
typedef struct {
  int first, n, w[4];
} Filter;
static void filters(Filter table[SIDE], int size) {
  double scale = (double)size / SIDE, support = scale > 1 ? scale : 1;
  for (int i = 0; i < SIDE; i++) {
    double mid = (i + .5) * scale;
    int lo = (int)(mid - support + .5), hi = (int)(mid + support + .5);
    if (lo < 0)
      lo = 0;
    if (hi > size)
      hi = size;
    double sum = 0, tmp[4];
    Filter *f = table + i;
    f->first = lo;
    f->n = hi - lo;
    for (int j = 0; j < f->n; j++) {
      double weight = 1 - fabs((lo + j + .5 - mid) / support);
      tmp[j] = weight > 0 ? weight : 0;
      sum += tmp[j];
    }
    for (int j = 0; j < f->n; j++)
      f->w[j] = (int)(tmp[j] * (1 << Q) / sum + .5);
  }
}
static uint8_t filter_byte(const uint8_t *p, int step, const Filter *f) {
  int value = 1 << (Q - 1);
  for (int j = 0; j < f->n; j++)
    value += f->w[j] * p[(f->first + j) * step];
  return (uint8_t)(value >> Q);
}
static void crop_piece(const uint8_t *board, const XqPiece *piece,
                       uint8_t *dst) {
  int radius = (int)(1.19 * piece->radius + .5), size = 2 * radius;
  int x0 = (int)piece->x - radius, y0 = (int)piece->y - radius;
  Filter f[SIDE];
  uint8_t tmp[MAX_CROP][SIDE * 3];
  filters(f, size);
  for (int y = 0; y < size; y++) {
    uint8_t line[MAX_CROP * 3] = {0};
    int start = x0 < 0 ? 0 : x0, end = x0 + size > PW ? PW : x0 + size;
    if ((unsigned)(y0 + y) < PH && end > start)
      memcpy(line + 3 * (start - x0), board + 3 * ((y0 + y) * PW + start),
             3 * (end - start));
    for (int x = 0; x < SIDE; x++)
      for (int k = 0; k < 3; k++)
        tmp[y][3 * x + k] = filter_byte(line + k, 3, &f[x]);
  }
  for (int y = 0; y < SIDE; y++)
    for (int j = 0; j < SIDE * 3; j++)
      *dst++ = filter_byte((const uint8_t *)tmp + j, SIDE * 3, &f[y]);
}

#ifndef CHESS_NO_REVIEW
#include "angles.h"
#include "board_review.h"
#include "presence.h"
#include "printed.h"
#include "projection.h"
#include "recovery.h"
#include "review.h"
#endif
static int classify(Chess *ctx, XQ8 *net, int n, const uint8_t *cells,
                    uint8_t *labels, XqPiece *points, const float quad[8]) {
  uint8_t reasons[90];
  float scores[90 * 15];
  if (xq8_predict(net, ctx->crops, n, ctx->views, scores))
    return CHESS_INVALID;
#ifndef CHESS_NO_REVIEW
  if (ctx->fallback && ctx->views == 4)
    for (int i = 0; i < n; i++) {
      const XqPiece *p = points + cells[i];
      // The extra outer-file proposals are only for the two-scale check
      // below. Do not let them influence the ordinary grid retry policy.
      if (p->score < .37f) {
        memset(scores + 15 * i, 0, 15 * sizeof(float));
        scores[15 * i + 14] = 1;
        continue;
      }
      float peak = 0;
      for (int k = 0; k < 15; k++)
        peak = fmaxf(peak, scores[15 * i + k]);
      // Calibration can make an incomplete set look confident. Large offsets
      // or a near-threshold piece merit an independent grid sample as well.
      if ((p->occupied &&
           (peak < .75f || p->score < .50f ||
            fabsf(p->y - (p->row + 1) * PITCH) > .34f * PITCH)) ||
          (!p->occupied && peak > .45f && scores[15 * i + 14] < .1f))
        ctx->uncertain = 1;
      if (net == &ctx->primary) {
        angle_vote(ctx, ctx->crops + i * 6912, p, scores + 15 * i);
        // On a disputed weak circle, nearby grid samples can repeat the same
        // partial crop. Space the retry phases farther apart.
        if (review_crop(ctx->crops + i * 6912, p, scores + 15 * i)) {
          ctx->disputed = ctx->uncertain = 1;
        }
      } else if (!p->occupied) {
        memset(scores + 15 * i, 0, 15 * sizeof(float));
        scores[15 * i + 14] = 1;
      }
    }
#else
  (void)points;
  (void)quad;
#endif
  if (xq_correct(n, cells, ctx->crops, scores, 3, labels, reasons))
    return CHESS_INVALID;
#ifndef CHESS_NO_REVIEW
  if (ctx->fallback && ctx->views == 4 && net == &ctx->primary) {
    review_ink(ctx, n, scores, labels, reasons);
    review_board(ctx, n, cells, points, scores, labels);
    Point corners[4];
    Project proj;
    for (int k = 0; k < 4; k++)
      corners[k] = (Point){quad[k * 2], quad[k * 2 + 1]};
    if (project(corners, &proj))
      check_presence(ctx, n, cells, points, &proj, labels);
    if (valid_layout(n, cells, labels))
      review_pairs(ctx, n, cells, points, scores, labels);
  }
#endif
  int red = 0, black = 0;
  for (int i = 0; i < n; i++) {
    red += labels[i] == 10;
    black += labels[i] == 3;
  }
#ifndef CHESS_NO_REVIEW
  if ((red != 1 || black != 1) && ctx->fallback && net == ctx->fallback &&
      ctx->views == 4) {
    printed_board(ctx, n, cells, points, labels);
    red = black = 0;
    for (int j = 0; j < n; j++) {
      red += labels[j] == 10;
      black += labels[j] == 3;
    }
  }
#endif
  return (red == 1 && black == 1) ? 0 : CHESS_KINGS;
}
// In an oblique photo the visible faces of raised pieces can be displaced
// from the grid. Use legal placements to estimate this offset in warped pixels.
static void refine_rows(int n, const XqPiece *points, const uint8_t *labels,
                        uint8_t *cells) {
  int black = -1, red = -1;
  uint8_t taken[90] = {0};
  for (int j = 0; j < n; ++j) {
    if (labels[j] == 14)
      continue;
    taken[cells[j]] = 1;
    if (labels[j] == 3)
      black = cells[j];
    if (labels[j] == 10)
      red = cells[j];
  }
  int flipped = black > red;
  if (black < 0 || red < 0 || !legal(3, black, flipped) ||
      !legal(10, red, flipped))
    return;

  float offsets[90];
  int anchors = 0, invalid = 0;
  for (int j = 0; j < n; ++j) {
    int cell = cells[j];
    if (labels[j] == 14)
      continue;
    if (legal(labels[j], cell, flipped))
      offsets[anchors++] = points[cell].y - (cell / 9 + 1) * PITCH;
    else
      ++invalid;
  }
  if (!invalid || anchors < 3)
    return;

  float bias = median(offsets, anchors);
  for (int j = 0; j < n; ++j) {
    int cell = cells[j];
    if (labels[j] == 14 || legal(labels[j], cell, flipped))
      continue;
    float dy = points[cell].y - (cell / 9 + 1) * PITCH - bias;
    // Require a clear margin past the half-cell boundary. Never displace
    // another recognized piece or change the measured source coordinates.
    if (fabsf(dy) < .60f * PITCH)
      continue;
    int target = cell + (dy > 0 ? 9 : -9);
    if ((unsigned)target < 90 && !taken[target] &&
        legal(labels[j], target, flipped)) {
      cells[j] = (uint8_t)target;
      taken[target] = 1;
    }
  }
}

static void encode_fen(const char board[90], int rotate, int red, char *fen) {
  for (int y = 0; y < 10; y++) {
    int blanks = 0;
    if (y)
      *fen++ = '/';
    for (int x = 0; x < 9; x++) {
      int i = y * 9 + x;
      char piece = board[rotate ? 89 - i : i];
      if (!piece) {
        blanks++;
        continue;
      }
      if (blanks)
        *fen++ = (char)('0' + blanks);
      blanks = 0;
      *fen++ = piece;
    }
    if (blanks)
      *fen++ = (char)('0' + blanks);
  }
  memcpy(fen, red ? " w - - 0 1" : " b - - 0 1", sizeof(" w - - 0 1"));
}

static int run_once(void *handle, const unsigned char *rgb, int w, int h,
                    int stride, int red, char *fen, int cap, float *corners,
                    float *centers, int allow_recovery) {
#ifdef CHESS_NO_REVIEW
  (void)allow_recovery;
#endif
  if (fen && cap > 0)
    fen[0] = 0;
  if (!handle || !rgb || !fen || cap < CHESS_FEN_CAP || !valid(w, h) ||
      h * 10 <= w || h >= 8 * w || (red != 0 && red != 1))
    return CHESS_INVALID;
  if (!stride)
    stride = w * 3;
  if (stride < 3 * w || (size_t)stride > SIZE_MAX / (size_t)h)
    return CHESS_INVALID;
  Chess *ctx = handle;
  ctx->uncertain = ctx->disputed = ctx->right_edge = 0;
  size_t grid_bytes = 4u * W * (int)(h / (w / (float)W) + .5f);
  size_t edge_bytes = PW * PH * sizeof(Gradient);
  size_t scratch = grid_bytes > edge_bytes ? grid_bytes : edge_bytes;
  size_t copy = stride == 3 * w ? 0 : (size_t)w * h * 3;
  if (copy > SIZE_MAX - scratch)
    return CHESS_INVALID;
  if (ctx->capacity < scratch + copy) {
    void *buf = realloc(ctx->workspace, scratch + copy);
    if (!buf)
      return CHESS_MEMORY;
    ctx->workspace = buf;
    ctx->capacity = scratch + copy;
  }
  if (copy) {
    uint8_t *tight = (uint8_t *)ctx->workspace + scratch;
    for (int y = 0; y < h; y++)
      memcpy(tight + (size_t)y * w * 3, rgb + (size_t)y * stride, w * 3);
    rgb = tight;
  }
  XqPiece points[90];
  float quad[8] = {0};
  uint8_t cells[90], labels[90];
  if (centers)
    for (int i = 0; i < 180; i++)
      centers[i] = -1;
  int rc =
      ctx->backend.board(rgb, w, h, quad, points, ctx->board, ctx->workspace);
  if (corners)
    memcpy(corners, quad, sizeof(quad));
  if (rc < 0)
    return rc;
  int n = 0;
  for (int i = 0; i < 90; i++)
    if (points[i].occupied
#ifndef CHESS_NO_REVIEW
        || (ctx->fallback && ctx->views == 4 &&
            points[i].score >= (i % 9 == 0 || i % 9 == 8
                                    ? .35f
                                    : (i < 18 || i >= 72 ? .32f : .37f)))
#endif
    ) {
      cells[n] = (uint8_t)i;
      crop_piece(ctx->board, &points[i], ctx->crops + n * SIDE * SIDE * 3);
      n++;
    }
  rc = classify(ctx, &ctx->primary, n, cells, labels, points, quad);
  if (rc == CHESS_KINGS && ctx->fallback) {
    ctx->uncertain = 1;
    rc = classify(ctx, ctx->fallback, n, cells, labels, points, quad);
  }
  if (rc && rc != CHESS_KINGS)
    return rc;
#ifndef CHESS_NO_REVIEW
  // A weak recovery must not use the same physical circle twice.
  if (ctx->fallback && ctx->views == 4)
    for (int i = 0; i < n; i++) {
      const XqPiece *a = points + cells[i];
      if (a->occupied || labels[i] == 14 || labels[i] == 3 || labels[i] == 10)
        continue;
      for (int j = 0; j < n; j++) {
        const XqPiece *b = points + cells[j];
        if (!b->occupied || labels[j] == 14)
          continue;
        float dx = a->x - b->x, dy = a->y - b->y,
              limit = .72f * (a->radius + b->radius);
        if (dx * dx + dy * dy < limit * limit) {
          labels[i] = 14;
          ctx->uncertain = 1;
          break;
        }
      }
    }
#endif
  uint8_t original[90];
  memcpy(original, cells, n);
  if (!rc)
    refine_rows(n, points, labels, cells);
#ifndef CHESS_NO_REVIEW
  // Do not let a speculative repair on a margin retry replace a valid first
  // pass.
  if (rc || !valid_layout(n, cells, labels)) {
    ctx->uncertain = 2;
    memcpy(cells, original, n);
    if (!allow_recovery || !recover_layout(ctx, n, cells, points, labels))
      return CHESS_KINGS;
  }
#endif
  if (!valid_layout(n, cells, labels))
    return CHESS_KINGS;
  char board[90] = {0};
  int count = 0, black = 0, king = 0;
  for (int j = 0; j < n; j++)
    if (labels[j] < 14) {
      int pos = cells[j];
      // Both retries trim the right edge, so they share a blind spot for
      // clipped pieces on the last file.
      if (pos % 9 == 8 && w - points[original[j]].cx < .06f * w)
        ctx->right_edge = 1;
      board[pos] = "nbakrcpRNAKBCP"[labels[j]];
      if (board[pos] == 'k')
        black = pos;
      if (board[pos] == 'K')
        king = pos;
      if (centers) {
        centers[pos * 2] = points[original[j]].cx;
        centers[pos * 2 + 1] = points[original[j]].cy;
      }
      count++;
    }
  encode_fen(board, king / 9 < black / 9, red, fen);
  return count;
}

#ifndef CHESS_NO_REVIEW
typedef struct {
  int count, risk;
  char fen[CHESS_FEN_CAP];
  float corners[8], centers[180];
} Trial;
#endif

int chess_run(void *handle, const unsigned char *rgb, int w, int h, int stride,
              int red, char *fen, int cap, float *corners, float *centers) {
  Chess *ctx = handle;
  int n = run_once(ctx, rgb, w, h, stride, red, fen, cap, corners, centers, 1);
#ifndef CHESS_NO_REVIEW
  if (n == CHESS_INVALID || n == CHESS_MEMORY || !ctx->fallback ||
      ctx->views != 4 || w < 120 || h >= 8 * (w - 6) ||
      (n > 0 && !ctx->uncertain && n > 6))
    return n;

  // Perturb only the right margin. The normalized grid is sampled at
  // different phases, but every returned coordinate stays in source pixels.
  Trial t[2];
  int risk = ctx->uncertain;
  int min_count = ctx->right_edge ? n : n - 2;
  int shift = ctx->disputed && w >= 320 && h < 8 * (w - 12) ? w / 64 : 0;
  if (shift > 9)
    shift = 9;
  if (!stride)
    stride = 3 * w;
  for (int j = 0; j < 2; j++) {
    int cut = shift ? shift + 3 * j : (j ? 5 : 2);
    t[j].count = run_once(ctx, rgb, w - cut, h, stride, red, t[j].fen,
                          CHESS_FEN_CAP, t[j].corners, t[j].centers, n < 0);
    t[j].risk = ctx->uncertain;
    if (n > 6 && risk < 2 && t[j].count > 0 && !strcmp(t[j].fen, fen))
      return n;
  }
  // A failed retry casts no vote. Replace one missing view with a wider
  // phase shift (about 1 percent, bounded to avoid clipping edge pieces).
  if (t[0].count <= 0 || t[1].count <= 0) {
    int j = t[0].count <= 0 ? 0 : 1;
    int margin = (w + 50) / 100;
    if (margin > 12)
      margin = 12;
    if (margin == (shift ? shift : 2) || margin == (shift ? shift + 3 : 5))
      margin++;
    if (h < 8 * (w - margin)) {
      t[j].count = run_once(ctx, rgb, w - margin, h, stride, red, t[j].fen,
                            CHESS_FEN_CAP, t[j].corners, t[j].centers, n < 0);
      t[j].risk = ctx->uncertain;
    }
  }
  // A large photo can lock onto a shifted grid at every nearby phase.
  // Retry once at half resolution and restore source-space pixel centers.
  if (n < 0 && t[0].count < 0 && t[1].count < 0 && w >= 1000 && h >= 1000) {
    int sw = w / 2, sh = h / 2;
    size_t bytes = (size_t)sw * sh * 3;
    uint8_t *small = bytes <= 32000000 ? malloc(bytes) : NULL;
    if (small) {
      for (int y = 0; y < sh; y++) {
        const uint8_t *p = rgb + (size_t)y * 2 * stride;
        uint8_t *d = small + (size_t)y * sw * 3;
        for (int x = 0; x < sw; x++, p += 6)
          for (int k = 0; k < 3; k++)
            *d++ = (p[k] + p[k + 3] + p[(size_t)stride + k] +
                    p[(size_t)stride + k + 3] + 2) /
                   4;
      }
      Trial *s = &t[0];
      s->count = run_once(ctx, small, sw, sh, 0, red, s->fen, CHESS_FEN_CAP,
                          s->corners, s->centers, 0);
      free(small);
      if (s->count > 0) {
        if (ctx->uncertain == 2)
          s->count = CHESS_KINGS;
        for (int i = 0; i < 8; i++)
          s->corners[i] = 2 * s->corners[i] + .5f;
        for (int i = 0; i < 180; i++)
          if (s->centers[i] != -1)
            s->centers[i] = 2 * s->centers[i] + .5f;
        s->risk = ctx->uncertain;
      }
    }
  }
  int pick = -1;
  // Consensus must not override a legal board with an impossible position
  // or discard a whole rank of pieces when the grid slips by one row.
  if (t[0].count > 0 && !strcmp(t[0].fen, t[1].fen) &&
      (n <= 0 || risk == 2 || (t[0].risk < 2 && t[0].count >= min_count)))
    pick = 0;
  else
    for (int j = 0; j < 2; j++) {
      if (t[j].count <= 0)
        continue;
      if (n <= 0 || (risk == 2 && t[j].risk < 2) ||
          (risk == 1 && !t[j].risk && t[j].count == n + 1 &&
           t[1 - j].count <= 0) ||
          (t[j].risk < 2 && t[j].count >= n + 3)) {
        pick = j;
        risk = t[j].risk;
        n = t[j].count;
      }
    }
  if (pick >= 0) {
    Trial *best = &t[pick];
    memcpy(fen, best->fen, strlen(best->fen) + 1);
    if (corners)
      memcpy(corners, best->corners, sizeof(best->corners));
    if (centers)
      memcpy(centers, best->centers, sizeof(best->centers));
    return best->count;
  }
#endif
  return n;
}
