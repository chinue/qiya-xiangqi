#pragma once
#include <stddef.h>
#include <stdint.h>

enum { W = 800 };
enum { PITCH = 64, PW = 10 * PITCH, PH = 11 * PITCH, DIRECTIONS = 32 };
typedef struct {
  float x, y;
} Gradient;
static inline int valid(int w, int h) {
  return w > 1 && h > 1 && w <= 65535 && h <= 65535 &&
         (size_t)w * h <= SIZE_MAX / 3;
}
