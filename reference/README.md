# 参考应用

本目录存放从测试设备提取的**原厂应用**，即本工具的 hook 目标与分析参考。这些应用的版权归各自所有者所有，仅用于原理学习与逆向分析，请勿传播或用于其他用途。

> **这些二进制文件不包含在 Git 仓库中。** 其中 GMS 包（`PrebuiltGmsCoreForClockworkWearable.apk`，约 113 MB）单个文件就超过 GitHub 100 MB 的推送限制，且这些均为第三方版权文件。本仓库仅保留本说明文档；请按文末的 `adb` 命令从你自己的测试设备自行提取。

## 应用清单与版本

| 目录 | 文件 | 包名 | 版本名 | 版本号 |
|---|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi.apk | com.oplus.wearable.sysui | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI.apk | com.google.android.apps.wearable.systemui | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings.apk | com.google.android.apps.wearable.settings | 14 | 34 |
| `com.google.android.gms` | PrebuiltGmsCoreForClockworkWearable.apk | com.google.android.gms | 25.24.31 (240304-772615181) | 252431082 |
| `android` | framework-res.apk | android（系统资源包） | — | — |
| `framework` | framework.jar | 系统框架（含系统服务类） | — | — |

## 与工具功能的对应关系

| 参考应用 | 相关 hook |
|---|---|
| HeyClockworkSysUi.apk | 充电动画/声音、表盘状态图标（de.k）、垂手灭屏、低电量（bc.c） |
| ClockworkSystemUI.apk | 电源菜单紧急呼叫、低电量（PowerUI） |
| ClockworkSettings.apk | 高音量提示（HeyHeadsetVolumeTipsActivity）、隐藏更新入口 |
| PrebuiltGmsCoreForClockworkWearable.apk | 系统更新拦截（IntentOperation） |
| framework.jar | system_server 内 PowerManagerService / WindowManagerService / ActivityManagerService / ActivityTaskManagerService / RecoverySystem / UpdateEngine |
| framework-res.apk | 系统资源参考 |

## 提取方法

在已连接设备、可用 adb 的电脑上，先查询安装路径：

```
adb shell pm path com.oplus.wearable.sysui
adb shell pm path com.google.android.apps.wearable.systemui
adb shell pm path com.google.android.apps.wearable.settings
adb shell pm path com.google.android.gms
adb shell pm path android
```

再用 `adb pull` 提取对应路径；框架代码单独提取：

```
adb pull /system/framework/framework.jar
```

> 注意：以上路径与版本对应测试固件 **OPWWE231 A.190**。其他固件路径或版本可能不同。
