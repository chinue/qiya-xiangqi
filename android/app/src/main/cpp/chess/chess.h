#pragma once

#ifdef __cplusplus
extern "C" {
#endif
#if defined(_WIN32) && defined(CHESS_CONSUMER)
#define CHESS_API __declspec(dllimport)
#elif defined(_WIN32) && defined(CHESS_BUILD_DLL)
#define CHESS_API __declspec(dllexport)
#elif defined(_WIN32)
#define CHESS_API
#else
#define CHESS_API __attribute__((visibility("default")))
#endif

// CPU mask bits match common/cpu.h. Pass -1 to select automatically, 0 for C.
// An explicit mask can only restrict the hardware capabilities.
#define CHESS_AUTO (-1)
#define CHESS_C 0
#define CHESS_SSE4 (1 << 4)
#define CHESS_AVX2 (1 << 8)
#define CHESS_AVXVNNI (1 << 9)
#define CHESS_VNNI (1 << 21)
#define CHESS_NEON 63
#define CHESS_DOTP (1 << 8)
#define CHESS_I8MM (1 << 10)

#define CHESS_DUAL_FALLBACK 0
#define CHESS_DUAL 1
#define CHESS_WIDE64 2
#define CHESS_ALIGN32 3
#define CHESS_FEN_CAP 128
#define CHESS_INVALID (-1)
#define CHESS_MEMORY (-2)
#define CHESS_NO_GRID (-3)
#define CHESS_NO_PIECES (-4)
// No consistent layout with exactly one king per palace could be established.
#define CHESS_KINGS (-5)

// One handle per concurrent caller. rotations = 1 or 4. selected may be NULL.
// Returns NULL on bad arguments, allocation failure or unsupported explicit
// ISA.
CHESS_API void *chess_create(int cpu_mask, int model, int rotations,
                             int *selected);

// Top-down RGB888. stride is bytes per row (0 = width*3). red_to_move = 0/1.
// fen needs CHESS_FEN_CAP bytes. Output is normalized to red at the bottom.
// Optional corners: TL,TR,BR,BL x/y pairs in source pixels.
// Optional centers: 90 x/y pairs in SCREEN row-major order, (-1,-1) for empty.
// Positive results satisfy material limits, palace and static placement rules.
// This does not establish reachability or whether the side to move is in check.
// Returns the number of recognized pieces or a negative CHESS_* error.
CHESS_API int chess_run(void *handle, const unsigned char *rgb, int width,
                        int height, int stride, int red_to_move, char *fen,
                        int fen_capacity, float *corners, float *centers);
CHESS_API void chess_free(void *handle);
#ifdef __cplusplus
}
#endif
