# 构建原生 Android 版棋芽

使用 JDK 21、Android SDK Platform 36、Gradle Wrapper 8.14、AGP 8.11.1、NDK 28.2.13676358 和 CMake 3.22.1。Android Studio 可直接打开 `android/`，首次同步需下载构建依赖。最低运行版本为 Android 7.0（API 24）。语音使用设备已安装的中文离线音色。

在 Windows PowerShell 中从仓库根目录运行。

```powershell
Set-Location android
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
Set-Location ..
adb -s <设备序列号> install -r bin/qiya-v3.12.apk
```

Android SDK 可通过 `ANDROID_HOME` 或 `android/local.properties` 中的 `sdk.dir` 指定。

发布构建会自动导出 `bin/qiya-v<版本号>.apk`，文件名使用 `versionName`。发布时在 `android/app/build.gradle` 一并更新 `versionName`、`versionCode` 和 `release_date`，供安装包与「关于」读取。在 `android/app/src/main/res/values/release_notes.xml` 按版本倒序维护「精选更新」，只选主要功能或重大问题修复，每条注明版本和类别。小幅调整可跳过，保留早期代表版本。从 1.0 起，versionName 只使用两段数字，沿用[版本对照](docs/versions.md)中的里程碑分段。当前显示版本为 3.12，Android 内部 versionCode 为 131。本地试用包使用 Gradle 调试证书，发布包面向 `arm64-v8a` 设备。Gradle 从仓库内的 `android/app/src/main/cpp` 构建 HCE 和棋盘识别库并将动态库压缩进 APK，由 Android 在安装时解压。正式分发需要配置发布证书。

棋盘识别从 `cpp/chess` 源码构建，固定为 arm64 NEON 和四方向复核模式，全部权重随库编译。识别控制代码使用 `-Os`，NEON 核心保持 `-O3`。首次构建需要 Gradle 解析 AndroidX Core 和 ExifInterface。识别接口与复测方法见[识别库说明](android/app/src/main/cpp/chess/README.md)。

在仓库根目录用 Clang 验证兵卒落点与宽透视回退。安装发布包后，手机保持解锁，打开棋芽首页，确保系统文件选择器能在最近文件或下载目录显示新图片的文件名。用 Python 3 和 adb 运行导入测试。

```powershell
clang -std=c11 -O2 -I android/app/src/main/cpp/chess tools/recognition/test_native.c -o "$env:TEMP/qiya-recognition.exe"
& "$env:TEMP/qiya-recognition.exe"
python tools/recognition/verify_import.py <设备序列号>
```

脚本在摆谱页切到黑方先走，依次导入有效图、同路双兵图并取消一次选图，每次核对 90 个格点和先手。测试使用霞鹜文楷 Light 子集渲染的两张 PNG，临时放入手机下载目录，用后移除，不保存棋谱。

每次构建的版本包保留在本机。Git 提交默认排除 APK，里程碑版本也须用户明确要求本次提交 APK 才能归档。提交未包含 APK 时，可在提交完成后询问用户是否另行提交 APK。

获得本次授权后，核对指定安装包的版本号、验收结果和实际大小。里程碑归档默认选用验收通过且小于 1 MB（1,000,000 字节）的最终包，用 `git add -f -- bin/qiya-v<版本号>.apk` 单独暂存。主分支当前目录保留约 5 个代表版本，替换旧包时用 `git rm --cached -- <旧包路径>` 移出跟踪，保留本地文件。历史重写需要单独授权。

里程碑基线为 0.4.2、0.5.36、0.5.57、0.5.76 和 0.5.81。普通提交移除跟踪只能精简当前目录，历史提交仍保有原文件。

## 原生重复判罚回归

在仓库根目录的 Linux 或 WSL 终端运行，使用与 Android 相同的重复判和开关。

~~~bash
src=android/app/src/main/cpp/pikafish-hce
out=$(mktemp -d)
g++ -O2 -DNDEBUG -DIS_64BIT -DUSE_POPCNT -DQIYA_REPETITION -std=c++17 -mpopcnt -pthread -I "$src" "$src"/*.cpp tools/practice/test_repetition.cpp -o "$out/check"
"$out/check"
~~~

## 重新验收练习题库

在配有 Ubuntu WSL 和 `g++` 的 Windows x64 电脑上，从仓库根目录运行下列命令。验题使用 12 个并行的单线程 HCE 进程，使用题库初版验收时固定的高三档参数。每次重新验收使用独立的临时目录。

```powershell
$engine = (wsl.exe --exec bash tools/practice/build-hce.sh).Trim()
$audit = Join-Path $env:TEMP ("qiya-practice-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path "$audit/classes" | Out-Null
Set-Location android
.\gradlew.bat :app:compileReleaseJavaWithJavac
Set-Location ..
$classes = (Resolve-Path 'android/app/build/intermediates/javac/release/compileReleaseJavaWithJavac/classes').Path
javac -encoding UTF-8 -cp $classes -d "$audit/classes" tools/practice/PracticeCorpusAudit.java
java -Xmx4g -cp "$audit/classes;$classes" org.qiya.qiya_xiangqi.PracticeCorpusAudit "$audit/practice-corpus.tsv" "$audit/parts" wsl.exe --exec $engine
```

验收完成后，将生成的 `practice-corpus.tsv` 放入 `android/app/src/main/assets/`，再运行发布版测试及构建。
