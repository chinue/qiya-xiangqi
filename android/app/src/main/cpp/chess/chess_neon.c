#if !defined(__aarch64__)
#error "Compile this translation unit with neon enabled"
#endif
#define CHESS_SUFFIX neon
#define CHESS_LANES 4
#include "branch.h"
