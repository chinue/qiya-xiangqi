#pragma once
#include "piece.h"
#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "grid_layout.h"
enum { MAX_LINES = 24 };
typedef struct {
  float slope, b;
  int length;
} Line;
typedef struct {
  float a, b, c, d, e, f, g, h;
} Project;
typedef struct {
  float x, y;
} Point;

static float clamp(float v, float hi) { return v < 0 ? 0 : v > hi ? hi : v; }
static void pixel(const uint8_t *src, int w, float x, float y, uint8_t *out) {
  int u = (int)x, v = (int)y;
  const uint8_t *p = src + 3 * ((size_t)v * w + u);
  float fx = x - u, fy = y - v;
  for (int k = 0; k < 3; k++, p++) {
    float a = p[0] + fx * (p[3] - p[0]),
          b = p[w * 3] + fx * (p[w * 3 + 3] - p[w * 3]);
    out[k] = (uint8_t)(a + fy * (b - a) + 0.5f);
  }
}

// Unit square to quadrilateral, with the input coordinates scaled to 8 x 9.
static int project(const Point q[4], Project *p) {
  float a = q[1].x - q[2].x, b = q[3].x - q[2].x, c = q[1].y - q[2].y,
        d = q[3].y - q[2].y;
  float x = q[0].x - q[3].x - a, y = q[0].y - q[3].y - c;
  float det = a * d - b * c;
  if (fabsf(det) < 1e-5f)
    return 0;
  float g = (d * x - b * y) / det, h = (a * y - c * x) / det;
  if (!(g > -.99f && h > -.99f && g + h > -.99f))
    return 0;
  *p = (Project){((1 + g) * q[1].x - q[0].x) / 8,
                 ((1 + h) * q[3].x - q[0].x) / 9,
                 q[0].x,
                 ((1 + g) * q[1].y - q[0].y) / 8,
                 ((1 + h) * q[3].y - q[0].y) / 9,
                 q[0].y,
                 g / 8,
                 h / 9};
  return 1;
}
static inline Point apply(const Project *p, float x, float y) {
  float denom = p->g * x + p->h * y + 1;
  if (fabsf(denom) < 1e-7f)
    return (Point){NAN, NAN};
  float z = 1.f / denom;
  return (Point){(p->a * x + p->b * y + p->c) * z,
                 (p->d * x + p->e * y + p->f) * z};
}
GRID_SCOPE int xq_warp(const uint8_t *src, int w, int h, const float corners[8],
                       uint8_t *dst, int dw, int dh, float step, float left,
                       float top, int border) {
  if (!src || !dst || !corners || !valid(w, h) || !valid(dw, dh) || !(step > 0))
    return 0;
  Point q[4];
  Project p;
  for (int i = 0; i < 4; i++)
    q[i] = (Point){corners[2 * i], corners[2 * i + 1]};
  if (!project(q, &p))
    return 0;
  float xmax = nextafterf(w - 1.f, 0), ymax = nextafterf(h - 1.f, 0);
  for (int y = 0; y < dh; y++)
    for (int x = 0; x < dw; x++, dst += 3) {
      Point t = apply(&p, (x - left) / step, (y - top) / step);
      if (!isfinite(t.x) || !isfinite(t.y) ||
          (border >= 0 && (t.x < 0 || t.x > w - 1 || t.y < 0 || t.y > h - 1))) {
        memset(dst, border < 0 ? 0 : border, 3);
        continue;
      }
      pixel(src, w, clamp(t.x, xmax), clamp(t.y, ymax), dst);
    }
  return 1;
}
// Keep the longest representative of each cluster of nearly coincident lines.
static void insert(Line *list, int *count, Line l, float mid) {
  int n = *count;
  if (n == MAX_LINES && list[n - 1].length >= l.length)
    return;
  int i = 0;
  for (; i < n; i++) {
    float ds = l.slope - list[i].slope;
    if (fabsf(ds) < .04f && fabsf(l.b - list[i].b + mid * ds) < 6) {
      if (list[i].length >= l.length)
        return;
      break;
    }
  }
  if (i == n) {
    if (n < MAX_LINES)
      (*count)++;
    else
      i--;
  }
  while (i > 0 && list[i - 1].length < l.length) {
    list[i] = list[i - 1];
    i--;
  }
  list[i] = l;
}
// Trace local gradient peaks of a consistent polarity, fitting y = slope*x+b.
// Swapping axes allows the same routine to handle vertical segments.
#ifdef CHESS_LANES
#include "trace_simd.h"
#endif
static int trace(const uint8_t *gray, int height, int vertical, int8_t *edge,
                 uint8_t *map, Line *list) {
  int w = vertical ? height : W, h = vertical ? W : height;
  int dx = vertical ? W : 1, dy = vertical ? 1 : W, n = 0;
  memset(edge, 0, w * h);
#ifdef CHESS_LANES
  gradient_peaks(gray, edge, W, height, dx, dy);
#else
  for (int j = 2; j < height - 2; j++)
    for (int i = 2; i < W - 2; i++) {
      int pos = j * W + i;
      const uint8_t *p = gray + pos;
      int g = p[dy] - p[-dy];
      if (abs(g) < 7 || abs(p[dx] - p[-dx]) > abs(g) + 3)
        continue;
      if (abs(g) < abs(p[2 * dy] - p[0]) || abs(g) <= abs(p[0] - p[-2 * dy]))
        continue;
      edge[pos] = g > 0 ? 1 : -1;
    }
#endif
  static const uint8_t weight[] = {255, 250, 210, 156, 110, 78,
                                   54,  36,  25,  16,  10};
  for (int x = 2; x < w - 12; x++)
    for (int y = 2; y < h - 2; y++) {
      int start = x * dx + y * dy;
      int sign = edge[start];
      if (!sign)
        continue;
      edge[start] = 0;
      float slope = 0, b = y;
      double sx = 0, sy = y, sxx = 0, sxy = 0;
      int hits = 1, last = 0;
      for (int t = 1; x + t < w - 2 && t - last <= 4; t++) {
        float predicted = b + slope * t;
        int center = (int)(predicted + .5f);
        if (center < 2 || center >= h - 2)
          break;
        int z = center;
        if (edge[(x + t) * dx + z * dy] != sign) {
          int dir = predicted > center ? 1 : -1;
          if (edge[(x + t) * dx + (z + dir) * dy] == sign)
            z += dir;
          else if (edge[(x + t) * dx + (z - dir) * dy] == sign)
            z -= dir;
          else
            continue;
        }
        if (t > 3 && fabsf(z - predicted) > 1.35f)
          continue;
        if (abs(z - y) > t * .65f + 1)
          break;
        edge[(x + t) * dx + z * dy] = 0;
        last = t;
        hits++;
        sx += t;
        sy += z;
        sxx += t * t;
        sxy += t * z;
        slope = (float)((hits * sxy - sx * sy) / (hits * sxx - sx * sx));
        b = (float)((sy - slope * sx) / hits);
      }
      if (last < 14 || hits < last * .65f || fabsf(slope) > .65f)
        continue;
      insert(list, &n, (Line){slope, b - slope * x, last}, x + .5f * last);
      for (int t = 0; t <= last; t++) {
        int z = (int)(b + slope * t + .5f);
        for (int k = -10; k <= 10; k++)
          if ((unsigned)(z + k) < (unsigned)h) {
            uint8_t *m = map + (x + t) * dx + (z + k) * dy;
            if (*m < weight[abs(k)])
              *m = weight[abs(k)];
          }
      }
    }
  return n;
}
static Point cross(Line a, Line b) {
  float x = (b.b + b.slope * a.b) / (1 - a.slope * b.slope);
  return (Point){x, a.slope * x + a.b};
}
static inline int sample(const uint8_t *map, int height, Point p) {
  if (!(p.x >= 0 && p.y >= 0 && p.x < W && p.y < height))
    return 0;
  int x = (int)(p.x + .5f), y = (int)(p.y + .5f);
  return ((unsigned)x < W && (unsigned)y < (unsigned)height) ? map[y * W + x]
                                                             : 0;
}
// Reject only when even a perfect score at every unsampled point cannot
// beat the current cutoff. Integer sums make this reordering lossless.
#if defined(__aarch64__) && defined(CHESS_LANES)
#include <arm_neon.h>
static inline int sample4(const Project *p, const uint8_t *map, int h,
                          float32x4_t x, float y) {
  float32x4_t den = x * p->g + p->h * y + 1.f;
  float32x4_t inv = vdupq_n_f32(1.f) / den;
  float32x4_t u = (x * p->a + p->b * y + p->c) * inv;
  float32x4_t v = (x * p->d + p->e * y + p->f) * inv;
  uint32x4_t a = vcvtq_u32_f32(u + .5f), b = vcvtq_u32_f32(v + .5f);
  uint32x4_t inside = (u >= 0.f) & (v >= 0.f) & (a < (unsigned)W) &
                      (b < (unsigned)h) & (vabsq_f32(den) >= 1.e-7f);
  uint32x4_t ix = (a + b * (unsigned)W) & inside;
  // Entry 0 is never painted by trace (segments start at x/y >= 2).
  return map[ix[0]] + map[ix[1]] + map[ix[2]] + map[ix[3]];
}
#endif
static inline int row8(const Project *p, const uint8_t *map, int h, float x,
                       float y) {
#if defined(__aarch64__) && defined(CHESS_LANES)
  float32x4_t a = (float32x4_t){0, 1, 2, 3} + x;
  return sample4(p, map, h, a, y) + sample4(p, map, h, a + 4.f, y);
#else
  int sum = 0;
  for (int i = 0; i < 8; i++)
    sum += sample(map, h, apply(p, i + x, y));
  return sum;
#endif
}
static int score(const Point q[4], const uint8_t *map, int h, int cutoff) {
  Project p;
  if (!project(q, &p))
    return 0;
  const uint8_t *v = map + W * h;
  int sum = 0;
  // Test the interior first: border samples already lie on candidate lines.
  for (int j = 0; j < 8; j++) {
    int y = j + (j >= 4);
    sum += row8(&p, map, h, .5f, j + 1);
    sum += row8(&p, v, h, 0, y + .5f) + sample(v, h, apply(&p, 8, y + .5f));
    if (sum + (152 - 17 * (j + 1)) * 255 <= cutoff)
      return 0;
  }
  sum += row8(&p, map, h, .5f, 0) + row8(&p, map, h, .5f, 9);
  if (sum <= cutoff)
    return 0;
  for (int x = 0; x < 9; x++) {
    sum -= 2 * sample(v, h, apply(&p, x, -.35f));
    sum -= 2 * sample(v, h, apply(&p, x, 9.35f));
  }
  for (int x = 1; x < 8; x++)
    sum -= 2 * sample(v, h, apply(&p, x, 4.5f));
  return sum;
}
typedef int (*GridScore)(const Point *, const uint8_t *, int, int);
static int refine(Point trial[4], int value, const uint8_t *map, int h,
                  GridScore evaluate, int passes) {
  for (float step = 8; step >= .5f; step *= .5f)
    for (int pass = 0; pass < passes; pass++)
      for (int i = 0; i < 8; i++)
        for (int dir = -1; dir <= 1; dir += 2) {
          float *v = i % 2 ? &trial[i / 2].y : &trial[i / 2].x;
          float old = *v;
          *v += step * dir;
          int s = evaluate(trial, map, h, value);
          if (s > value)
            value = s;
          else
            *v = old;
        }
  return value;
}
static void shortlist(int *ranks, Point (*pool)[4], int n, const Point q[4],
                      int value) {
  if (value <= ranks[n - 1])
    return;
  int idx = n - 1;
  while (idx > 0 && ranks[idx - 1] < value) {
    ranks[idx] = ranks[idx - 1];
    memcpy(pool[idx], pool[idx - 1], sizeof(pool[idx]));
    idx--;
  }
  ranks[idx] = value;
  memcpy(pool[idx], q, sizeof(pool[idx]));
}
static int search(Line *hs, int nh, Line *vs, int nv, const uint8_t *map, int h,
                  Point best[4]) {
  // Refine several hypotheses so small errors in a long edge cannot discard the
  // board.
  enum { KEEP = 12 };
  int high = 0, ranks[KEEP] = {0};
  Point pool[KEEP][4] = {0};
  for (int i = 0; i < nh; i++)
    for (int j = i + 1; j < nh; j++) {
      Line a = hs[i], b = hs[j];
      if (fabsf(a.slope - b.slope) > .22f)
        continue;
      float dy = b.b - a.b + 400 * (b.slope - a.slope);
      if (fabsf(dy) < 175 || fabsf(dy) > 1250)
        continue;
      if (dy < 0) {
        a = hs[j];
        b = hs[i];
      }
      for (int k = 0; k < nv; k++)
        for (int l = k + 1; l < nv; l++) {
          if (fabsf(vs[k].slope - vs[l].slope) > .67f)
            continue;
          Point tl = cross(a, vs[k]), tr = cross(a, vs[l]);
          int swap = tl.x > tr.x;
          if (swap) {
            Point tmp = tl;
            tl = tr;
            tr = tmp;
          }
          float top = tr.x - tl.x;
          if (tl.x < -60 || tr.x > 860 || tl.y < -40 || tr.y < -40 || top < 205)
            continue;
          Point bl = cross(b, vs[swap ? l : k]),
                br = cross(b, vs[swap ? k : l]);
          float bottom = br.x - bl.x;
          if (bl.x < -100 || br.x > 900 || bl.y > h + 40 || br.y > h + 40 ||
              bottom < top * .68f || bottom > top * 1.85f)
            continue;
          if (bl.y <= tl.y || br.y <= tr.y)
            continue;
          float ratio = (top + bottom) / (bl.y + br.y - tl.y - tr.y);
          if (ratio < .55f || ratio > 1.95f)
            continue;
          Point q[] = {tl, tr, br, bl};
          int s = score(q, map, h, ranks[KEEP - 1]);
          shortlist(ranks, pool, KEEP, q, s);
        }
    }
  for (int n = 0; n < KEEP && ranks[n] > high * .55f; n++) {
    Point *trial = pool[n];
    int value = ranks[n];
    value = refine(trial, value, map, h, score, 3);
    if (value > high) {
      high = value;
      memcpy(best, trial, sizeof(pool[n]));
    }
  }
  // A partly occluded edge may be absent from the candidate segments.
  // Compare nearby whole-lattice shifts using the river and end-line score.
  Project p;
  if (high > 0 && project(best, &p)) {
    const int offsets[][2] = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    for (int n = 0; n < 4; n++) {
      int dx = offsets[n][0], dy = offsets[n][1];
      Point q[] = {apply(&p, dx, dy), apply(&p, 8 + dx, dy),
                   apply(&p, 8 + dx, 9 + dy), apply(&p, dx, 9 + dy)};
      int initial = score(q, map, h, 0);
      if (initial < high * .65f)
        continue;
      int v = refine(q, initial, map, h, score, 3);
      if (v > high + 4 * 255) {
        memcpy(best, q, sizeof(q));
        high = v;
      }
    }
  }
  return high;
}

