# 构建原生 Android 版棋芽

使用 JDK 21、Android SDK Platform 36、Gradle Wrapper 8.14、AGP 8.11.1、NDK 28.2.13676358 和 CMake 3.22.1。Android Studio 可直接打开 `android/`，首次同步需下载构建依赖。最低运行版本为 Android 7.0（API 24）。语音使用设备已安装的中文离线音色。

在 Windows PowerShell 中从仓库根目录运行。

```powershell
Set-Location android
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
Set-Location ..
adb -s <设备序列号> install -r bin/qiya-v0.5.78.apk
```

Android SDK 可通过 `ANDROID_HOME` 或 `android/local.properties` 中的 `sdk.dir` 指定。

发布构建会自动导出 `bin/qiya-v<版本号>.apk`，文件名使用 `versionName`。发布时在 `android/app/build.gradle` 一并更新 `versionName`、`versionCode` 和 `release_date`，供安装包与「关于」读取。当前构建为 `0.5.78+101`。本地试用包使用 Gradle 调试证书，发布包面向 `arm64-v8a` 设备。Gradle 从仓库内的 `android/app/src/main/cpp` 构建 HCE 并将动态库压缩进 APK，由 Android 在安装时解压。正式分发需要配置发布证书。

同一轮改动只提交最后完成修复并通过验收的 APK，有明显缺陷的中间包仅保留在本地。Git 忽略规则不支持按大小筛选，暂存前先检查最终包的实际大小。小于 1 MB（1,000,000 字节）时，用 `git add -f` 随发布改动提交。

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
