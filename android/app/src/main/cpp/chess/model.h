#pragma once
#include <stdint.h>

typedef struct {
  int in, out;
  const int8_t *weight; // OHWI
  const float *scale, *bias;
  float skip;
} XQLayer;
typedef struct {
  const char *name;
  XQLayer layer[7];
  const int8_t *fc;
  const float *mul, *bias;
} XQModel;
