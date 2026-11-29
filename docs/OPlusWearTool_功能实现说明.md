# OPlus Wear Tool 功能实现说明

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
