# 棋芽 Android 离线识谱

本目录是 1.4（原 0.5.86） 集成的 arm64 NEON 源码快照。源自象棋迪克 XQDK，经过棋芽独立识别工程的训练和规则改进。上游署名与字体模板许可见 [assets/chess](../../assets/chess)。构建需要本目录全部源文件及 weights/ 下的头文件。运行时无需下载网络权重。

## 接入

- 上级 CMake 工程链接 [qiya_scan.c](../qiya_scan.c) 和 jnigraphics。NEON 计算使用 -O3，控制与复核代码使用 -Os，禁止浮点收缩。构建入口见仓库根目录 BUILDING.md。
- BoardImage 在后台处理 EXIF 和大图降采样。JNI 将软件位图转为 RGB888，以 CHESS_NEON、CHESS_DUAL_FALLBACK 和四方向创建句柄。每个并发调用者使用独立句柄。[chess.h](chess.h) 定义三个公开函数。
- 网格搜索在局部拟合异常狭窄、没有棋盘或未发现棋子时尝试更宽的透视范围。候选通过主模型、角度复核、圆形边缘和有子判别网络按需复核。低对比度、遮挡、带字幕和黑白印刷图各有额外检查。
- 只使用棋子数为正的结果。成功返回的 FEN 按红方在下排列，先手由调用方提供。可选中心坐标按输入图片从左上角逐行排列。将帅、数量、士象与兵卒静态位置（含同方未过河兵卒不得同路）检查失败时尝试全盘校正，无法得到有效布局时返回负值。保存前仍需在编辑器核对。

## 复测

发布包从 lib/arm64-v8a/libchess.so 提取识别库。用与应用相同的 BoardImage 和 JNI 对照每张图的完整 FEN，另测黑方先走。1.4（原 0.5.86） 真机验收结果见仓库 docs/test_cases.md。下方为上游通用库历史参考，其中多后端选择和旧权重清单不适用于本目录。

<details>
<summary>上游移植指南与历史基准</summary>

# 中国象棋图片识别库移植指南

把本目录作为 `chess/` 复制到目标工程即可。公开接口只有 [chess.h](chess.h) 中的 `chess_create`、`chess_run`、`chess_free`。输入是已解码的 RGB888，输出为中国象棋 FEN、可选的棋盘四角及棋子中心。库不负责读取 JPEG、PNG、WebP 或摄像头 YUV。

**运行时无需第三方库。** 网络权重编译进二进制，不需要加载模型文件。实测 Android arm64 的动态依赖仅为系统 `libc.so`、`libm.so`、`libdl.so`，Linux x86-64 为 `libc.so.6`、`libm.so.6`，本机 Windows x64 构建只导入 `KERNEL32.dll`。CMake、Clang 和 NDK 用于编译。Python 与 Pillow 仅用于外部测试工具，推理不使用 OpenCV、PyTorch 或 ONNX Runtime。

## 1. 先选移植方式

| 场景 | CHESS_BACKEND | CHESS_MODEL | 创建时的模型参数 |
|---|---|---|---|
| 通用包，运行时自动分发 | auto | all | 支持全部模式 |
| 多种 Android 手机，保留复核且减少权重 | auto | fallback | CHESS_DUAL_FALLBACK |
| 只要 AArch64 NEON，保留复核（推荐精简方案） | neon | fallback | CHESS_DUAL_FALLBACK |
| 只要 AArch64 NEON，尽量小 | neon | dual | CHESS_DUAL |
| 仅 AVX2 | avx2 | all | 支持全部模式 |
| 只编译标量 C | scalar | all | 支持全部模式 |

这两个选项相互独立。**指定编译选项才能缩减二进制。** 在完整库里调用 `chess_create(CHESS_NEON, ...)` 只改变当前句柄选择的分支，其他代码与权重仍在库中。单指令集构建不含标量回退，仍会检查硬件支持；不支持时返回 NULL。

## 2. CMake 集成

宿主工程需启用 C 语言。以下示例假设宿主已有 `my_app` 目标，库位于 `third_party/chess`。