// Ignore texture which also produces long edges through the middle of cells.
// Balance the two axes so a single set of parallel lines cannot dominate.
static int lattice(const Point q[4], const uint8_t *map, int h, int cutoff) {
  Project p;
  if (!project(q, &p))
    return 0;
  const uint8_t *v = map + W * h;
  int hor = 0, ver = 0, noise = 0;
  for (int j = 0; j < 8; j++) {
    int y = j + (j >= 4);
    hor += row8(&p, map, h, .5f, j + 1);
    ver += row8(&p, v, h, 0, y + .5f) + sample(v, h, apply(&p, 8, y + .5f));
    if (cutoff >= 0 && hor + ver + (152 - 17 * (j + 1)) * 255 <= cutoff)
      return 0;
  }
  hor += row8(&p, map, h, .5f, 0) + row8(&p, map, h, .5f, 9);
  int sum = hor + ver - abs(hor - ver) / 3;
  if (cutoff >= 0 && sum <= cutoff)
    return 0;
  for (int x = 1; x < 8; x++)
    noise += sample(v, h, apply(&p, x, 4.5f));
  for (int y = 0; y < 9; y++) {
    noise += row8(&p, map, h, .5f, y + .5f) + row8(&p, v, h, .5f, y + .5f);
    if (cutoff >= 0 && sum - noise / 2 <= cutoff)
      return 0;
  }
  return sum - noise / 2;
}
// Confirm a candidate with actual contrast across projected strokes. Also
// sample the two palace crosses, which help disambiguate grid translations.
static float stroke(const uint8_t *gray, int h, Point p, float nx, float ny) {
  if (!(p.x >= 6 && p.y >= 6 && p.x < W - 7 && p.y < h - 7))
    return 0;
  int off = (int)roundf(nx * 5) + W * (int)roundf(ny * 5);
  const uint8_t *v = gray + (int)roundf(p.y) * W + (int)roundf(p.x);
  float peak = 0;
  for (int j = -3; j <= 3; j++) {
    int d = (int)roundf(nx * j) + W * (int)roundf(ny * j);
    float val =
        fabsf(v[d] - .5f * (v[-off] + v[off])) - .5f * abs(v[-off] - v[off]);
    if (val > peak)
      peak = val;
  }
  return peak / (peak + 32);
}
static int evidence(const Point q[4], const uint8_t *gray, int h) {
  Project p;
  if (!project(q, &p))
    return 0;
  float ink = 0;
  for (int y = 0; y < 10; y++)
    for (int x = 0; x < 8; x++)
      ink += stroke(gray, h, apply(&p, x + .5f, y), 0, 1);
  for (int y = 0; y < 9; y++)
    if (y != 4)
      for (int x = 0; x < 9; x++)
        ink += stroke(gray, h, apply(&p, x, y + .5f), 1, 0);
  for (int y = 0; y <= 7; y += 7)
    for (int side = -1; side <= 1; side += 2)
      for (float d = -.75f; d <= .75f; d += .125f)
        if (fabsf(d) >= .25f)
          ink += stroke(gray, h, apply(&p, 4 + side * d, y + 1 + d), .707f,
                        -side * .707f);
  return (int)(ink * 125);
}
static int alternative(const Line *hs, int nh, const Line *vs, int nv,
                       const uint8_t *map, const uint8_t *gray, int h,
                       Point result[4]) {
  enum { K = 32 };
  int ranks[K] = {0};
  Point pool[K][4] = {0};
  for (int i = 0; i < nh; i++)
    for (int j = i + 1; j < nh; j++) {
      Line a = hs[i], b = hs[j];
      float dy = b.b - a.b + 400 * (b.slope - a.slope);
      if (fabsf(dy) < 250 || fabsf(dy) > 1200 ||
          fabsf(a.slope - b.slope) > .16f)
        continue;
      if (dy < 0) {
        a = hs[j];
        b = hs[i];
      }
      for (int k = 0; k < nv; k++)
        for (int l = k + 1; l < nv; l++) {
          Line left = vs[k], right = vs[l];
          if (fabsf(left.slope - right.slope) > .63f)
            continue;
          Point tl = cross(a, left), tr = cross(a, right);
          if (tl.x > tr.x) {
            Point t = tl;
            tl = tr;
            tr = t;
            left = vs[l];
            right = vs[k];
          }
          Point bl = cross(b, left), br = cross(b, right);
          float top = tr.x - tl.x, bottom = br.x - bl.x;
          if (top < 240 || bottom < .72f * top || bottom > 1.8f * top ||
              bl.y <= tl.y || br.y <= tr.y)
            continue;
          float ratio = (top + bottom) / (bl.y + br.y - tl.y - tr.y);
          if (ratio < .56f || ratio > 1.87f)
            continue;
          Point base[] = {tl, tr, br, bl};
          Project g;
          if (!project(base, &g))
            continue;
          // A line pair may span fewer files or ranks if the outer edge is
          // missing.
          const int ext[][4] = {{0, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 0, 1},
                                {1, 0, 0, 0}, {0, 0, 1, 0}, {1, 0, 1, 0}};
          // Reserve extrapolation for the longest segment pairs.
          int count =
              (j < 20 && l < 14) ? (int)(sizeof(ext) / sizeof(ext[0])) : 1;
          for (int e = 0; e < count; e++) {
            const int *d = ext[e];
            float dw = 8.f / (8 - d[0] - d[2]), dh = 9.f / (9 - d[1] - d[3]);
            float ar = ratio * dw / dh;
            if (ar < .69f || ar > 1.68f)
              continue;
            float x0 = -dw * d[0], x1 = 8 + dw * d[2], y0 = -dh * d[1],
                  y1 = 9 + dh * d[3];
            Point q[] = {apply(&g, x0, y0), apply(&g, x1, y0),
                         apply(&g, x1, y1), apply(&g, x0, y1)};
            if (!isfinite(q[0].x + q[1].x + q[2].x + q[3].x + q[0].y + q[1].y +
                          q[2].y + q[3].y) ||
                q[0].x < -80 || q[1].x > 880 || q[3].x < -120 || q[2].x > 920 ||
                q[0].y < -45 || q[1].y < -45 || q[2].y > h + 45 ||
                q[3].y > h + 45)
              continue;
            shortlist(ranks, pool, K, q, lattice(q, map, h, ranks[K - 1]));
          }
        }
    }
  int high = 0;
  for (int i = 0; i < K && ranks[i] > 0; i++) {
    int v = refine(pool[i], ranks[i], map, h, lattice, 2);
    v += evidence(pool[i], gray, h);
    if (v > high) {
      high = v;
      memcpy(result, pool[i], sizeof(pool[i]));
    }
  }
  return high;
}
static int fit_grid(uint8_t *buf, int height, Point best[4]) {
  Line hs[MAX_LINES], vs[MAX_LINES];
  int size = W * height;
  int8_t *edges = (int8_t *)(buf + size);
  uint8_t *map = buf + 2 * size;
  memset(map, 0, 2 * size);
  int nh = trace(buf, height, 0, edges, map, hs);
  int nv = trace(buf, height, 1, edges, map + size, vs);
  int high = search(hs, nh, vs, nv, map, height, best);
  // Reopen only uncertain fits. Keep the original subpixel alignment if the
  // alternate grid differs by less than a quarter of a file at every corner.
  if (high < .79f * 152 * 255) {
    Point alt[4] = {0};
    int v = alternative(hs, nh, vs, nv, map, buf, height, alt);
    int old =
        high ? lattice(best, map, height, -1) + evidence(best, buf, height) : 0;
    float shift = 0;
    for (int i = 0; i < 4; i++)
      shift = fmaxf(shift, hypotf(best[i].x - alt[i].x, best[i].y - alt[i].y));
    int fit = lattice(alt, map, height, -1);
    if (shift > (best[1].x - best[0].x) / 32 && v > old + 2 * 255 &&
        fit > .43f * 152 * 255) {
      memcpy(best, alt, sizeof(alt));
      high = fit;
    }
  }
  return high;
}
static float xq_locate_scratch(const uint8_t *rgb, int w, int h,
                               float corners[8], uint8_t *buf) {
  if (!rgb || !corners || !valid(w, h) || h * 10 <= w || h >= 8 * w)
    return -1;
  float scale = w / (float)W;
  int height = (int)(h / scale + .5f), size = W * height;

  if (!buf)
    return -1;
  float xmax = nextafterf(w - 1.f, 0), ymax = nextafterf(h - 1.f, 0);
  for (int y = 0; y < height; y++)
    for (int x = 0; x < W; x++) {
      uint8_t p[3];
      pixel(rgb, w, clamp((x + .5f) * scale - .5f, xmax),
            clamp((y + .5f) * h / height - .5f, ymax), p);
      buf[y * W + x] = (77 * p[0] + 150 * p[1] + 29 * p[2] + 128) >> 8;
    }
  Point best[4] = {0};
  int high = fit_grid(buf, height, best);
  // In a strongly foreshortened view, trace from the distant edge first.
  // Returning corners in screen order preserves the public coordinate system.
  if (high > 0 && best[1].x - best[0].x > 1.10f * (best[2].x - best[3].x)) {
    for (int i = 0; i < size / 2; i++) {
      uint8_t t = buf[i];
      buf[i] = buf[size - 1 - i];
      buf[size - 1 - i] = t;
    }
    Point reverse[4] = {0};
    int other = fit_grid(buf, height, reverse);
    if (other >= .43f * 152 * 255 && other >= .85f * high) {
      for (int i = 0; i < 4; i++) {
        Point v = reverse[(i + 2) % 4];
        // Mirror the subpixel positions in the original image, not in
        // the rounded, normalized image.
        best[i] = (Point){(w - 1) / scale - v.x, (h - 1) / scale - v.y};
      }
      high = other;
    }
  }
  for (int i = 0; i < 4; i++) {
    corners[2 * i] = best[i].x * scale;
    corners[2 * i + 1] = best[i].y * scale;
  }
  return high / (152.f * 255);
}

