# Reference Applications

**Languages:** [English](#english) · [简体中文](#简体中文) · [繁體中文](#繁體中文)

---

# English

This directory holds the **factory applications** extracted from the test device — the hook targets and analysis references of this tool. The copyright of these applications belongs to their respective owners. They are for principle study and reverse analysis only; do not redistribute them or use them for any other purpose.

> **These binaries are not included in the Git repository** (to keep the repository lightweight, and because they are all third-party copyrighted files). They have been published via a GitHub Release: see [Reference Apps (2026-11-29)](https://github.com/ricklou2/oplus-wear-tool/releases/tag/reference-2026-11-29). The GMS package (`PrebuiltGmsCoreForClockworkWearable.apk`, about 113 MB) exceeds GitHub's 100 MB single-file push limit, so it has been uploaded as three split volumes; the merge method is given below. You can also extract them yourself from your own test device using the `adb` commands at the end.

## Getting the released reference applications

Download all files from the Release page above. The GMS package is split into three 50 MiB volumes and must first be merged back:

```bash
# Linux / macOS
cat PrebuiltGmsCoreForClockworkWearable.apk.part-* > PrebuiltGmsCoreForClockworkWearable.apk

# Windows (Command Prompt)
copy /b PrebuiltGmsCoreForClockworkWearable.apk.part-aa+PrebuiltGmsCoreForClockworkWearable.apk.part-ab+PrebuiltGmsCoreForClockworkWearable.apk.part-ac PrebuiltGmsCoreForClockworkWearable.apk
```

After merging, the MD5 of the GMS package should be `98289aadf8ab2be5bceb4c7c701d5f14`. The checksums (MD5) of each file:

| File | Size (bytes) | MD5 |
|---|---:|---|
| ClockworkSettings.apk | 10,344,460 | `dd0b08f2c3826cb091cc6eff2e4f3ff9` |
| ClockworkSystemUI.apk | 15,868,412 | `1a05a3f50689e09a9fc128db01f2b6f6` |
| HeyClockworkSysUi.apk | 17,060,814 | `cd1ab0a17851a4f130c3068475606e4f` |
| framework-res.apk | 22,481,979 | `91b5e0b546f4b8e31f3e060d6b8fa61a` |
| framework.jar | 39,570,401 | `8707eaf9739438ac987ff0908ed1885b` |
| PrebuiltGmsCoreForClockworkWearable.apk (after merge) | 118,128,253 | `98289aadf8ab2be5bceb4c7c701d5f14` |

## Application list and versions

| Directory | File | Package | Version name | Version code |
|---|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi.apk | com.oplus.wearable.sysui | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI.apk | com.google.android.apps.wearable.systemui | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings.apk | com.google.android.apps.wearable.settings | 14 | 34 |
| `com.google.android.gms` | PrebuiltGmsCoreForClockworkWearable.apk | com.google.android.gms | 25.24.31 (240304-772615181) | 252431082 |
| `android` | framework-res.apk | android (system resource package) | — | — |
| `framework` | framework.jar | system framework (including system service classes) | — | — |

## Correspondence with the tool's features

| Reference application | Related hooks |
|---|---|
| HeyClockworkSysUi.apk | Charging animation/sound, watch-face status icons (de.k), screen-off on wrist drop, low battery (bc.c) |
| ClockworkSystemUI.apk | Emergency call in the power menu, low battery (PowerUI) |
| ClockworkSettings.apk | High-volume warning (HeyHeadsetVolumeTipsActivity), hiding the update entry |
| PrebuiltGmsCoreForClockworkWearable.apk | System update interception (IntentOperation) |
| framework.jar | PowerManagerService / WindowManagerService / ActivityManagerService / ActivityTaskManagerService / RecoverySystem / UpdateEngine inside system_server |
| framework-res.apk | system resource reference |

## Extraction method

On a computer with the device connected and adb available, first query the install paths:

```
adb shell pm path com.oplus.wearable.sysui
adb shell pm path com.google.android.apps.wearable.systemui
adb shell pm path com.google.android.apps.wearable.settings
adb shell pm path com.google.android.gms
adb shell pm path android
```

Then use `adb pull` to extract the corresponding paths; extract the framework code separately:

```
adb pull /system/framework/framework.jar
```

> Note: the paths and versions above correspond to the test firmware **OPWWE231 A.190**. Paths or versions on other firmware may differ.

---

# 简体中文

本目录存放从测试设备提取的**原厂应用**，即本工具的 hook 目标与分析参考。这些应用的版权归各自所有者所有，仅用于原理学习与逆向分析，请勿传播或用于其他用途。

> **这些二进制文件不纳入 Git 仓库**（保持仓库轻量，且均为第三方版权文件）。它们已通过 GitHub Release 发布：见 [Reference Apps (2026-11-29)](https://github.com/ricklou2/oplus-wear-tool/releases/tag/reference-2026-11-29)。其中 GMS 包（`PrebuiltGmsCoreForClockworkWearable.apk`，约 113 MB）超过 GitHub 100 MB 的单文件推送限制，已分割为三个分卷上传，合并方法见下文。你也可以按文末的 `adb` 命令从自己的测试设备自行提取。

## 获取发布的参考应用

在上述 Release 页面下载全部文件。其中 GMS 包被分割为三个 50 MiB 分卷，需先合并还原：

```bash
# Linux / macOS
cat PrebuiltGmsCoreForClockworkWearable.apk.part-* > PrebuiltGmsCoreForClockworkWearable.apk

# Windows（命令提示符）
copy /b PrebuiltGmsCoreForClockworkWearable.apk.part-aa+PrebuiltGmsCoreForClockworkWearable.apk.part-ab+PrebuiltGmsCoreForClockworkWearable.apk.part-ac PrebuiltGmsCoreForClockworkWearable.apk
```

合并后 GMS 包的 MD5 应为 `98289aadf8ab2be5bceb4c7c701d5f14`。各文件校验值（MD5）：

| 文件 | 大小（字节） | MD5 |
|---|---:|---|
| ClockworkSettings.apk | 10,344,460 | `dd0b08f2c3826cb091cc6eff2e4f3ff9` |
| ClockworkSystemUI.apk | 15,868,412 | `1a05a3f50689e09a9fc128db01f2b6f6` |
| HeyClockworkSysUi.apk | 17,060,814 | `cd1ab0a17851a4f130c3068475606e4f` |
| framework-res.apk | 22,481,979 | `91b5e0b546f4b8e31f3e060d6b8fa61a` |
| framework.jar | 39,570,401 | `8707eaf9739438ac987ff0908ed1885b` |
| PrebuiltGmsCoreForClockworkWearable.apk（合并后） | 118,128,253 | `98289aadf8ab2be5bceb4c7c701d5f14` |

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

---

# 繁體中文

本目錄存放從測試裝置提取的**原廠應用**，即本工具的 hook 目標與分析參考。這些應用的版權歸各自所有者所有，僅用於原理學習與逆向分析，請勿傳播或用於其他用途。

> **這些二進位制檔案不納入 Git 倉庫**（保持倉庫輕量，且均為第三方版權檔案）。它們已透過 GitHub Release 釋出：見 [Reference Apps (2026-11-29)](https://github.com/ricklou2/oplus-wear-tool/releases/tag/reference-2026-11-29)。其中 GMS 包（`PrebuiltGmsCoreForClockworkWearable.apk`，約 113 MB）超過 GitHub 100 MB 的單檔案推送限制，已分割為三個分捲上傳，合併方法見下文。你也可以按文末的 `adb` 命令從自己的測試裝置自行提取。

## 獲取釋出的參考應用

在上述 Release 頁面下載全部檔案。其中 GMS 包被分割為三個 50 MiB 分卷，需先合併還原：

```bash
# Linux / macOS
cat PrebuiltGmsCoreForClockworkWearable.apk.part-* > PrebuiltGmsCoreForClockworkWearable.apk

# Windows（命令提示符）
copy /b PrebuiltGmsCoreForClockworkWearable.apk.part-aa+PrebuiltGmsCoreForClockworkWearable.apk.part-ab+PrebuiltGmsCoreForClockworkWearable.apk.part-ac PrebuiltGmsCoreForClockworkWearable.apk
```

合併後 GMS 包的 MD5 應為 `98289aadf8ab2be5bceb4c7c701d5f14`。各檔案校驗值（MD5）：

| 檔案 | 大小（位元組） | MD5 |
|---|---:|---|
| ClockworkSettings.apk | 10,344,460 | `dd0b08f2c3826cb091cc6eff2e4f3ff9` |
| ClockworkSystemUI.apk | 15,868,412 | `1a05a3f50689e09a9fc128db01f2b6f6` |
| HeyClockworkSysUi.apk | 17,060,814 | `cd1ab0a17851a4f130c3068475606e4f` |
| framework-res.apk | 22,481,979 | `91b5e0b546f4b8e31f3e060d6b8fa61a` |
| framework.jar | 39,570,401 | `8707eaf9739438ac987ff0908ed1885b` |
| PrebuiltGmsCoreForClockworkWearable.apk（合併後） | 118,128,253 | `98289aadf8ab2be5bceb4c7c701d5f14` |

## 應用清單與版本

| 目錄 | 檔案 | 包名 | 版本名 | 版本號 |
|---|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi.apk | com.oplus.wearable.sysui | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI.apk | com.google.android.apps.wearable.systemui | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings.apk | com.google.android.apps.wearable.settings | 14 | 34 |
| `com.google.android.gms` | PrebuiltGmsCoreForClockworkWearable.apk | com.google.android.gms | 25.24.31 (240304-772615181) | 252431082 |
| `android` | framework-res.apk | android（系統資源包） | — | — |
| `framework` | framework.jar | 系統框架（含系統服務類） | — | — |

## 與工具功能的對應關係

| 參考應用 | 相關 hook |
|---|---|
| HeyClockworkSysUi.apk | 充電動畫/聲音、錶盤狀態圖示（de.k）、垂手滅屏、低電量（bc.c） |
| ClockworkSystemUI.apk | 電源選單緊急呼叫、低電量（PowerUI） |
| ClockworkSettings.apk | 高音量提示（HeyHeadsetVolumeTipsActivity）、隱藏更新入口 |
| PrebuiltGmsCoreForClockworkWearable.apk | 系統更新攔截（IntentOperation） |
| framework.jar | system_server 內 PowerManagerService / WindowManagerService / ActivityManagerService / ActivityTaskManagerService / RecoverySystem / UpdateEngine |
| framework-res.apk | 系統資源參考 |

## 提取方法

在已連線裝置、可用 adb 的電腦上，先查詢安裝路徑：

```
adb shell pm path com.oplus.wearable.sysui
adb shell pm path com.google.android.apps.wearable.systemui
adb shell pm path com.google.android.apps.wearable.settings
adb shell pm path com.google.android.gms
adb shell pm path android
```

再用 `adb pull` 提取對應路徑；框架程式碼單獨提取：

```
adb pull /system/framework/framework.jar
```

> 注意：以上路徑與版本對應測試韌體 **OPWWE231 A.190**。其他韌體路徑或版本可能不同。