```cmake
# 完整移植。默认 CHESS_BACKEND=auto、CHESS_MODEL=all。
add_subdirectory(third_party/chess)
target_link_libraries(my_app PRIVATE chess)
```

若只需 NEON，在调用 `add_subdirectory` **之前**设置以下选项，或配置工程时通过 `-D` 传入。改变配置时请使用新构建目录或清理原 CMake 缓存。

```cmake
set(CHESS_BACKEND neon CACHE STRING "" FORCE)
set(CHESS_MODEL fallback CACHE STRING "" FORCE)
add_subdirectory(third_party/chess)
target_link_libraries(my_app PRIVATE chess)
```

在 Android Studio 的 JNI 工程里，将 `my_app` 换成 JNI 共享库目标名即可。建议把静态库链接到现有 JNI 库。编译共享库时需要同时打包对应 ABI 的 `libchess.so`。AArch64 版本对应 `arm64-v8a`，不适用于 32 位 ARM。多 ABI 构建请按 ABI 分别选后端，或使用 auto。

### 独立构建 Android arm64

在 **chess 的上级目录**运行。Windows PowerShell 示例假设 CMake 和 Ninja 已在 PATH 中。若没有 Ninja，请通过 `-DCMAKE_MAKE_PROGRAM=.../ninja.exe` 指定。

```powershell
$ndk = "E:/software/Android/NDK/android-ndk-r27"
cmake -S chess -B out-neon -G Ninja `
  "-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake" `
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 `
  -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON `
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON `
  -DCHESS_BACKEND=neon -DCHESS_MODEL=fallback
cmake --build out-neon
```

输出为 `out-neon/libchess.so`。改成 `-DBUILD_SHARED_LIBS=OFF` 可得到 `libchess.a`。仅保留 Dual 时将 `fallback` 改成 `dual`，调用代码也要改用 `CHESS_DUAL`。

### Linux / Windows x64

```sh
# Linux，自动选择当前架构的实现
CC=clang cmake -S chess -B out -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON
cmake --build out -j
```

```powershell
# Windows，使用配置好 Windows SDK 的 Clang 和 Ninja
cmake -S chess -B out-win -G Ninja -DCMAKE_C_COMPILER=clang -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON
cmake --build out-win
```

Windows DLL 使用者链接导入库 `chess.lib`，把 `chess.dll` 放在程序可加载的位置，包含头文件前可定义 `CHESS_CONSUMER`。纯 MSVC 编译器使用标量版，SIMD 版建议用 Clang。非 Windows 手工链接加 `-lm`。

## 3. 只保留 NEON 的最小文件集

**NEON + Dual 仅有两个 C 编译单元。** 以下 16 个文件已单独复制到空目录并通过 NDK 编译。保留原相对路径。推荐的双模型复核版只需再加 `weights/align32.h`，并改用 `CHESS_MODEL=fallback`。

```text
chess/
├── CMakeLists.txt       # 手工编译时可省略
├── chess.c
├── chess_neon.c
├── chess.h
├── branch.h
├── internal.h
├── cpu.h
├── model.h
├── piece.h
├── grid_layout.h
├── grid_impl.h
├── trace_simd.h
├── conv_arm.h
├── net_impl.h
├── correct_impl.h
└── weights/
    └── dual.h
```

可在完整源码的上级目录执行以下 PowerShell 命令，创建一个新的最小源码目录。**这个副本配置 CMake 时仍需传入相应的后端和模型选项。**

```powershell
$dst = "chess-neon"
New-Item -ItemType Directory -Force "$dst/weights" | Out-Null
$files = "CMakeLists.txt","chess.c","chess_neon.c","chess.h","branch.h",
         "internal.h","cpu.h","model.h","piece.h","grid_layout.h","grid_impl.h",
         "trace_simd.h","conv_arm.h","net_impl.h","correct_impl.h"
