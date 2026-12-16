# 第三方组件与开源项目评估

主分支的棋芽 APK 使用 Android 系统 API。棋盘由本项目绘制，棋子和语音分别使用设备字体与系统 TTS。

| 使用项 | 许可与来源 |
| --- | --- |
| 象棋迪克 XQDK 图片识别 | © 2026 Silva6c，GPL-3.0。来自 [chess-dike](https://github.com/Silva6c/chess-dike) 的 `chess-neon-fallback.zip`，棋芽在独立识别工程中扩展了分类、透视定位与全盘校验，集成其 NEON 版本。[源码](android/app/src/main/cpp/chess) · [版权声明](android/app/src/main/assets/chess/NOTICE) · [许可](android/app/src/main/assets/chess/LICENSE) |
| 黑白印刷棋谱字形模板 | © Adobe，SIL OFL 1.1。使用思源黑体与思源宋体的字形生成匹配模板。随包保留[思源黑体许可](android/app/src/main/assets/chess/source-han-sans-OFL.txt)和[思源宋体许可](android/app/src/main/assets/chess/source-han-serif-OFL.txt)。 |
| AndroidX Core 1.13.1、ExifInterface 1.4.2 | Apache-2.0。用于向相机提供临时文件 URI 和读取图片方向。[AndroidX](https://github.com/androidx/androidx) |
| Android Gradle Wrapper、Android Gradle Plugin | Apache-2.0。[Gradle](https://github.com/gradle/gradle) · [Android Gradle Plugin](https://developer.android.com/build/releases/gradle-plugin) |
| JUnit 4.13.2 与 Hamcrest Core 1.3 | 仅用于本地单元测试，许可分别为 EPL-1.0 和 BSD-3-Clause。[JUnit](https://github.com/junit-team/junit4/tree/r4.13.2) · [Hamcrest](https://github.com/hamcrest/JavaHamcrest/tree/hamcrest-java-1.3) |
| 霞鹜文楷 TC v1.530 Medium | 来源字体采用 SIL OFL 1.1，版权归 2022–2026 LXGW WenKai Project Authors。应用使用由该字体渲染的「將軍」「絕殺」「吃」PNG 图像。[发布版本](https://github.com/lxgw/LxgwWenKaiTC/releases/tag/v1.530) · [字体许可](https://github.com/lxgw/LxgwWenKaiTC/blob/v1.530/OFL.txt) |
| Pikafish HCE `088b062` | GPL-3.0-or-later。Android 通过 JNI 调用手工评估版，源码及接入改动见 [Pikafish HCE 源码](android/app/src/main/cpp/pikafish-hce/README.md)。[上游提交](https://github.com/skystarspython/Pikafish-HCE/tree/088b062) · [GPL 许可](android/app/src/main/assets/pikafish-hce/Copying.txt) · [作者名单](android/app/src/main/assets/pikafish-hce/AUTHORS) |

以下五个下载项目已按本机检出的提交评估。主分支 M1 使用本项目的 Java 规则内核。

| 项目与本地提交 | 仓库许可 | 可用部分与接入条件 |
| --- | --- | --- |
| Bishop `9c8eabc` | MIT | 五个项目中唯一可作为现成 Dart 库导入。支持基础象棋规则。上游仍将长打列为计划项，若后续复用须保留许可并在应用侧实现裁判策略。[Bishop](https://github.com/alexobviously/bishop/tree/9c8eabc) |
| xiangqi.js `f9019ac` | BSD-2-Clause | 可在桌面用 Node 对照 FEN 和走法。实测开局三层节点数为 79,446，与 Pikafish 和悟空象棋的 79,666 有差异。若用于校验，应先定位差异，在 Android 应用中接入需要 JS 运行时或移植。[xiangqi.js](https://github.com/lengyanyu258/xiangqi.js/tree/f9019ac) |
| wukong-xiangqi `9ef8db7` | MIT | 可用于开发期对照走法树、研究 PGN 解析、开局库生成和出题工具。移动端直接运行需要 JS 桥接。棋谱与题库的数据来源应单独核验。[wukong-xiangqi](https://github.com/maksimKorzh/wukong-xiangqi/tree/9ef8db7) |
| xiangqiground `ce2a855` | GPL-3.0-or-later | 浏览器棋盘使用 TypeScript、DOM 和 CSS。未来如复用素材，须逐项核验素材来源和适用许可。[xiangqiground](https://github.com/west-shell/xiangqiground/tree/ce2a855) |
| Pikafish `9a3bab4f` | C++ 引擎 GPL-3.0 | 可作为后续引擎候选或开发期规则对照。移动端接入需要单独构建与桥接，分发前应核验具体 NNUE 权重的许可及取得方式。[Pikafish](https://github.com/official-pikafish/Pikafish/tree/9a3bab4f) |
