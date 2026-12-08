# 棋芽 Qiya Xiangqi

棋芽是面向儿童与家庭的离线象棋启蒙 App。「初级 · 走法入门」包含随机走法题、100 道分主题练习底题、错题回炉和出口测评。初级测评通过后，可在「中级 · 战术进阶」练习捉双和抽将，共 70 道底题。双人对战、人机对战和摆谱也可从首页进入。

主分支为原生 Android 工程，使用 Java、Android View、Canvas 和设备 TTS。原 Flutter Android/iOS 实现保存在 `Flutter` 分支。

## 构建与验证

用 Android Studio 打开 `android/`，或使用 [Gradle 命令](BUILDING.md)。验收记录见[测试用例](docs/test_cases.md)。

功能或范围有变化时，同步更新[设计文档](docs/xiangqi_family_app_design.md)。

棋芽采用 GPL-3.0-or-later。参见 [LICENSE](LICENSE)、[NOTICE](NOTICE) 和[第三方说明](THIRD_PARTY_NOTICES.md)。