foreach ($name in $files) { Copy-Item -LiteralPath "chess/$name" -Destination $dst }
Copy-Item -LiteralPath "chess/weights/dual.h" -Destination "$dst/weights"
# 如果需要复核，再复制这一份
# Copy-Item -LiteralPath "chess/weights/align32.h" -Destination "$dst/weights"
```

### 不用 CMake，直接编译 NEON + Dual

```powershell
$cc = "$ndk/toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe"
& $cc --target=aarch64-linux-android29 -march=armv8-a -O3 -std=c11 `
  -ffp-contract=off -fPIC -fvisibility=hidden `
  -DCHESS_FIXED_ISA=neon -DCHESS_FIXED_MODEL=CHESS_DUAL `
  -shared chess-neon/chess.c chess-neon/chess_neon.c -lm `
  "-Wl,-z,max-page-size=16384" "-Wl,--no-undefined" -o libchess.so
```

`CHESS_FIXED_ISA=neon` 是 C 编译宏，`CHESS_BACKEND=neon` 是 CMake 参数。请勿混用。只删除 dotp 和 i8mm 文件而没有给 chess.c 定义裁剪宏，会留下未解析的符号。不要给 NEON 基线全局开启 `+dotprod`、`+i8mm` 或 `-march=native`。

## 4. 其他后端与权重裁剪

| CHESS_BACKEND | 额外编译单元（都需要 chess.c） | 该文件的编译参数 |
|---|---|---|
| scalar | 无 | chess.c 定义 CHESS_SCALAR_ONLY |
| neon | chess_neon.c | -march=armv8-a |
| dotp | chess_dotp.c | -march=armv8.2-a+dotprod |
| i8mm | chess_i8mm.c | -march=armv8.2-a+i8mm |
| sse4 | chess_sse4.c | -msse4.1 |
| avx2 | chess_avx2.c | -mavx2 |
| avxvnni | chess_avxvnni.c | -mavx2 -mavxvnni |
| vnni | chess_vnni.c | -mavx512bw -mavx512vnni |

手工编译单个 SIMD 版本时，给 chess.c 定义 `CHESS_FIXED_ISA=表中小写名称`。chess.c 保持基线指令集；只对额外编译单元开启对应参数。x86-64 从 NEON 文件清单中换掉 chess_neon.c 和 conv_arm.h，增加对应的棋子实现文件、conv_x86.h 和 gradient_simd.h。auto 模式编译目标平台表中所有 SIMD 文件，不定义 CHESS_FIXED_ISA。所有文件保持 `-ffp-contract=off`，避免快速浮点改变临界值附近的定位结果。

| CHESS_MODEL | 手工编译时给 chess.c 定义 | 需要的 weights/ 文件 | 允许的创建参数 |
|---|---|---|---|
| all | 不定义 CHESS_FIXED_MODEL | 三份全部 | 0、1、2、3 |
| fallback | CHESS_FIXED_MODEL=CHESS_DUAL_FALLBACK | dual.h、align32.h | 0 |
| dual | CHESS_FIXED_MODEL=CHESS_DUAL | dual.h | 1 |
| wide64 | CHESS_FIXED_MODEL=CHESS_WIDE64 | wide64.h | 2 |
| align32 | CHESS_FIXED_MODEL=CHESS_ALIGN32 | align32.h | 3 |

`fallback` 表示将帅缺失或重复时调用第二个模型复核，与 CPU 指令集回退是两个独立功能。只保留 Dual 会失去复核。权重按编译期裁剪，模型越小不代表运行时工作区按同比例缩小。

默认使用目录内精简的 `cpu.h` 和 `GetCpuMask()`。若已有兼容的宿主头文件，可给 CMake 传 `-DCHESS_CPU_HEADER=D:/code/Git_wz/cpu/common/cpu.h`，并带齐它自己的依赖。x86 自动优先 AVX-512 VNNI、AVX-VNNI、AVX2、SSE4.1；arm64 优先 I8MM、DOTPROD、NEON。没有受支持分支时，完整构建回退纯 C。

## 5. 调用示例

```c
#include "chess.h"
#include <stdio.h>

