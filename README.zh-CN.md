# OPlus Wear Tool

一加 / OPPO Wear OS 手表工具箱（root + LSPosed），单 APK 同时作为设置应用与 Xposed 模块。**所有开关默认关闭**，手动打开才生效。

> ⚠️ **重要提示**：本项目仅在 **OnePlus Watch 2 全球版（OPWWE231）、Wear OS 5.0、固件 A.190 以及特定参考应用版本**上测试通过，**仅供学习与研究底层原理，请勿直接在日常设备上使用**。详见 [DISCLAIMER.md](DISCLAIMER.md)。

## 测试环境

| 项目 | 信息 |
|---|---|
| 设备 | OnePlus Watch 2 全球版（Global Version） |
| 型号 | OPWWE231 |
| 系统 | Wear OS 5.0（Android 14，SDK 34） |
| 固件 | OPWWE231_11_A.190（A.190） |
| Root | Magisk 30.7 |
| Hook 框架 | LSPosed（Zygisk） |

参考应用版本与提取说明见 [reference/README.md](reference/README.md)。

## 功能清单

| # | 功能 | 实现方式 | 生效 |
|---|---|---|---|
| 1 | 屏幕常亮 | root：`settings put system screen_off_timeout` | 即时 |
| 2 | DPI 密度 180 / 240 / 复位 | root：`wm density` | 即时 |
| 3 | 禁用表盘自动返回 | root：`settings put global ...` | 即时 |
| 4 | 禁用表盘状态图标 | LSPosed：hook `de.k.c` | 即时 |
| 5 | 禁用垂手自动灭屏 | LSPosed：hook PowerManagerService sleep（reason=1） | 即时 |
| 6 | 禁用充电动画 | LSPosed：偏好 + 窗口 + 常亮三层拦截 | 即时 |
| 7 | 禁用充电声音 | LSPosed：hook SharedPreferences | 即时 |
| 8 | 禁用耳机高音量警告 | LSPosed：关闭 HeyHeadsetVolumeTipsActivity | 即时 |
| 9 | 禁用低电量弹窗 | LSPosed：PowerUI（Google）+ bc.c（OPPO） | 即时 |
| 10 | 移除电源菜单紧急呼叫 | LSPosed：hook WearGlobalActionsProvider.addAction | 即时 |
| 11 | 屏幕遮盖行为（无 / 灭屏 / 灭屏+回主页） | LSPosed：遮盖窗口 + 三态 hook | 即时 |
| 12 | 禁用系统更新 | LSPosed：IntentOperation + RecoverySystem/UpdateEngine + 通知 | 即时 |
| 13 | 锁定更新目录（占位文件） | root：immutable 占位 + 只读目录 | 即时 |
| 14 | 关闭系统日志（禁用 logd） | Magisk 模块 logd_disable | 重启 |

各功能的完整原理与实现步骤见 [docs/OPlusWearTool_功能实现说明.md](docs/OPlusWearTool_功能实现说明.md)（另附 [PDF](docs/OPlusWearTool_功能实现说明.pdf)）。

## 目录结构

```
OPlusWearTool/
├── README.md                 # 项目说明（本文件）
├── DISCLAIMER.md             # 免责声明
├── build.sh                  # 手工构建脚本
├── app/                      # 应用与模块源码
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/xposed_init
│       ├── java/com/oplusweartool/
│       │   ├── MainActivity.java   # 设置界面
│       │   └── MainHook.java       # LSPosed 模块
│       └── res/                    # 资源（简中 / 英文 / 繁中）
├── docs/                     # 功能实现说明（md / html / pdf）
├── release/                  # 预编译 APK
└── reference/                # 提取的原厂参考应用（hook 目标）
```

## 安装与使用

1. 安装 `release/OPlusWearTool.apk` 到手表；
2. 在 LSPosed Manager 中启用模块，作用域已在 Manifest 静态声明（5 个包），按提示确认；
3. 打开 App，按需打开开关。即时生效项无需重启；「关闭系统日志」需重启。

## 工作原理概要

- App 与模块通过系统属性 `persist.owt.*` 通信，hook 在事件发生时实时读取属性，切换开关无需重新启用模块；
- 布尔属性 `"1"` = 拦截，`"0"`/缺失 = 不处理；屏幕遮盖使用三态属性 `persist.owt.covermode`；
- 纯 root 功能直接执行 shell 命令；logd 禁用由 App 动态生成 Magisk 模块实现。

## 重新构建

无 Gradle 环境，使用 `build.sh` 手工链路（JDK + Android build-tools r34 + android-34）。需自行准备工具链目录并调整脚本中的路径：

```
bash build.sh
```

产出 `OPlusWearTool.apk`，并用 `aapt2`、`apksigner`、`dexdump` 验证。

## 已知限制

- 依赖混淆类名的功能（`de.k`、`bc.c` 等）在系统 OTA 后可能失效，需重新反编译定位；
- 锁定更新目录会删除占位位置已有文件，属破坏性操作；
- 禁用 logd 后系统日志不可用，排障信息减少；
- 未在其他设备、固件或应用版本上测试，不保证兼容。

## 免责声明

本项目仅供学习研究，修改系统行为存在风险，作者不对任何损失负责。完整声明见 [DISCLAIMER.md](DISCLAIMER.md)。
