#include <android/bitmap.h>
#include <arm_neon.h>
#include <jni.h>
#include <stdlib.h>

#include "chess.h"

// Android stores software ARGB_8888 bitmaps as RGBA bytes with a per-row stride.
static void copy_rgb(const uint8_t *src, uint8_t *dst, uint32_t width) {
    for (; width >= 16; width -= 16, src += 64, dst += 48) {
        uint8x16x4_t rgba = vld4q_u8(src);
        uint8x16x3_t rgb = {{rgba.val[0], rgba.val[1], rgba.val[2]}};
        vst3q_u8(dst, rgb);
    }
    for (; width; --width, src += 4, dst += 3) {
        dst[0] = src[0];
        dst[1] = src[1];
        dst[2] = src[2];
    }
}

JNIEXPORT jstring JNICALL
Java_org_qiya_qiya_1xiangqi_BoardImage_recognize(JNIEnv *env, jclass type, jobject bitmap,
                                                 jboolean red_to_move) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.width < 90 || info.height < 100 ||
        info.width > 4096 || info.height > 4096 || info.stride < info.width * 4)
        return NULL;

    size_t stride = 3u * info.width;
    uint8_t *rgb = malloc(stride * info.height);
    if (!rgb) return NULL;
    void *pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        free(rgb);
        return NULL;
    }
    for (uint32_t y = 0; y < info.height; ++y)
        copy_rgb((const uint8_t *)pixels + (size_t)y * info.stride, rgb + y * stride, info.width);
    AndroidBitmap_unlockPixels(env, bitmap);

    char fen[CHESS_FEN_CAP];
    void *ctx = chess_create(CHESS_NEON, CHESS_DUAL_FALLBACK, 4, NULL);
    int count = chess_run(ctx, rgb, info.width, info.height, stride, red_to_move,
                          fen, sizeof(fen), NULL, NULL);
    chess_free(ctx);
    free(rgb);
    return count > 0 ? (*env)->NewStringUTF(env, fen) : NULL;
}
