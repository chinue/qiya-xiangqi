#pragma once
// Widen before subtracting. Each lane compares one pixel with both neighbours.
typedef uint8_t EdgeBytes __attribute__((vector_size(2 * CHESS_LANES)));
typedef int16_t EdgeVec __attribute__((vector_size(4 * CHESS_LANES)));
static inline EdgeVec widen(const uint8_t *p) {
  EdgeBytes u;
  memcpy(&u, p, sizeof(u));
  return __builtin_convertvector(u, EdgeVec);
}
static inline EdgeVec magnitude(EdgeVec x) {
  EdgeVec sign = x < 0;
  return (x ^ sign) - sign;
}
static void gradient_peaks(const uint8_t *gray, int8_t *out, int width,
                           int height, int dx, int dy) {
  const int n = 2 * CHESS_LANES;
  for (int y = 2; y < height - 2; y++) {
    // Overlap the last vector by at most n-1 identical, in-bounds lanes.
    for (int x = 2; x < width - 2; x += n) {
      int i = y * width + (x + n > width - 2 ? width - 2 - n : x);
      const uint8_t *p = gray + i;
      EdgeVec g = widen(p + dy) - widen(p - dy), a = magnitude(g),
              mid = widen(p);
      EdgeVec keep = (a >= 7) &
                     (magnitude(widen(p + dx) - widen(p - dx)) <= a + 3) &
                     (a >= magnitude(widen(p + 2 * dy) - mid)) &
                     (a > magnitude(mid - widen(p - 2 * dy)));
      EdgeVec polarity = ((g < 0) | ((g > 0) & 1)) & keep;
      EdgeBytes v = __builtin_convertvector(polarity, EdgeBytes);
      memcpy(out + i, &v, sizeof(v));
    }
  }
}
