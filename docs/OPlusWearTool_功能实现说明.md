# OPlus Wear Tool Implementation Notes

**Languages:** [English](#english) · [简体中文](#简体中文) · [繁體中文](#繁體中文)

---

# English

> Version: v2.58 (versionCode 69)
> Applicable device: OnePlus Watch 2 Global Version (model OPWWE231)
> This document explains the **implementation principles and steps** of each feature. It is for learning and research only; do not use it directly on a daily device.

---

## 1. Project Overview

OPlus Wear Tool is a single-APK Wear OS watch toolbox that plays two roles at once:

1. **A regular app (App UI)**: the settings interface on the watch. Every switch is off by default and takes effect only when turned on manually;
2. **An LSPosed module (Xposed)**: once the same APK is loaded by LSPosed, it hooks key methods inside system and app processes to achieve code-level feature interception.

Features that do not require changing code logic (DPI, screen timeout, file placeholders, etc.) are implemented directly through **root shell commands**; features that need to change system behavior (blocking screen-off, suppressing popups, disabling updates, etc.) are implemented through **LSPosed hooks**; turning off system logging is implemented through a dynamically generated **Magisk module**.

### 1.1 Design principles

- **Every switch is off by default** and does not proactively change any system behavior;
- The app and the module communicate through the system properties `persist.owt.*`. The hooks read the properties in real time when an event occurs, so toggling a switch needs neither re-enabling the module nor a reboot (except for the Magisk module);
- Stable, non-obfuscated class names are preferred for hooks to reduce the chance of breakage after a system OTA;
- Every fixed hook point has a runtime existence self-check (AUDIT) and writes to the module log when missing.

---

## 2. Test Environment and Scope

The project is tested and passing only on the following **single** hardware/software combination:

| Item | Information |
|---|---|
| Device | OnePlus Watch 2 Global Version |
| Model | OPWWE231 |
| System | Wear OS 5.0 (based on Android 14, SDK 34) |
| Firmware | OPWWE231_11_A.190 (A.190) |
| Build fingerprint | `OnePlus/OPWWE231/OPWWE231:14/AW2A.240903.001.A3.OPWWE231_11_A.190.260521/01:user/release-keys` |
| Root solution | Magisk 30.7 |
| Hook framework | LSPosed (Zygisk) |

Test versions of the reference applications (the hook targets):

| Package | Application | Version name | Version code |
|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings | 14 | 34 |
| `com.google.android.gms` | GMS (PrebuiltGmsCoreForClockworkWearable) | 25.24.31 (240304-772615181) | 252431082 |

> Class names, method signatures and property names may differ across firmware and app versions. The project is not guaranteed to work in other environments and must be re-decompiled and verified before porting.

---

## 3. Overall Architecture

### 3.1 Module composition

```
OPlus Wear Tool (single APK)
├── MainActivity (App UI)
│   ├── builds the switch/button UI
│   ├── runs root commands via su -c (instant effect)
│   ├── writes persist.owt.* via setprop to notify the module
│   └── local SharedPreferences (owt_config) saving switch states
├── MainHook (the LSPosed entry, IXposedHookLoadPackage)
│   ├── dispatches to the corresponding hook by loaded package name
│   ├── reads persist.owt.* at event time to decide whether to intercept
│   └── hook-point existence self-check (AUDIT)
└── the dynamically generated Magisk module logd_disable (turns off system logging)
```

### 3.2 Communication mechanism

- When the app toggles a switch it runs `setprop persist.owt.<key> 1` (or `0`);
- The in-module hooks read the property by reflectively calling `android.os.SystemProperties.get()`;
- For boolean features, `"1"` = intercept/turn off, `"0"` or missing = do nothing;
- The screen-cover behavior uses the three-state property `persist.owt.covermode` (0/1/2).

### 3.3 LSPosed scope

The scope is statically declared as `xposedscope` in `AndroidManifest.xml`, five entries in total:

| Scope package | Purpose |
|---|---|
| `com.oplus.wearable.sysui` | Charging animation/sound, watch-face icons, low battery (OPPO side) |
| `com.google.android.apps.wearable.systemui` | Power menu, low battery (Google side) |
| `com.google.android.apps.wearable.settings` | Volume tips, hiding the update entry |
| `com.google.android.gms` | Blocking system updates |
| `android` | Screen-off, broadcasts, window and Activity interception inside the system framework (system_server) |

---

## 4. Feature Implementation Details

The following follows the actual order in the App UI. Features marked **[root]** use shell commands, those marked **[Hook]** use LSPosed, and those marked **[Magisk]** use a Magisk module.

### 4.1 Keep screen on [root]

**Principle**: the system setting `Settings.System.SCREEN_OFF_TIMEOUT` (key `screen_off_timeout`, in milliseconds) determines how long after no operation the screen turns off. Writing a very large value is equivalent to never turning off.

**Implementation steps**:

- Turn the switch on:

```
settings put system screen_off_timeout 2147483647
```

- Turn the switch off, restoring 5 seconds:

```
settings put system screen_off_timeout 5000
```

- Read the real value when entering the UI to sync the switch:

```
settings get system screen_off_timeout
```

**Effect**: instant. This switch is the first item in the list, purely root-based and not going through Xposed.

> Note the distinction from 4.3 "Disable automatic watch-face return": this item controls **when the screen turns off** (the system table), while the latter controls **when the app returns to the watch face** (the global table); the two do not affect each other.

### 4.2 DPI density [root]

**Principle**: `wm density` overrides the display density, and the system recalculates the layout at the new density.

**Implementation steps**:

- Set a given density:

```
wm density 180
wm density 240
```

- Reset to default:

```
wm density reset
```

- Read the current value (`Override density` is the override, `Physical density` is the physical default):

```
wm density
```

**UI**: three equal-width horizontal buttons (180 / 240 / reset), with text above showing the current density. **Effect**: instant.

### 4.3 Disable automatic watch-face return [root]

**Principle**: the global setting `wear_activity_auto_resume_timeout_ms` controls how long the watch stays on a third-party app's interface before automatically returning to the watch face; writing a very large value disables the automatic return.

**Implementation steps**:

- Disable (turn on):

```
settings put global wear_activity_auto_resume_timeout_ms 2147483647
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

- Restore 5 seconds (turn off):

```
settings put global wear_activity_auto_resume_timeout_ms 5000
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

**Effect**: instant. The second setting marks the value as user-set, preventing the system from overwriting it automatically.

### 4.4 Disable watch-face status icons [Hook]

**Principle**: the "Bluetooth off" and "phone not connected" status icons on the watch face are shown by the method `c(de.j, boolean)` of the obfuscated class `de.k`; the icon types are defined in the static fields `A` (Bluetooth) and `r` (phone connection) of `de.j`.

**Implementation steps**:

1. Reflectively obtain the icon objects corresponding to the static fields `r`, `A` of `de.j`;
2. Hook `beforeHookedMethod` of `de.k.c(de.j, boolean)`;
3. When the property `persist.owt.faceicons=1` and the icon to be shown is one of the two above, change the second parameter (whether to show) to `false`.

**Effect**: instant. This hook relies on obfuscated names and needs re-decompilation after a system OTA.

### 4.5 Disable automatic screen-off on wrist drop [Hook]

**Principle**: the screen-off triggered by dropping the wrist ultimately calls the sleep method of `PowerManagerService`; on this firmware the reason code `reason=1` means wrist drop.

**Implementation steps**:

1. Reflectively enumerate every method whose name contains `sleep` in `com.android.server.power.PowerManagerService` (the method signatures on this OPPO firmware differ from AOSP, so the real overloads are discovered dynamically);
2. Hook each one and parse the reason in the arguments in `beforeHookedMethod`;
3. When `persist.owt.wristoff=1` and `reason==1`, call `param.setResult(null)` to skip this screen-off;
4. Other paths such as raise-to-wake are unaffected.

**Effect**: instant.

### 4.6 Disable charging animation [Hook]

**Principle**: on this firmware the charging animation is a **system window** titled `SysUI.Charging`, added directly by system_server; meanwhile the charging screen reads its switch through `SharedPreferences` and keeps the screen on via `View.setKeepScreenOn(true)`. Three layers of interception ensure it is complete:

**Implementation steps**:

1. **Preferences layer**: Hook `SharedPreferencesImpl.getBoolean`, returning `false` when the key is `com.google.android.clockwork.sysui.charging.ENABLE_CHARGING_EXPERIENCE` and `persist.owt.charginganim=1`;
2. **Window layer (fallback)**: Hook every `WindowManagerService` method containing `addWindow`, walk the `WindowManager.LayoutParams` in the arguments, and `setResult(0)` to block the add when the title contains `SysUI.Charging`;
3. **Keep-screen-on layer**: Hook `View.setKeepScreenOn`, intercepting a `true` call on the charging screen (an Activity whose Context contains `SysUiActivity`), so the screen does not stay on after the animation window is blocked.

**Effect**: instant.

### 4.7 Disable charging sound [Hook]

**Principle**: whether the charging sound plays is read through `SharedPreferences.getBoolean`.

**Implementation steps**:

1. Hook `SharedPreferencesImpl.getBoolean`;
2. When `persist.owt.chargingsound=1` and the key is `should_play_charging_sound`, `wear_charging_sounds_enabled` or `pref_chargingSounds`, return `false`.

**Effect**: instant.

### 4.8 Disable headphone high-volume warning [Hook]

**Principle**: the high-volume warning on this firmware is the OPPO-customized Activity `HeyHeadsetVolumeTipsActivity` (the AOSP SafetyWarningDialog does not exist in this version), running in the settings process.

**Implementation steps**:

1. Hook `com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity.onCreate`;
2. When `persist.owt.volwarn=1`, call `finish()` directly in `afterHookedMethod` to close the Activity.

**Effect**: instant.

### 4.9 Disable low-battery popups [Hook]

**Principle**: the low-battery warning has one chain on the Google side and one on the OPPO side, intercepted separately.

**Steps (Google side, ClockworkSystemUI)**:

1. Hook `com.android.systemui.power.PowerUI.maybeShowHybridWarning(BatteryStateSnapshot, BatteryStateSnapshot)`, calling `setResult(null)` when the property is on;
2. Hook the corresponding `shouldShowLowBatteryWarning`, returning `false` as a fallback.

**Steps (OPPO side, HeyClockworkSysUi)**:

3. Hook the method `e()` of the obfuscated class `bc.c`, calling `setResult(null)` when the property is on.

**Effect**: instant.

### 4.10 Remove emergency calls from the power-key menu [Hook]

**Principle**: each power-menu item is added through `WearGlobalActionsProvider.addAction(holder, action)`; emergency items (emergency call, dialer, SOS, emergency info) all inherit from the inner class `EmergencyAction`.

**Implementation steps**:

1. Locate the `WearGlobalActionsProvider$EmergencyAction` base class;
2. Hook `WearGlobalActionsProvider.addAction`;
3. When `persist.owt.poweremergency=1`, walk the parent-class chain of the second argument; if it inherits from `EmergencyAction`, call `setResult(null)` to skip the add, while keeping the other menu items.

**Effect**: instant.

### 4.11 Screen-cover behavior (three states) [Hook]

**Principle**: the palm-cover signal (raised by the BES2700/MCU) enters Android through three independent, nearly simultaneous channels:

- a `COVER`-related broadcast (`HAND_COVER` / `COVER_HAND_COMPLETE`);
- a direct `goToSleep` with reason code `reason=6`;
- an `ACTION_MAIN` / `CATEGORY_HOME` intent received by the launcher (returning home).

Once any cover signal is seen, a **2.5-second "cover window"** is opened, used to distinguish "cover-triggered home return" from "normal-key home return". The three states are controlled by the property `persist.owt.covermode`:

| Mode | Value | Screen-off (reason=6) | Cover broadcast | Home return |
|---|---|---|---|---|
| None | 0 | Blocked | Blocked | Blocked |
| Screen off | 1 | Allowed | Allowed | Blocked |
| Screen off + home return | 2 | Allowed | Allowed | Allowed |

**Implementation steps**:

1. **Screen-off hook** (PowerManagerService sleep): when `reason==6`, first `markCover()` to open the window; only mode 0 calls `setResult(null)` to block the screen-off, modes 1/2 allow it;
2. **Broadcast hook** (ActivityManagerService methods containing `broadcastIntent`): match Actions containing `COVER`, first `markCover()`; only mode 0 swallows the broadcast;
3. **Home-return hook** (ActivityTaskManagerService methods containing `startActivity`): inside the cover window and when the intent is HOME, modes 0/1 block (`coverMode() < 2`), mode 2 allows.

**Default strategy**: when the property is missing or unrecognized, always use mode 2 — fully allowed and equal to the original system behavior, ensuring the system is unchanged by default.

**UI**: three equal-width horizontal buttons like the DPI ones (none / screen off / screen off + home return), with the selected item highlighted blue and long labels using a smaller centered font. **Effect**: instant.

### 4.12 Disable system updates [Hook]

**Principle**: the GMS update module runs in a Chimera container; the Services/Activities declared in the manifest are empty shells (the real logic is in obfuscated state-machine classes), so hooking their lifecycle directly cannot trigger. Three stable, non-obfuscated targets are used instead:

**Implementation steps**:

1. **Upstream execution units (A)**: Hook `onHandleIntent(Intent)` of the six non-obfuscated `IntentOperation` classes, calling `setResult(null)` when the property is on:
   - `InstallationIntentOperation`
   - `InstallationEventIntentOperation`
   - `StatusChangeIntentOperation`
   - `ReceiverIntentOperation`
   - `PersistentListenerReceiverIntentOperation`
   - `UpdateReminderDialogIntentOperation`
2. **Framework landing fallback (B)**: Hook the install/apply methods of `android.os.RecoverySystem` (`installPackage`, `processPackage`, `verifyPackage`, `prepareForUnattendedUpdate`, `rebootAndApply`, `rebootWipeAb`, `scheduleUpdateOnBoot`) and `applyPayload`, `setShouldSwitchSlotOnReboot` of `android.os.UpdateEngine`, blocking when the property is on; revocation-type methods are intentionally allowed;
3. **Notification suppression (C)**: Hook `NotificationManager.notify`, swallowing the notification when the tag, channel ID or title/body contains `update`, `ota`, or `更新`.

**Additional**: Hook `MainSettingsFragment.onCreatePreferences` in the settings process, calling `removePreference("pref_systemUpdate")` in the `after` stage to hide the system-update entry in settings.

**Effect**: instant.

### 4.13 Lock the update directory (placeholder files) [root]

**Principle**: create immutable empty placeholder files at the OTA download targets and make the directories read-only, so the update package cannot be written.

**Steps (turn on)**, all joined with semicolons so a single failing step does not stop the rest:

1. First `stat` to save the original permissions of the two directories;
2. Restore the directories to writable, remove the immutable mark on existing files and delete old files (including a possibly downloaded real package);
3. Create empty placeholder files, set them to read-only 444 and add the immutable mark;
4. Finally set the two directories to 555 read-only:

```
mkdir -p /data/ota_package /data/ota
chmod <original permissions> /data/ota_package
chmod <original permissions> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
touch /cache/update.zip /data/ota_package/update.zip
chmod 444 /cache/update.zip /data/ota_package/update.zip
chattr +i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
chmod 555 /data/ota_package /data/ota
```

**Steps (turn off)**: first restore the directories to writable (otherwise files inside a 555 directory cannot be deleted), then remove immutable and delete the placeholder files:

```
chmod <original permissions> /data/ota_package
chmod <original permissions> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
```

**Effect**: instant. `/cache` is ext4 and `/data` is f2fs; both support `chattr` immutable.

### 4.14 Turn off system logging (disable logd) [Magisk]

**Principle**: `logd` is the system log daemon, started by init through `/system/etc/init/logd.rc`. Replacing `/system/bin/logd` directly with an empty file makes the process exit repeatedly and hit init's crash-restart threshold (more than 4 exits within 4 minutes triggers a reboot); overriding `logd.rc` does not work because rc parsing happens earlier than Magisk magic mount.

The final solution dynamically generates the Magisk module **logd_disable**, using a combination of "an empty executable fallback + a boot script that actively stops the service".

**Module structure**:

```
/data/adb/modules/logd_disable/
├── module.prop              # module information
├── system/bin/logd          # an empty file (755), overriding the original via magic mount
└── post-fs-data.sh          # runs "stop logd" at boot
```

**Implementation steps**:

1. When the switch is turned on, the app writes the complete module via root (`module.prop`, an empty `system/bin/logd`, and `post-fs-data.sh` containing `stop logd`) and removes the `disable` mark;
2. When the switch is turned off, create a `disable` mark in the module directory;
3. After a reboot Magisk decides whether to load by the mark; the switch state is synced via "the module directory exists and has no disable mark".

**Effect**: takes effect after a reboot. In testing the logd process disappears after enabling and the system runs normally with no reboot loop.

---

## 5. Configuration Channel Summary

### 5.1 Boolean properties (`"1"` = active, `"0"`/missing = off)

| Property | Corresponding feature |
|---|---|
| `persist.owt.charginganim` | Disable charging animation |
| `persist.owt.chargingsound` | Disable charging sound |
| `persist.owt.faceicons` | Disable watch-face status icons |
| `persist.owt.wristoff` | Disable screen-off on wrist drop |
| `persist.owt.volwarn` | Disable headphone high-volume warning |
| `persist.owt.lowbattery` | Disable low-battery popups |
| `persist.owt.poweremergency` | Remove emergency calls from the power menu |
| `persist.owt.updateblock` | Disable system updates |

### 5.2 Three-state property

| Property | Values |
|---|---|
| `persist.owt.covermode` | 0 = none, 1 = screen off, 2 = screen off + home return (default) |

### 5.3 Non-property settings

| Table | Key | Purpose |
|---|---|---|
| system | `screen_off_timeout` | Screen-off timeout (keep screen on) |
| global | `wear_activity_auto_resume_timeout_ms` | Automatic watch-face return timeout |
| global | `wear_activity_auto_resume_timeout_set_by_user` | Marks the user has set it |

### 5.4 Files and module marks

| Path | Meaning |
|---|---|
| `/cache/update.zip`, `/data/ota_package/update.zip` | OTA placeholder files |
| `/data/adb/modules/logd_disable/` | The logd-disable module directory |
| `/data/adb/modules/logd_disable/disable` | The module-disable mark |

---

## 6. Build and Verification

### 6.1 Build

There is no Gradle environment; the manual build chain uses `build.sh` (JDK + Android build-tools + the android-34 platform):

```
bash build.sh
```

The build script completes in order: compile the Xposed stubs → aapt2 compile resources → link to produce the base APK and R.java → javac compile the app and module → d8 produce the dex → package → zipalign → apksigner sign, producing `OPlusWearTool.apk`.

### 6.2 Verification items

- Version info: `aapt2 dump badging` to check versionCode/versionName;
- Signing: `apksigner verify` to confirm a valid signature (the same signature allows silent upgrades);
- Strings: check whether the dex contains the key commands and property names;
- Resources: `aapt2 dump resources` to check the new strings;
- Runtime self-check: look for `AUDIT OK` in the module log, with missing items marked `AUDIT MISSING`.

### 6.3 Module log location

```
/data/adb/lspd/log/modules_*.log
```

---

## 7. Known Limitations and Risks

- Features relying on obfuscated class names (watch-face icons `de.k`, low battery `bc.c`, etc.) may break after a system OTA and need re-decompilation;
- The hooks are based on the real method signatures of the firmware above; the signatures may change after a firmware update;
- Locking the update directory deletes existing files at the placeholder locations, a destructive operation;
- The Magisk module (logd) needs a reboot to switch state;
- After disabling logd the system log is unavailable, reducing troubleshooting information when problems occur;
- The project is not tested on other devices, firmware or app versions and compatibility/stability is not guaranteed.

---

## 8. Disclaimer

The project is tested and passing only on the **OnePlus Watch 2 Global Version (OPWWE231), Wear OS 5.0, firmware A.190 and the specific reference app versions above**, and is **for learning and researching underlying principles only; do not use it directly on a daily device**.

Modifying system behavior, obtaining root and disabling system components may cause device instability, malfunction or even data loss. The author is not responsible for any direct or indirect loss. Use it only after fully understanding the consequences and accepting the risks yourself.

---

# 简体中文

> 版本：v2.58（versionCode 69）
> 适用设备：OnePlus Watch 2 全球版（型号 OPWWE231）
> 本文档用于说明各功能的**实现原理与步骤**，仅供学习研究，请勿直接在日常设备上使用。

---

## 1. 项目概述

OPlus Wear Tool 是一个单 APK 的 Wear OS 手表工具箱，同时承担两个角色：

1. **普通应用（App UI）**：手表上的设置界面，所有开关默认关闭，用户手动打开才生效；
2. **LSPosed 模块（Xposed）**：同一个 APK 被 LSPosed 加载后，在系统和应用进程内 hook 关键方法，实现代码级别的功能拦截。

部分不需要修改代码逻辑的功能（DPI、屏幕超时、文件占位等）直接通过 **root shell 命令**实现；需要改变系统行为的功能（拦截灭屏、屏蔽弹窗、禁用更新等）通过 **LSPosed hook** 实现；关闭系统日志通过动态生成的 **Magisk 模块**实现。

### 1.1 设计原则

- **所有开关默认关闭**，不主动改动任何系统行为；
- App 与模块之间通过系统属性 `persist.owt.*` 通信，hook 在**事件发生时实时读取属性**，因此切换开关无需重新启用模块或重启（Magisk 模块除外）；
- 优先 hook 稳定的非混淆类名，减少系统 OTA 后失效的概率；
- 每个固定 hook 点都有运行时存在性自检（AUDIT），缺失时写入模块日志。

---

## 2. 测试环境与适用范围

本项目仅在以下**唯一**软硬件组合上测试通过：

| 项目 | 信息 |
|---|---|
| 设备 | OnePlus Watch 2 全球版（Global Version） |
| 型号 | OPWWE231 |
| 系统 | Wear OS 5.0（基于 Android 14，SDK 34） |
| 固件版本 | OPWWE231_11_A.190（A.190） |
| Build 指纹 | `OnePlus/OPWWE231/OPWWE231:14/AW2A.240903.001.A3.OPWWE231_11_A.190.260521/01:user/release-keys` |
| Root 方案 | Magisk 30.7 |
| Hook 框架 | LSPosed（Zygisk） |

参考应用（即 hook 目标）的测试版本：

| 包名 | 应用 | 版本名 | 版本号 |
|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings | 14 | 34 |
| `com.google.android.gms` | GMS（PrebuiltGmsCoreForClockworkWearable） | 25.24.31 (240304-772615181) | 252431082 |

> 不同固件、不同应用版本的类名、方法签名、属性名可能不同，本项目不保证在其他环境可用，移植前必须重新反编译核对。

---

## 3. 整体架构

### 3.1 模块组成

```
OPlus Wear Tool（单 APK）
├── MainActivity（App 界面）
│   ├── 构建开关/按钮 UI
│   ├── 通过 su -c 执行 root 命令（即时生效）
│   ├── 通过 setprop 写入 persist.owt.* 通知模块
│   └── 本地 SharedPreferences（owt_config）保存开关状态
├── MainHook（LSPosed 入口，IXposedHookLoadPackage）
│   ├── 按加载的包名分发到对应 hook
│   ├── 事件时读取 persist.owt.* 决定是否拦截
│   └── hook 点存在性自检（AUDIT）
└── 动态生成的 Magisk 模块 logd_disable（关闭系统日志）
```

### 3.2 通信机制

- App 切换开关时执行 `setprop persist.owt.<key> 1`（或 `0`）；
- 模块内 hook 通过反射调用 `android.os.SystemProperties.get()` 读取属性；
- 布尔型功能约定 `"1"` = 拦截/关闭，`"0"` 或缺失 = 不处理；
- 屏幕遮盖行为使用三态属性 `persist.owt.covermode`（0/1/2）。

### 3.3 LSPosed 作用域

作用域在 `AndroidManifest.xml` 中以 `xposedscope` 静态声明，共 5 个：

| 作用域包名 | 用途 |
|---|---|
| `com.oplus.wearable.sysui` | 充电动画/声音、表盘图标、低电量（OPPO 侧） |
| `com.google.android.apps.wearable.systemui` | 电源菜单、低电量（Google 侧） |
| `com.google.android.apps.wearable.settings` | 音量提示、隐藏更新入口 |
| `com.google.android.gms` | 系统更新阻断 |
| `android` | 系统框架（system_server）内的灭屏、广播、窗口、Activity 拦截 |

---

## 4. 功能实现详解

以下按 App 界面中的实际顺序说明。标注 **[root]** 的功能使用 shell 命令，标注 **[Hook]** 的功能使用 LSPosed，标注 **[Magisk]** 的使用 Magisk 模块。

### 4.1 屏幕常亮 [root]

**原理**：系统设置 `Settings.System.SCREEN_OFF_TIMEOUT`（键名 `screen_off_timeout`，单位毫秒）决定无操作后多久灭屏。写入极大值即等效永不灭屏。

**实现步骤**：

- 打开开关：

```
settings put system screen_off_timeout 2147483647
```

- 关闭开关，恢复 5 秒：

```
settings put system screen_off_timeout 5000
```

- 进入界面时读取真实值同步开关：

```
settings get system screen_off_timeout
```

**生效方式**：即时。该开关位于列表第一项，纯 root 实现，不经过 Xposed。

> 注意与 4.3「禁用表盘自动返回」区分：本项控制**何时灭屏**（system 表），后者控制**何时从应用返回表盘**（global 表），两者互不影响。

### 4.2 DPI 密度 [root]

**原理**：通过 `wm density` 覆盖显示密度，系统会按新密度重新计算布局。

**实现步骤**：

- 设置指定密度：

```
wm density 180
wm density 240
```

- 复位为默认：

```
wm density reset
```

- 读取当前值（`Override density` 为覆盖值，`Physical density` 为物理默认值）：

```
wm density
```

**UI**：三个等宽横向按钮（180 / 240 / 复位），上方文本显示当前密度。**生效方式**：即时。

### 4.3 禁用表盘自动返回 [root]

**原理**：全局设置 `wear_activity_auto_resume_timeout_ms` 控制在第三方应用界面停留多久后自动返回表盘，写入极大值即禁用自动返回。

**实现步骤**：

- 禁用（打开）：

```
settings put global wear_activity_auto_resume_timeout_ms 2147483647
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

- 恢复 5 秒（关闭）：

```
settings put global wear_activity_auto_resume_timeout_ms 5000
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

**生效方式**：即时。第二个设置项标记该值由用户设定，避免系统自动覆盖。

### 4.4 禁用表盘状态图标 [Hook]

**原理**：表盘上的「蓝牙未开启」「手机未连接」状态图标由混淆类 `de.k` 的方法 `c(de.j, boolean)` 控制显示，图标类型定义在 `de.j` 的静态字段 `A`（蓝牙）和 `r`（手机连接）。

**实现步骤**：

1. 反射获取 `de.j` 的静态字段 `r`、`A` 对应的图标对象；
2. Hook `de.k.c(de.j, boolean)` 的 `beforeHookedMethod`；
3. 当属性 `persist.owt.faceicons=1`、且本次要显示的图标是上述两者时，把第二个参数（是否显示）改为 `false`。

**生效方式**：即时。该 hook 依赖混淆名，系统 OTA 后需重新反编译定位。

### 4.5 禁用垂手自动灭屏 [Hook]

**原理**：垂手（放下手腕）触发的灭屏最终调用 `PowerManagerService` 的 sleep 方法，在本固件上灭屏原因码 `reason=1` 表示垂手。

**实现步骤**：

1. 反射枚举 `com.android.server.power.PowerManagerService` 中所有名称含 `sleep` 的方法（本 OPPO 固件方法签名与 AOSP 不同，故动态发现真实重载）；
2. 逐一 Hook，在 `beforeHookedMethod` 解析参数中的 reason；
3. 当 `persist.owt.wristoff=1` 且 `reason==1` 时，`param.setResult(null)` 跳过本次灭屏；
4. 抬手亮屏等其他路径不受影响。

**生效方式**：即时。

### 4.6 禁用充电动画 [Hook]

**原理**：充电动画在本固件上是标题为 `SysUI.Charging` 的**系统窗口**，由 system_server 直接添加；同时充电界面通过 `SharedPreferences` 读取开关，并通过 `View.setKeepScreenOn(true)` 保持屏幕常亮。采用三层拦截确保彻底：

**实现步骤**：

1. **偏好层**：Hook `SharedPreferencesImpl.getBoolean`，当键为 `com.google.android.clockwork.sysui.charging.ENABLE_CHARGING_EXPERIENCE` 且 `persist.owt.charginganim=1` 时返回 `false`；
2. **窗口层（兜底）**：Hook `WindowManagerService` 所有含 `addWindow` 的方法，遍历参数中的 `WindowManager.LayoutParams`，标题含 `SysUI.Charging` 时 `setResult(0)` 阻止添加；
3. **常亮层**：Hook `View.setKeepScreenOn`，对充电界面（Context 为含 `SysUiActivity` 的 Activity）的 `true` 调用予以拦截，避免动画窗口被拦后仍不灭屏。

**生效方式**：即时。

### 4.7 禁用充电声音 [Hook]

**原理**：是否播放充电声音通过 `SharedPreferences.getBoolean` 读取。

**实现步骤**：

1. Hook `SharedPreferencesImpl.getBoolean`；
2. 当 `persist.owt.chargingsound=1` 且键名为 `should_play_charging_sound`、`wear_charging_sounds_enabled` 或 `pref_chargingSounds` 时，返回 `false`。

**生效方式**：即时。

### 4.8 禁用耳机高音量警告 [Hook]

**原理**：本固件的高音量警告是 OPPO 定制的 Activity `HeyHeadsetVolumeTipsActivity`（AOSP 的 SafetyWarningDialog 在该版本不存在），运行在设置进程。

**实现步骤**：

1. Hook `com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity.onCreate`；
2. 当 `persist.owt.volwarn=1` 时，在 `afterHookedMethod` 直接调用 `finish()` 关闭该 Activity。

**生效方式**：即时。

### 4.9 禁用低电量弹窗 [Hook]

**原理**：低电量警告在 Google 侧与 OPPO 侧各有一条链路，分别拦截。

**实现步骤（Google 侧，ClockworkSystemUI）**：

1. Hook `com.android.systemui.power.PowerUI.maybeShowHybridWarning(BatteryStateSnapshot, BatteryStateSnapshot)`，属性开启时 `setResult(null)`；
2. Hook 同类型的 `shouldShowLowBatteryWarning`，返回 `false` 作为兜底。

**实现步骤（OPPO 侧，HeyClockworkSysUi）**：

3. Hook 混淆类 `bc.c` 的方法 `e()`，属性开启时 `setResult(null)`。

**生效方式**：即时。

### 4.10 移除电源键菜单中的紧急呼叫 [Hook]

**原理**：电源菜单的每一项通过 `WearGlobalActionsProvider.addAction(holder, action)` 添加，紧急类项目（紧急呼叫、拨号、SOS、紧急信息）均继承自内部类 `EmergencyAction`。

**实现步骤**：

1. 定位 `WearGlobalActionsProvider$EmergencyAction` 基类；
2. Hook `WearGlobalActionsProvider.addAction`；
3. 当 `persist.owt.poweremergency=1` 时，遍历第二个参数的父类链，若其继承自 `EmergencyAction` 则 `setResult(null)` 跳过添加，其余菜单项保留。

**生效方式**：即时。

### 4.11 屏幕遮盖行为（三态）[Hook]

**原理**：手掌遮盖屏幕的信号（BES2700/MCU 发起）通过三条相互独立、几乎同时到达的通道进入 Android：

- 一条 `COVER` 相关广播（`HAND_COVER` / `COVER_HAND_COMPLETE`）；
- 一次直接的 `goToSleep`，原因码 `reason=6`；
- 启动器收到的 `ACTION_MAIN` / `CATEGORY_HOME` 意图（回主页）。

一旦看到任意遮盖信号，就开启一个 **2.5 秒的「遮盖窗口」**，用窗口来区分「遮盖触发的回主页」和「正常按键回主页」。三态由属性 `persist.owt.covermode` 控制：

| 模式 | 值 | 灭屏（reason=6） | 遮盖广播 | 回主页 |
|---|---|---|---|---|
| 无 | 0 | 拦截 | 拦截 | 拦截 |
| 灭屏 | 1 | 放行 | 放行 | 拦截 |
| 灭屏+回主页 | 2 | 放行 | 放行 | 放行 |

**实现步骤**：

1. **灭屏 Hook**（`PowerManagerService` sleep）：当 `reason==6` 时先 `markCover()` 打开窗口；模式 0 才 `setResult(null)` 拦截灭屏，模式 1/2 放行；
2. **广播 Hook**（`ActivityManagerService` 含 `broadcastIntent` 的方法）：匹配含 `COVER` 的 Action，先 `markCover()`；仅模式 0 吞掉广播；
3. **回主页 Hook**（`ActivityTaskManagerService` 含 `startActivity` 的方法）：在遮盖窗口内、且意图为 HOME 时，模式 0/1 拦截（`coverMode() < 2`），模式 2 放行。

**缺省策略**：属性缺失或无法识别时一律按模式 2 处理，即完全放行、等同系统原始行为，保证默认不改变系统。

**UI**：与 DPI 同款的三个等宽横向按钮（无 / 灭屏 / 灭屏+回主页），选中项蓝色高亮，长标签使用更小字号并居中。**生效方式**：即时。

### 4.12 禁用系统更新 [Hook]

**原理**：GMS 更新模块运行在 Chimera 容器中，清单里声明的 Service/Activity 都是空壳（真实逻辑在混淆的状态机类），直接 hook 其生命周期无法触发。因此改用三层稳定、非混淆的目标：

**实现步骤**：

1. **上游执行单元（A）**：Hook 6 个非混淆 `IntentOperation` 的 `onHandleIntent(Intent)`，属性开启时 `setResult(null)`：
   - `InstallationIntentOperation`
   - `InstallationEventIntentOperation`
   - `StatusChangeIntentOperation`
   - `ReceiverIntentOperation`
   - `PersistentListenerReceiverIntentOperation`
   - `UpdateReminderDialogIntentOperation`
2. **框架落地兜底（B）**：Hook `android.os.RecoverySystem` 的安装/应用类方法（`installPackage`、`processPackage`、`verifyPackage`、`prepareForUnattendedUpdate`、`rebootAndApply`、`rebootWipeAb`、`scheduleUpdateOnBoot`）以及 `android.os.UpdateEngine` 的 `applyPayload`、`setShouldSwitchSlotOnReboot`，属性开启时拦截；撤销类方法有意放行；
3. **通知屏蔽（C）**：Hook `NotificationManager.notify`，当 tag、渠道 ID 或标题/正文含 `update`、`ota`、`更新` 时吞掉通知。

**附加**：在设置进程 Hook `MainSettingsFragment.onCreatePreferences`，`after` 阶段 `removePreference("pref_systemUpdate")` 隐藏设置中的系统更新入口。

**生效方式**：即时。

### 4.13 锁定更新目录（占位文件）[root]

**原理**：在 OTA 下载目标位置创建不可变的空占位文件，并把目录改为只读，使更新包无法写入。

**实现步骤（打开）**，所有步骤用分号连接，避免单步失败导致后续不执行：

1. 先 `stat` 保存两个目录的原始权限；
2. 恢复目录可写、移除已有文件的 immutable 标记并删除旧文件（含可能已下载的真实包）；
3. 创建空占位文件、设为只读 444、加 immutable 标记；
4. 最后把两个目录设为 555 只读：

```
mkdir -p /data/ota_package /data/ota
chmod <原始权限> /data/ota_package
chmod <原始权限> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
touch /cache/update.zip /data/ota_package/update.zip
chmod 444 /cache/update.zip /data/ota_package/update.zip
chattr +i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
chmod 555 /data/ota_package /data/ota
```

**实现步骤（关闭）**：先恢复目录可写（否则 555 目录内无法删除文件），再解除 immutable 并删除占位文件：

```
chmod <原始权限> /data/ota_package
chmod <原始权限> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
```

**生效方式**：即时。`/cache` 为 ext4、`/data` 为 f2fs，均支持 `chattr` immutable。

### 4.14 关闭系统日志（禁用 logd）[Magisk]

**原理**：`logd` 是系统日志守护进程，由 init 通过 `/system/etc/init/logd.rc` 启动。直接把 `/system/bin/logd` 替换为空白文件会导致进程反复退出、触发 init 的崩溃重启阈值（4 分钟内退出超过 4 次即重启）；覆盖 `logd.rc` 又因 rc 解析早于 Magisk magic mount 而不生效。

最终方案是动态生成 Magisk 模块 **logd_disable**，用「空白可执行文件兜底 + 启动脚本主动停服」组合实现。

**模块结构**：

```
/data/adb/modules/logd_disable/
├── module.prop              # 模块信息
├── system/bin/logd          # 空白文件（755），magic mount 覆盖原文件
└── post-fs-data.sh          # 开机执行 "stop logd"
```

**实现步骤**：

1. 打开开关时，App 通过 root 写入完整模块（`module.prop`、空白 `system/bin/logd`、含 `stop logd` 的 `post-fs-data.sh`），并删除 `disable` 标记；
2. 关闭开关时，在模块目录创建 `disable` 标记；
3. 重启后 Magisk 按标记决定是否加载；开关状态通过「模块目录存在且无 disable 标记」同步。

**生效方式**：重启后生效。实测启用后 logd 进程消失、系统正常运行无重启循环。

---

## 5. 配置通道汇总

### 5.1 布尔属性（`"1"` = 生效，`"0"`/缺失 = 关闭）

| 属性 | 对应功能 |
|---|---|
| `persist.owt.charginganim` | 禁用充电动画 |
| `persist.owt.chargingsound` | 禁用充电声音 |
| `persist.owt.faceicons` | 禁用表盘状态图标 |
| `persist.owt.wristoff` | 禁用垂手灭屏 |
| `persist.owt.volwarn` | 禁用耳机高音量警告 |
| `persist.owt.lowbattery` | 禁用低电量弹窗 |
| `persist.owt.poweremergency` | 移除电源菜单紧急呼叫 |
| `persist.owt.updateblock` | 禁用系统更新 |

### 5.2 三态属性

| 属性 | 取值 |
|---|---|
| `persist.owt.covermode` | 0 = 无，1 = 灭屏，2 = 灭屏+回主页（默认） |

### 5.3 非属性设置项

| 表 | 键 | 用途 |
|---|---|---|
| system | `screen_off_timeout` | 屏幕灭屏超时（屏幕常亮） |
| global | `wear_activity_auto_resume_timeout_ms` | 表盘自动返回超时 |
| global | `wear_activity_auto_resume_timeout_set_by_user` | 标记用户已设定 |

### 5.4 文件与模块标记

| 路径 | 含义 |
|---|---|
| `/cache/update.zip`、`/data/ota_package/update.zip` | OTA 占位文件 |
| `/data/adb/modules/logd_disable/` | logd 禁用模块目录 |
| `/data/adb/modules/logd_disable/disable` | 模块禁用标记 |

---

## 6. 构建与验证

### 6.1 构建

无 Gradle 环境，使用 `build.sh` 手工构建链路（JDK + Android build-tools + android-34 平台）：

```
bash build.sh
```

构建脚本依次完成：编译 Xposed 桩 → aapt2 编译资源 → 链接生成基础 APK 与 R.java → javac 编译应用与模块 → d8 生成 dex → 打包 → zipalign 对齐 → apksigner 签名，产出 `OPlusWearTool.apk`。

### 6.2 验证项

- 版本信息：`aapt2 dump badging` 核对 versionCode/versionName；
- 签名：`apksigner verify` 确认签名有效（同签名可静默升级）；
- 字符串：检查 dex 内是否包含关键命令与属性名；
- 资源：`aapt2 dump resources` 核对新增字符串；
- 运行时自检：模块日志中查看 `AUDIT OK`，缺失项以 `AUDIT MISSING` 标出。

### 6.3 模块日志位置

```
/data/adb/lspd/log/modules_*.log
```

---

## 7. 已知限制与风险

- 依赖混淆类名的功能（表盘图标 `de.k`、低电量 `bc.c` 等）在系统 OTA 后可能失效，需重新反编译定位；
- 各 hook 基于上述固件的真实方法签名，固件更新后签名可能变化；
- 锁定更新目录会删除占位位置上的已有文件，属破坏性操作；
- Magisk 模块（logd）需要重启才能切换状态；
- 禁用 logd 后系统日志不可用，出现问题时排障信息会减少；
- 本项目未在其他设备、固件或应用版本上测试，不保证兼容性与稳定性。

---

## 8. 免责声明

本项目仅在 **OnePlus Watch 2 全球版（OPWWE231）、Wear OS 5.0、固件 A.190 以及上述特定参考应用版本**上测试通过，**仅供学习与研究底层原理使用，请勿直接在日常设备上使用**。

修改系统行为、获取 root 权限、禁用系统组件可能导致设备不稳定、功能异常甚至数据丢失，作者不对任何直接或间接损失负责。请在充分理解后果、并自行承担风险的前提下使用。

---

# 繁體中文

> 版本：v2.58（versionCode 69）
> 適用裝置：OnePlus Watch 2 全球版（型號 OPWWE231）
> 本文件用於說明各功能的**實現原理與步驟**，僅供學習研究，請勿直接在日常裝置上使用。

---

## 1. 專案概述

OPlus Wear Tool 是一個單 APK 的 Wear OS 手錶工具箱，同時承擔兩個角色：

1. **普通應用（App UI）**：手錶上的設定介面，所有開關預設關閉，使用者手動開啟才生效；
2. **LSPosed 模組（Xposed）**：同一個 APK 被 LSPosed 載入後，在系統和應用程序內 hook 關鍵方法，實現程式碼級別的功能攔截。

部分不需要修改程式碼邏輯的功能（DPI、螢幕超時、檔案佔位等）直接透過 **root shell 命令**實現；需要改變系統行為的功能（攔截滅屏、遮蔽彈窗、禁用更新等）透過 **LSPosed hook** 實現；關閉系統日誌透過動態生成的 **Magisk 模組**實現。

### 1.1 設計原則

- **所有開關預設關閉**，不主動改動任何系統行為；
- App 與模組之間透過系統屬性 `persist.owt.*` 通訊，hook 在**事件發生時實時讀取屬性**，因此切換開關無需重新啟用模組或重啟（Magisk 模組除外）；
- 優先 hook 穩定的非混淆類名，減少系統 OTA 後失效的機率；
- 每個固定 hook 點都有執行時存在性自檢（AUDIT），缺失時寫入模組日誌。

---

## 2. 測試環境與適用範圍

本專案僅在以下**唯一**軟硬體組合上測試透過：

| 專案 | 資訊 |
|---|---|
| 裝置 | OnePlus Watch 2 全球版（Global Version） |
| 型號 | OPWWE231 |
| 系統 | Wear OS 5.0（基於 Android 14，SDK 34） |
| 韌體版本 | OPWWE231_11_A.190（A.190） |
| Build 指紋 | `OnePlus/OPWWE231/OPWWE231:14/AW2A.240903.001.A3.OPWWE231_11_A.190.260521/01:user/release-keys` |
| Root 方案 | Magisk 30.7 |
| Hook 框架 | LSPosed（Zygisk） |

參考應用（即 hook 目標）的測試版本：

| 包名 | 應用 | 版本名 | 版本號 |
|---|---|---|---|
| `com.oplus.wearable.sysui` | HeyClockworkSysUi | 7.0.0.372_1ef04a9_260316 | 7000372 |
| `com.google.android.apps.wearable.systemui` | ClockworkSystemUI | 14 | 34 |
| `com.google.android.apps.wearable.settings` | ClockworkSettings | 14 | 34 |
| `com.google.android.gms` | GMS（PrebuiltGmsCoreForClockworkWearable） | 25.24.31 (240304-772615181) | 252431082 |

> 不同韌體、不同應用版本的類名、方法簽名、屬性名可能不同，本專案不保證在其他環境可用，移植前必須重新反編譯核對。

---

## 3. 整體架構

### 3.1 模組組成

```
OPlus Wear Tool（單 APK）
├── MainActivity（App 介面）
│   ├── 構建開關/按鈕 UI
│   ├── 透過 su -c 執行 root 命令（即時生效）
│   ├── 透過 setprop 寫入 persist.owt.* 通知模組
│   └── 本地 SharedPreferences（owt_config）儲存開關狀態
├── MainHook（LSPosed 入口，IXposedHookLoadPackage）
│   ├── 按載入的包名分發到對應 hook
│   ├── 事件時讀取 persist.owt.* 決定是否攔截
│   └── hook 點存在性自檢（AUDIT）
└── 動態生成的 Magisk 模組 logd_disable（關閉系統日誌）
```

### 3.2 通訊機制

- App 切換開關時執行 `setprop persist.owt.<key> 1`（或 `0`）；
- 模組內 hook 透過反射呼叫 `android.os.SystemProperties.get()` 讀取屬性；
- 布林型功能約定 `"1"` = 攔截/關閉，`"0"` 或缺失 = 不處理；
- 螢幕遮蓋行為使用三態屬性 `persist.owt.covermode`（0/1/2）。

### 3.3 LSPosed 作用域

作用域在 `AndroidManifest.xml` 中以 `xposedscope` 靜態宣告，共 5 個：

| 作用域包名 | 用途 |
|---|---|
| `com.oplus.wearable.sysui` | 充電動畫/聲音、錶盤圖示、低電量（OPPO 側） |
| `com.google.android.apps.wearable.systemui` | 電源選單、低電量（Google 側） |
| `com.google.android.apps.wearable.settings` | 音量提示、隱藏更新入口 |
| `com.google.android.gms` | 系統更新阻斷 |
| `android` | 系統框架（system_server）內的滅屏、廣播、視窗、Activity 攔截 |

---

## 4. 功能實現詳解

以下按 App 介面中的實際順序說明。標註 **[root]** 的功能使用 shell 命令，標註 **[Hook]** 的功能使用 LSPosed，標註 **[Magisk]** 的使用 Magisk 模組。

### 4.1 螢幕常亮 [root]

**原理**：系統設定 `Settings.System.SCREEN_OFF_TIMEOUT`（鍵名 `screen_off_timeout`，單位毫秒）決定無操作後多久滅屏。寫入極大值即等效永不滅屏。

**實現步驟**：

- 開啟開關：

```
settings put system screen_off_timeout 2147483647
```

- 關閉開關，恢復 5 秒：

```
settings put system screen_off_timeout 5000
```

- 進入介面時讀取真實值同步開關：

```
settings get system screen_off_timeout
```

**生效方式**：即時。該開關位於列表第一項，純 root 實現，不經過 Xposed。

> 注意與 4.3「禁用錶盤自動返回」區分：本項控制**何時滅屏**（system 表），後者控制**何時從應用返回錶盤**（global 表），兩者互不影響。

### 4.2 DPI 密度 [root]

**原理**：透過 `wm density` 覆蓋顯示密度，系統會按新密度重新計算佈局。

**實現步驟**：

- 設定指定密度：

```
wm density 180
wm density 240
```

- 復位為預設：

```
wm density reset
```

- 讀取當前值（`Override density` 為覆蓋值，`Physical density` 為物理預設值）：

```
wm density
```

**UI**：三個等寬橫向按鈕（180 / 240 / 復位），上方文字顯示當前密度。**生效方式**：即時。

### 4.3 禁用錶盤自動返回 [root]

**原理**：全域性設定 `wear_activity_auto_resume_timeout_ms` 控制在第三方應用介面停留多久後自動返回錶盤，寫入極大值即禁用自動返回。

**實現步驟**：

- 禁用（開啟）：

```
settings put global wear_activity_auto_resume_timeout_ms 2147483647
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

- 恢復 5 秒（關閉）：

```
settings put global wear_activity_auto_resume_timeout_ms 5000
settings put global wear_activity_auto_resume_timeout_set_by_user 1
```

**生效方式**：即時。第二個設定項標記該值由使用者設定，避免系統自動覆蓋。

### 4.4 禁用錶盤狀態圖示 [Hook]

**原理**：錶盤上的「藍芽未開啟」「手機未連線」狀態圖示由混淆類 `de.k` 的方法 `c(de.j, boolean)` 控制顯示，圖示型別定義在 `de.j` 的靜態欄位 `A`（藍芽）和 `r`（手機連線）。

**實現步驟**：

1. 反射獲取 `de.j` 的靜態欄位 `r`、`A` 對應的圖示物件；
2. Hook `de.k.c(de.j, boolean)` 的 `beforeHookedMethod`；
3. 當屬性 `persist.owt.faceicons=1`、且本次要顯示的圖示是上述兩者時，把第二個引數（是否顯示）改為 `false`。

**生效方式**：即時。該 hook 依賴混淆名，系統 OTA 後需重新反編譯定位。

### 4.5 禁用垂手自動滅屏 [Hook]

**原理**：垂手（放下手腕）觸發的滅屏最終呼叫 `PowerManagerService` 的 sleep 方法，在本韌體上滅屏原因碼 `reason=1` 表示垂手。

**實現步驟**：

1. 反射列舉 `com.android.server.power.PowerManagerService` 中所有名稱含 `sleep` 的方法（本 OPPO 韌體方法簽名與 AOSP 不同，故動態發現真實過載）；
2. 逐一 Hook，在 `beforeHookedMethod` 解析引數中的 reason；
3. 當 `persist.owt.wristoff=1` 且 `reason==1` 時，`param.setResult(null)` 跳過本次滅屏；
4. 抬手亮屏等其他路徑不受影響。

**生效方式**：即時。

### 4.6 禁用充電動畫 [Hook]

**原理**：充電動畫在本韌體上是標題為 `SysUI.Charging` 的**系統視窗**，由 system_server 直接新增；同時充電介面透過 `SharedPreferences` 讀取開關，並透過 `View.setKeepScreenOn(true)` 保持螢幕常亮。採用三層攔截確保徹底：

**實現步驟**：

1. **偏好層**：Hook `SharedPreferencesImpl.getBoolean`，當鍵為 `com.google.android.clockwork.sysui.charging.ENABLE_CHARGING_EXPERIENCE` 且 `persist.owt.charginganim=1` 時返回 `false`；
2. **視窗層（兜底）**：Hook `WindowManagerService` 所有含 `addWindow` 的方法，遍歷引數中的 `WindowManager.LayoutParams`，標題含 `SysUI.Charging` 時 `setResult(0)` 阻止新增；
3. **常亮層**：Hook `View.setKeepScreenOn`，對充電介面（Context 為含 `SysUiActivity` 的 Activity）的 `true` 呼叫予以攔截，避免動畫視窗被攔後仍不滅屏。

**生效方式**：即時。

### 4.7 禁用充電聲音 [Hook]

**原理**：是否播放充電聲音透過 `SharedPreferences.getBoolean` 讀取。

**實現步驟**：

1. Hook `SharedPreferencesImpl.getBoolean`；
2. 當 `persist.owt.chargingsound=1` 且鍵名為 `should_play_charging_sound`、`wear_charging_sounds_enabled` 或 `pref_chargingSounds` 時，返回 `false`。

**生效方式**：即時。

### 4.8 禁用耳機高音量警告 [Hook]

**原理**：本韌體的高音量警告是 OPPO 定製的 Activity `HeyHeadsetVolumeTipsActivity`（AOSP 的 SafetyWarningDialog 在該版本不存在），執行在設定程序。

**實現步驟**：

1. Hook `com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity.onCreate`；
2. 當 `persist.owt.volwarn=1` 時，在 `afterHookedMethod` 直接呼叫 `finish()` 關閉該 Activity。

**生效方式**：即時。

### 4.9 禁用低電量彈窗 [Hook]

**原理**：低電量警告在 Google 側與 OPPO 側各有一條鏈路，分別攔截。

**實現步驟（Google 側，ClockworkSystemUI）**：

1. Hook `com.android.systemui.power.PowerUI.maybeShowHybridWarning(BatteryStateSnapshot, BatteryStateSnapshot)`，屬性開啟時 `setResult(null)`；
2. Hook 同型別的 `shouldShowLowBatteryWarning`，返回 `false` 作為兜底。

**實現步驟（OPPO 側，HeyClockworkSysUi）**：

3. Hook 混淆類 `bc.c` 的方法 `e()`，屬性開啟時 `setResult(null)`。

**生效方式**：即時。

### 4.10 移除電源鍵選單中的緊急呼叫 [Hook]

**原理**：電源選單的每一項透過 `WearGlobalActionsProvider.addAction(holder, action)` 新增，緊急類專案（緊急呼叫、撥號、SOS、緊急資訊）均繼承自內部類 `EmergencyAction`。

**實現步驟**：

1. 定位 `WearGlobalActionsProvider$EmergencyAction` 基類；
2. Hook `WearGlobalActionsProvider.addAction`；
3. 當 `persist.owt.poweremergency=1` 時，遍歷第二個引數的父類鏈，若其繼承自 `EmergencyAction` 則 `setResult(null)` 跳過新增，其餘選單項保留。

**生效方式**：即時。

### 4.11 螢幕遮蓋行為（三態）[Hook]

**原理**：手掌遮蓋螢幕的訊號（BES2700/MCU 發起）透過三條相互獨立、幾乎同時到達的通道進入 Android：

- 一條 `COVER` 相關廣播（`HAND_COVER` / `COVER_HAND_COMPLETE`）；
- 一次直接的 `goToSleep`，原因碼 `reason=6`；
- 啟動器收到的 `ACTION_MAIN` / `CATEGORY_HOME` 意圖（回主頁）。

一旦看到任意遮蓋訊號，就開啟一個 **2.5 秒的「遮蓋視窗」**，用視窗來區分「遮蓋觸發的回主頁」和「正常按鍵回主頁」。三態由屬性 `persist.owt.covermode` 控制：

| 模式 | 值 | 滅屏（reason=6） | 遮蓋廣播 | 回主頁 |
|---|---|---|---|---|
| 無 | 0 | 攔截 | 攔截 | 攔截 |
| 滅屏 | 1 | 放行 | 放行 | 攔截 |
| 滅屏+回主頁 | 2 | 放行 | 放行 | 放行 |

**實現步驟**：

1. **滅屏 Hook**（`PowerManagerService` sleep）：當 `reason==6` 時先 `markCover()` 開啟視窗；模式 0 才 `setResult(null)` 攔截滅屏，模式 1/2 放行；
2. **廣播 Hook**（`ActivityManagerService` 含 `broadcastIntent` 的方法）：匹配含 `COVER` 的 Action，先 `markCover()`；僅模式 0 吞掉廣播；
3. **回主頁 Hook**（`ActivityTaskManagerService` 含 `startActivity` 的方法）：在遮蓋視窗內、且意圖為 HOME 時，模式 0/1 攔截（`coverMode() < 2`），模式 2 放行。

**預設策略**：屬性缺失或無法識別時一律按模式 2 處理，即完全放行、等同系統原始行為，保證預設不改變系統。

**UI**：與 DPI 同款的三個等寬橫向按鈕（無 / 滅屏 / 滅屏+回主頁），選中項藍色高亮，長標籤使用更小字號並居中。**生效方式**：即時。

### 4.12 禁用系統更新 [Hook]

**原理**：GMS 更新模組執行在 Chimera 容器中，清單裡宣告的 Service/Activity 都是空殼（真實邏輯在混淆的狀態機類），直接 hook 其生命週期無法觸發。因此改用三層穩定、非混淆的目標：

**實現步驟**：

1. **上游執行單元（A）**：Hook 6 個非混淆 `IntentOperation` 的 `onHandleIntent(Intent)`，屬性開啟時 `setResult(null)`：
   - `InstallationIntentOperation`
   - `InstallationEventIntentOperation`
   - `StatusChangeIntentOperation`
   - `ReceiverIntentOperation`
   - `PersistentListenerReceiverIntentOperation`
   - `UpdateReminderDialogIntentOperation`
2. **框架落地兜底（B）**：Hook `android.os.RecoverySystem` 的安裝/應用類方法（`installPackage`、`processPackage`、`verifyPackage`、`prepareForUnattendedUpdate`、`rebootAndApply`、`rebootWipeAb`、`scheduleUpdateOnBoot`）以及 `android.os.UpdateEngine` 的 `applyPayload`、`setShouldSwitchSlotOnReboot`，屬性開啟時攔截；撤銷類方法有意放行；
3. **通知遮蔽（C）**：Hook `NotificationManager.notify`，當 tag、渠道 ID 或標題/正文含 `update`、`ota`、`更新` 時吞掉通知。

**附加**：在設定程序 Hook `MainSettingsFragment.onCreatePreferences`，`after` 階段 `removePreference("pref_systemUpdate")` 隱藏設定中的系統更新入口。

**生效方式**：即時。

### 4.13 鎖定更新目錄（佔位檔案）[root]

**原理**：在 OTA 下載目標位置建立不可變的空佔位檔案，並把目錄改為只讀，使更新包無法寫入。

**實現步驟（開啟）**，所有步驟用分號連線，避免單步失敗導致後續不執行：

1. 先 `stat` 儲存兩個目錄的原始許可權；
2. 恢復目錄可寫、移除已有檔案的 immutable 標記並刪除舊檔案（含可能已下載的真實包）；
3. 建立空佔位檔案、設為只讀 444、加 immutable 標記；
4. 最後把兩個目錄設為 555 只讀：

```
mkdir -p /data/ota_package /data/ota
chmod <原始許可權> /data/ota_package
chmod <原始許可權> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
touch /cache/update.zip /data/ota_package/update.zip
chmod 444 /cache/update.zip /data/ota_package/update.zip
chattr +i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
chmod 555 /data/ota_package /data/ota
```

**實現步驟（關閉）**：先恢復目錄可寫（否則 555 目錄內無法刪除檔案），再解除 immutable 並刪除佔位檔案：

```
chmod <原始許可權> /data/ota_package
chmod <原始許可權> /data/ota
chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null
rm -f /cache/update.zip /data/ota_package/update.zip
```

**生效方式**：即時。`/cache` 為 ext4、`/data` 為 f2fs，均支援 `chattr` immutable。

### 4.14 關閉系統日誌（禁用 logd）[Magisk]

**原理**：`logd` 是系統日誌守護程序，由 init 透過 `/system/etc/init/logd.rc` 啟動。直接把 `/system/bin/logd` 替換為空白檔案會導致程序反覆退出、觸發 init 的崩潰重啟閾值（4 分鐘內退出超過 4 次即重啟）；覆蓋 `logd.rc` 又因 rc 解析早於 Magisk magic mount 而不生效。

最終方案是動態生成 Magisk 模組 **logd_disable**，用「空白可執行檔案兜底 + 啟動指令碼主動停服」組合實現。

**模組結構**：

```
/data/adb/modules/logd_disable/
├── module.prop              # 模組資訊
├── system/bin/logd          # 空白檔案（755），magic mount 覆蓋原檔案
└── post-fs-data.sh          # 開機執行 "stop logd"
```

**實現步驟**：

1. 開啟開關時，App 透過 root 寫入完整模組（`module.prop`、空白 `system/bin/logd`、含 `stop logd` 的 `post-fs-data.sh`），並刪除 `disable` 標記；
2. 關閉開關時，在模組目錄建立 `disable` 標記；
3. 重啟後 Magisk 按標記決定是否載入；開關狀態透過「模組目錄存在且無 disable 標記」同步。

**生效方式**：重啟後生效。實測啟用後 logd 程序消失、系統正常執行無重啟迴圈。

---

## 5. 配置通道彙總

### 5.1 布林屬性（`"1"` = 生效，`"0"`/缺失 = 關閉）

| 屬性 | 對應功能 |
|---|---|
| `persist.owt.charginganim` | 禁用充電動畫 |
| `persist.owt.chargingsound` | 禁用充電聲音 |
| `persist.owt.faceicons` | 禁用錶盤狀態圖示 |
| `persist.owt.wristoff` | 禁用垂手滅屏 |
| `persist.owt.volwarn` | 禁用耳機高音量警告 |
| `persist.owt.lowbattery` | 禁用低電量彈窗 |
| `persist.owt.poweremergency` | 移除電源選單緊急呼叫 |
| `persist.owt.updateblock` | 禁用系統更新 |

### 5.2 三態屬性

| 屬性 | 取值 |
|---|---|
| `persist.owt.covermode` | 0 = 無，1 = 滅屏，2 = 滅屏+回主頁（預設） |

### 5.3 非屬性設定項

| 表 | 鍵 | 用途 |
|---|---|---|
| system | `screen_off_timeout` | 螢幕滅屏超時（螢幕常亮） |
| global | `wear_activity_auto_resume_timeout_ms` | 錶盤自動返回超時 |
| global | `wear_activity_auto_resume_timeout_set_by_user` | 標記使用者已設定 |

### 5.4 檔案與模組標記

| 路徑 | 含義 |
|---|---|
| `/cache/update.zip`、`/data/ota_package/update.zip` | OTA 佔位檔案 |
| `/data/adb/modules/logd_disable/` | logd 禁用模組目錄 |
| `/data/adb/modules/logd_disable/disable` | 模組禁用標記 |

---

## 6. 構建與驗證

### 6.1 構建

無 Gradle 環境，使用 `build.sh` 手工構建鏈路（JDK + Android build-tools + android-34 平臺）：

```
bash build.sh
```

構建指令碼依次完成：編譯 Xposed 樁 → aapt2 編譯資源 → 連結生成基礎 APK 與 R.java → javac 編譯應用與模組 → d8 生成 dex → 打包 → zipalign 對齊 → apksigner 簽名，產出 `OPlusWearTool.apk`。

### 6.2 驗證項

- 版本資訊：`aapt2 dump badging` 核對 versionCode/versionName；
- 簽名：`apksigner verify` 確認簽名有效（同簽名可靜默升級）；
- 字串：檢查 dex 內是否包含關鍵命令與屬性名；
- 資源：`aapt2 dump resources` 核對新增字串；
- 執行時自檢：模組日誌中檢視 `AUDIT OK`，缺失項以 `AUDIT MISSING` 標出。

### 6.3 模組日誌位置

```
/data/adb/lspd/log/modules_*.log
```

---

## 7. 已知限制與風險

- 依賴混淆類名的功能（錶盤圖示 `de.k`、低電量 `bc.c` 等）在系統 OTA 後可能失效，需重新反編譯定位；
- 各 hook 基於上述韌體的真實方法簽名，韌體更新後簽名可能變化；
- 鎖定更新目錄會刪除佔位位置上的已有檔案，屬破壞性操作；
- Magisk 模組（logd）需要重啟才能切換狀態；
- 禁用 logd 後系統日誌不可用，出現問題時排障資訊會減少；
- 本專案未在其他裝置、韌體或應用版本上測試，不保證相容性與穩定性。

---

## 8. 免責宣告

本專案僅在 **OnePlus Watch 2 全球版（OPWWE231）、Wear OS 5.0、韌體 A.190 以及上述特定參考應用版本**上測試透過，**僅供學習與研究底層原理使用，請勿直接在日常裝置上使用**。

修改系統行為、獲取 root 許可權、禁用系統元件可能導致裝置不穩定、功能異常甚至資料丟失，作者不對任何直接或間接損失負責。請在充分理解後果、並自行承擔風險的前提下使用。