// Radial edge support in a rectified image. A chessboard line may cross a
// circle, but it rarely agrees with its normal around the entire perimeter.

#if defined(CHESS_LANES) && !defined(__aarch64__)
#include "gradient_simd.h"
#endif
typedef struct {
  int offset;
  float nx, ny;
} Tap;
typedef struct {
  int x, y, r;
  float score;
} Circle;
static void consider(const uint8_t *buf, const Gradient *edges,
                     const Tap taps[][DIRECTIONS], int x, int y, int r, int gx,
                     int gy, Circle *best) {
  if (r < 15 || r > 33 || x < r + 4 || x + r + 4 >= PW || y < r + 4 ||
      y + r + 4 >= PH)
    return;
  const Gradient *center = edges + y * PW + x;
  float sum = 0, polarity = 0;
  for (int j = 0; j < DIRECTIONS; j++) {
    Tap t = taps[r][j];
    Gradient g = center[t.offset];
    float v = g.x * t.nx + g.y * t.ny;
    sum += v * v;
    polarity += v;
  }
  float dx = x - gx, dy = y - gy;
  float score = (.45f * sum + .55f * fabsf(polarity)) / DIRECTIONS;
  if (r < 18)
    score -= .025f * (18 - r);
  score -= .00040f * dx * dx + .00010f * dy * dy;
  if (score < .22f || score * .82f + .18f <= best->score || y - r - 4 < 0)
    return;
  // A continuous rim separates a consistent face colour from the background.
  // Text and river decorations rarely have coherent contrast across the ring.
  int delta[3] = {0};
  const uint8_t *mid = buf + 3 * (y * PW + x);
  for (int j = 0; j < DIRECTIONS; j++) {
    const uint8_t *a = mid + 3 * taps[r - 4][j].offset;
    const uint8_t *b = mid + 3 * taps[r + 4][j].offset;
    for (int k = 0; k < 3; k++)
      delta[k] += a[k] - b[k];
  }
  float contrast =
      fmaxf(fabsf((float)delta[0]),
            fmaxf(fabsf((float)delta[1]), fabsf((float)delta[2]))) /
      DIRECTIONS;
  float clutter = 0;
  for (int j = 0; j < DIRECTIONS; j++) {
    Gradient g = center[taps[r + 4][j].offset];
    clutter += g.x * g.x + g.y * g.y;
  }
  score = .82f * score + .18f * contrast / (contrast + 42.f) -
          .18f * clutter / DIRECTIONS;
  if (score > best->score)
    *best = (Circle){x, y, r, score};
}

