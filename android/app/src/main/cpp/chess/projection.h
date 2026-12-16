#pragma once
#include <math.h>
typedef struct {
  float a, b, c, d, e, f, g, h;
} Project;
typedef struct {
  float x, y;
} Point;

// Unit square to quadrilateral, with the input coordinates scaled to 8 x 9.
static inline int project(const Point q[4], Project *p) {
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
