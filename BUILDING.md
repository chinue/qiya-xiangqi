# 构建原生 Android 版棋芽

使用 JDK 21、Android SDK Platform 36、Gradle Wrapper 8.14、AGP 8.11.1、NDK 28.2.13676358 和 CMake 3.22.1。Android Studio 可直接打开 `android/`，首次同步需下载构建依赖。最低运行版本为 Android 7.0（API 24）。语音使用设备已安装的中文离线音色。

在 Windows PowerShell 中从仓库根目录运行。

```powershell
Set-Location android
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
Set-Location ..
adb -s <设备序列号> install -r bin/qiya-v0.5.36.apk
```

Android SDK 可通过 `ANDROID_HOME` 或 `android/local.properties` 中的 `sdk.dir` 指定。

发布构建会自动导出 `bin/qiya-v<版本号>.apk`，文件名使用 `versionName`。发布时在 `android/app/build.gradle` 一并更新 `versionName`、`versionCode` 和 `release_date`，供安装包与「关于」读取。当前构建为 `0.5.36+59`。本地试用包使用 Gradle 调试证书，发布包面向 `arm64-v8a` 设备。Gradle 从仓库内的 `android/app/src/main/cpp` 构建 HCE 并将动态库压缩进 APK，由 Android 在安装时解压。正式分发需要配置发布证书。

提交发布改动时，默认一并提交 `bin/` 中小于 1 MB（1,000,000 字节）的 APK。Git 忽略规则不支持按大小筛选，暂存前先检查文件大小，再对符合条件的文件使用 `git add -f`。
