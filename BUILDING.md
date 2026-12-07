# 构建原生 Android 版棋芽

使用 JDK 21、Android SDK Platform 36、Gradle Wrapper 8.14 和 AGP 8.11.1。Android Studio 可直接打开 `android/`，首次同步需下载构建依赖。最低运行版本为 Android 7.0（API 24）。语音使用设备已安装的中文离线音色。

在 Windows PowerShell 中从仓库根目录运行。

```powershell
Set-Location android
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
Set-Location ..
adb -s <设备序列号> install -r android/app/build/outputs/apk/release/app-release.apk
```

Android SDK 可通过 `ANDROID_HOME` 或 `android/local.properties` 中的 `sdk.dir` 指定。

本地试用包使用 Gradle 调试证书，当前构建为 `0.1.1+3`。确认 APK 签名和版本后，可在 `bin/` 保存带版本号的试用包。正式分发需要配置发布证书。