// Sparse gradient Hough voting for cells missed by the fast circle search.
// Each peak only proposes a center. A full ring check must still pass.
static Circle recover(const uint8_t *buf, const Gradient *edges,
                      const Tap taps[][DIRECTIONS], int gx, int gy,
                      int radius) {
  enum { BIN = 4, MID = 7, N = MID * 2 + 1 };
  int votes[N][N] = {{0}};
  int reach = PITCH * 43 / 100;
  int span = reach + radius + 3;
  for (int y = gy - span; y <= gy + span; y += 2)
    for (int x = gx - span; x <= gx + span; x += 2) {
      Gradient g = edges[y * PW + x];
      float length = g.x * g.x + g.y * g.y;
      if (length < .50f)
        continue;
      float scale = radius / sqrtf(length);
      for (int sign = -1; sign <= 1; sign += 2) {
        int ix = (int)(MID + .5f + (x - gx + sign * scale * g.x) / BIN);
        int iy = (int)(MID + .5f + (y - gy + sign * scale * g.y) / BIN);
        if ((unsigned)ix < N && (unsigned)iy < N)
          votes[iy][ix]++;
      }
    }
  Circle best = {gx, gy, radius, 0};
  for (int peak = 0; peak < 3; peak++) {
    int high = 7, px = -1, py = -1;
    for (int j = 0; j < N; j++)
      for (int i = 0; i < N; i++) {
        if (votes[j][i] > high) {
          high = votes[j][i];
          px = i;
          py = j;
        }
      }
    if (px < 0)
      break;
    int cx = gx + (px - MID) * BIN, cy = gy + (py - MID) * BIN;
    for (int j = 0; j < N; j++)
      for (int i = 0; i < N; i++)
        if (abs(i - px) <= 1 && abs(j - py) <= 1)
          votes[j][i] = 0;
    int tolerance = radius / 5;
    for (int y = cy - 3; y <= cy + 3; y++)
      for (int x = cx - 3; x <= cx + 3; x++) {
        if (abs(x - gx) > reach || abs(y - gy) > reach)
          continue;
        for (int r = radius - tolerance; r <= radius + tolerance; r++)
          consider(buf, edges, taps, x, y, r, gx, gy, &best);
      }
  }
  return best;
}
static int xq_centers_scratch(const uint8_t *rgb, int w, int h,
                              const float corners[8], XqPiece out[90],
                              uint8_t *buf, Gradient *edges) {
  if (!rgb || !out || !corners || !valid(w, h))
    return -1;
  Point q[4];
  Project proj;
  for (int i = 0; i < 4; i++)
    q[i] = (Point){corners[2 * i], corners[2 * i + 1]};
  if (!project(q, &proj))
    return -1;

  if (!buf || !edges ||
      !xq_warp(rgb, w, h, corners, buf, PW, PH, 64, 64, 64, -1)) {

    return -1;
  }
  memset(edges, 0, sizeof(Gradient) * PW * PH);
  // On AArch64 Clang vectorizes the interleaved RGB loop better than
  // the planar-row implementation (no extra RGB deinterleave buffer).
#if defined(CHESS_LANES) && !defined(__aarch64__)
  radial_gradients(buf, edges);
#else
  for (int y = 2; y < PH - 2; y++)
    for (int x = 2; x < PW - 2; x++) {
      int i = y * PW + x;
      float a = 0, b = 0;
      // The piece and the wood can have similar luminance but different hues.
      for (int channel = 0; channel < 3; channel++) {
        const uint8_t *p = buf + i * 3 + channel;
        float dx = p[3] - p[-3] + p[6] - p[-6];
        float dy = p[3 * PW] - p[-3 * PW] + p[6 * PW] - p[-6 * PW];
        if (dx * dx + dy * dy > a * a + b * b) {
          a = dx;
          b = dy;
        }
      }
      float norm = 1.f / sqrtf(a * a + b * b + 36.f * 36.f);
      edges[i] = (Gradient){a * norm, b * norm};
    }
#endif
  Tap taps[39][DIRECTIONS];
  for (int j = 0; j < DIRECTIONS; j++) {
    float angle = (j + .5f) * 6.283185307f / DIRECTIONS;
    float nx = cosf(angle), ny = sinf(angle);
    for (int r = 11; r <= 38; r++)
      taps[r][j] =
          (Tap){(int)roundf(ny * r) * PW + (int)roundf(nx * r), nx, ny};
  }
  int radii[34] = {0}, reliable = 0;
  Circle initial[90];
  for (int i = 0; i < 90; i++) {
    int gx = (i % 9 + 1) * PITCH, gy = (i / 9 + 1) * PITCH;
    Circle best = {gx, gy, 24, 0};
    int behind = q[1].x - q[0].x > 1.10f * (q[2].x - q[3].x);
    for (int y = gy - (behind ? 16 : 28); y <= gy + (behind ? 28 : 16); y += 4)
      for (int x = gx - 12; x <= gx + 12; x += 4)
        for (int r = 16; r <= 32; r += 2)
          consider(buf, edges, taps, x, y, r, gx, gy, &best);
    Circle seed = best;
    for (int y = seed.y - 3; y <= seed.y + 3; y++)
      for (int x = seed.x - 3; x <= seed.x + 3; x++)
        for (int r = seed.r - 1; r <= seed.r + 1; r++)
          consider(buf, edges, taps, x, y, r, gx, gy, &best);
    initial[i] = best;
    if (best.score > .55f) {
      radii[best.r]++;
      reliable++;
    }
  }
  int radius = 24;
  if (reliable >= 3) {
    int half = (reliable + 1) / 2;
    for (int r = 15; r <= 33; r++)
      if ((half -= radii[r]) <= 0) {
        radius = r;
        break;
      }
  }
  int count = 0;
  for (int i = 0; i < 90; i++) {
    Circle best = initial[i];
    // Edges at the outside of the board are often interrupted. On weak
    // candidates search a slightly wider radius interval at the local peak.
    if (best.score >= .30f && best.score < .45f &&
        (i % 9 == 0 || i % 9 == 8 || i < 9 || i >= 81)) {
      Circle origin = best;
      for (int y = origin.y - 3; y <= origin.y + 3; y++)
        for (int x = origin.x - 3; x <= origin.x + 3; x++)
          for (int r = origin.r - 3; r <= origin.r + 3; r++)
            consider(buf, edges, taps, x, y, r, (i % 9 + 1) * PITCH,
                     (i / 9 + 1) * PITCH, &best);
    }
    if (best.score < .45f && best.score > .23f && reliable >= 3 &&
        (i < 9 || i >= 81 || i % 9 == 0 || i % 9 == 8)) {
      // Dense local retry only at partially visible outer intersections.
      int gx = (i % 9 + 1) * PITCH, gy = (i / 9 + 1) * PITCH;
      for (int y = gy - 20; y <= gy + 20; y += 2)
        for (int x = gx - 20; x <= gx + 20; x += 2)
          for (int r = radius - 4; r <= radius + 4; r++)
            consider(buf, edges, taps, x, y, r, gx, gy, &best);
    }
    if (best.score < .45f ||
        (best.score < .6f && best.r < .70f * radius && reliable >= 4)) {
      Circle alt = recover(buf, edges, taps, (i % 9 + 1) * PITCH,
                           (i / 9 + 1) * PITCH, radius);
      if (alt.score >= .53f && alt.score > best.score) {
        // A piece near a cell boundary may vote into both cells. Prefer the
        // original narrow-window detection over a recovered duplicate.
        int overlap = 0;
        for (int j = 0; j < 90; j++) {
          if (j == i)
            continue;
          if (initial[j].score < .45f && !(j < i && out[j].occupied))
            continue;
          float dx = alt.x - (j < i ? out[j].x : initial[j].x);
          float dy = alt.y - (j < i ? out[j].y : initial[j].y);
          float min_dist =
              .72f * (alt.r + (j < i ? out[j].radius : initial[j].r));
          if (dx * dx + dy * dy < min_dist * min_dist) {
            overlap = 1;
            break;
          }
        }
        if (!overlap)
          best = alt;
      }
    }
    // A small circle far off-centre is often a loop in a river inscription.
    int offset_x = best.x - (i % 9 + 1) * PITCH,
        offset_y = best.y - (i / 9 + 1) * PITCH;
    if (reliable >= 4 && best.r < .70f * radius && best.score < .6f &&
        offset_x * offset_x + offset_y * offset_y > .16f * PITCH * PITCH)
      best.score = 0;
    Point p = apply(&proj, best.x / 64.f - 1, best.y / 64.f - 1);
    out[i] = (XqPiece){p.x,    p.y,    best.x,
                       best.y, best.r, best.score,
                       i / 9,  i % 9,  best.score >= .45f};
    count += out[i].occupied;
  }

  return count;
}