// 调用方负责解码图片。实际批处理时在循环外创建句柄。
int recognize_rgb(const unsigned char *rgb, int w, int h, int stride) {
    int selected = 0;
    // 最小 dual 版本使用 CHESS_DUAL；复核版改用 CHESS_DUAL_FALLBACK。
    void *ctx = chess_create(CHESS_AUTO, CHESS_DUAL, 4, &selected);
    if (!ctx) return -1;

    char fen[CHESS_FEN_CAP];
    float corners[8], centers[180];
    int count = chess_run(ctx, rgb, w, h, stride, 1,
                          fen, sizeof(fen), corners, centers);
    if (count > 0) printf("mask=%#x pieces=%d %s\n", selected, count, fen);
    chess_free(ctx);
    return count;
}
```

- `chess_create(cpu_mask, model, rotations, selected)` 中，`CHESS_AUTO` 为 -1，`CHESS_C` 为 0。固定 SIMD 版本传 CHESS_AUTO 即可，NEON 选中值为 0x3f。rotations 只允许 1 或 4，4 代表四方向分类概率平均。selected 可传 NULL。每个并发线程用独立句柄，首次运行及尺寸增大时可能扩充工作区。
- 输入从左上角开始，逐行 RGB888，每像素 3 字节。stride 单位为字节，紧密排列时可传 0。BGR、RGBA、NV21、上下翻转的 BMP 和带 EXIF 旋转的原图要先转换。
- `red_to_move` 传 1 为红走，0 为黑走。FEN 按红方在下输出，单张图不能可靠推断行棋方。fen 至少 128 字节；不需要四角和中心时最后两个参数均可传 NULL。
- 四角按原图左上、右上、右下、左下保存 4 对像素坐标。中心数组按原图行列排列，`2*(row*9+col)` 为 x 下标，下一项为 y。空位是 (-1,-1)。FEN 翻转时，原图坐标对应的行列变为 (9-row,8-col)。
- `chess_run` 返回正数为识别出的棋子数。-1 参数错误，-2 内存不足，-3 棋盘定位失败，-4 没有棋子，-5 将帅数量异常。仅成功时读取结果。创建失败优先核对模型裁剪选项、CPU 掩码和 rotations。

## 6. 实测速度与验证

从已解码 RGB 到 FEN，含定位、裁图、四方向 Q8 分类和校正，不含读盘、解码与初始化。Android NDK r27，arm64-v8a，API 29，Release，固定逻辑核 7，未锁频。10 张图各测 3 次取中位数，再对 10 张求平均，失败样本也计时。库大小为 llvm-strip --strip-unneeded 后的文件大小。

| 构建选项 | 大小 | Infinix X6878 | TECNO LK7k | 两台各自正确数 |
|---|---:|---:|---:|---:|
| auto + all，运行时选复核 | 471.5 KiB | 62.47 ms | 76.18 ms | 10/10 |
| neon + all，运行时选复核 | 372.8 KiB | 78.38 ms | 90.72 ms | 10/10 |
| neon + fallback | 262.6 KiB | 78.94 ms | 90.82 ms | 10/10 |
| neon + dual | 140.2 KiB | 73.55 ms | 85.54 ms | 8/10 |

Infinix 自动选 I8MM，TECNO 自动选 DOTPROD。单 Dual 在 07.jpg 和 35.jpeg 上无法确认将帅。若需要原先的识别效果，优先保留 fallback。若手机支持 DOTPROD 或 I8MM，强制 NEON 会放弃相应加速。

Windows x64，Ryzen 9 9900X，82 张回归图片，完整构建、复核模式、四方向。每张运行一次，统计中位数。

| 纯 C | SSE4.1 | AVX2 | AVX-VNNI | AVX-512 VNNI | 自动 |
|---:|---:|---:|---:|---:|---:|
| 97.26 ms | 31.14 ms | 26.82 ms | 26.82 ms | 25.85 ms | 26.07 ms |

各分支均为 82/82，四角和棋子中心数组逐项一致。测试集曾参与定位与校正算法开发，这些成绩用于检查移植是否改变结果。独立存放的回归集位于 `D:\code\Git_wz\Mobile\chess\xq-im`，包含同名 FEN、gt.csv 和 verify.py。验证精简版时，--model 必须与 CHESS_MODEL 一致，例如：

```powershell
python verify.py --library "D:\your_app\chess.dll" --model fallback
python verify.py --library "D:\your_app\chess.dll" --model dual
```

</details>
