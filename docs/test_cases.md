# 原生 Android M1 测试记录

验证日期为 2026-12-07。构建为 `0.1.1+3`。在 `android/` 执行 `gradlew.bat :app:testReleaseUnitTest :app:assembleRelease`。

## JVM 自动化

10 项单元测试通过，覆盖 FEN、马腿、象眼、过河、炮架、照面、应将、困毙、将死、重复判和、局面不可变性、四道练习解答和语音文本映射。

开局合法着第 1、2、3 层为 44、1,920、79,666，与本地悟空象棋参考数据和公开 Pikafish 结果一致。[Pikafish 节点统计](https://talkchess.com/viewtopic.php?p=987792)

## 真机与 APK

测试设备为 Infinix X6878（Android 16）和 TECNO LK7k（Android 17）。通过 ADB 覆盖安装同签名 Flutter 试用包后冷启动，使用 Android 无障碍树核对落点、提示与回合。

| 场景 | Infinix X6878 | TECNO LK7k |
| --- | --- | --- |
| 覆盖安装和冷启动 | 通过 | 通过 |
| 马走日，拒绝非法着、取消预览、确认解答 | 通过 | 通过 |
| 炮隔子吃，红炮占据黑卒位置 | 通过 | 通过 |
| 挡住将军，拒绝未解将的走法 | 通过 | 通过 |
| 双人对弈，拖动红兵、确认并换到黑方 | 通过 | 通过 |

发布模式 APK 为 21,800 字节，低于 1 MB。其权限清单为空，APK 无按 ABI 分发的原生库。

## TTS 验收

两台手机的系统默认引擎均为 Google TTS，使用的离线音色为 `cmn-cn-x-ccc-local`，语速为 0.8。两台均记录了播放完成回调。可用 `adb -s <设备序列号> logcat -s QiyaTts:I` 检查音色和播放回调。

逐字试听验收覆盖车 jū、炮 pào、将 jiāng、帅 shuài、仕和士 shì、相和象 xiàng、兵 bīng、卒 zú。还需试听「将军」「应将」「困毙」「蹩马腿」「塞象眼」。其他 Android 系统引擎待测，iOS 验收记录随 Flutter 分支维护。
