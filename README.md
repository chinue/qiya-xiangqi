# 棋芽 Qiya Xiangqi

棋芽是面向儿童与家庭的离线中国象棋 App。从走法、吃子学起，也可以和家人对弈、与电脑练棋，或摆出一个残局来研究。

## 课程与练习

- **初级 · 走法入门**包含走法、吃子、保子、应將和小杀法。课程以 100 道底题为基础，支持随机换局、提示、错题回炉和出口测评。
- **中级 · 战术进阶**在通过初级测评后开放，包含捉双和抽將，共 70 道底题。
- 每个题型默认 10 道，一步和多步各占一半。多步练习默认最多 5 步，可在首页「设置 → 多步练习步数」分别调整。答错的随机题可在「错题回炉」重做原局。

## 对弈与摆谱

- 支持本机双人、人机和双机对战，从一年级到超国冠共 16 档。机器走棋先检查一步胜着，再用皮卡鱼 HCE 搜索。
- 对弈支持提示、前后回看和中文着法列表。摆谱可编辑棋盘、保存局面并从历史棋谱开局。
- 在「摆谱」或对弈的「编辑棋谱」页面，点「清空」旁的相机图标，选择「拍照」或「导入图片」直接选图。尽量拍全棋盘，在本机识别后核对棋子和先手，点「确定」命名保存。
- 棋盘练习与对弈可使用系统中文语音，语速从首页设置调整。棋谱、学习进度和设置保存在本机。

## 安装

原生发布包支持 ARM64 设备，最低 Android 7.0（API 24）。安装包命名为 `qiya-v<版本号>.apk`，本地构建会输出到 `bin/`。语音播报使用设备安装的中文离线音色。

## 构建与验证

`main` 分支使用原生 Android、Java、Android View 和 Canvas。原 Flutter Android/iOS 实现保存在 `Flutter` 分支。

用 Android Studio 打开 `android/`，也可在仓库根目录使用 PowerShell 构建。

```powershell
Set-Location android
.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
Set-Location ..
```

详细环境和安装命令见 [构建指南](BUILDING.md)，验证记录见 [测试用例](docs/test_cases.md)。

课程与交互说明见 [设计文档](docs/xiangqi_family_app_design.md)。功能或范围有变化时，同步更新设计和验收记录。

棋芽采用 GPL-3.0-or-later。参见 [LICENSE](LICENSE)、[NOTICE](NOTICE) 和[第三方说明](THIRD_PARTY_NOTICES.md)。
