# Oplus Wear Tool

**Languages:** [English](#english) | [简体中文](#简体中文) | [繁體中文](#繁體中文)

---

## English

A toolbox for OnePlus/OPPO Wear OS watches (**root + LSPosed**). A single APK acts as both the settings application and the Xposed module. **Every switch is off by default** and takes effect only when turned on manually.

### Tested configuration

| Item | Value |
|---|---|
| Device | OnePlus Watch 2 Global (OPWWE231) |
| System | Wear OS 5.0 (Android 14, SDK 34) |
| Firmware | OPWWE231_11_A.190 |
| Root | Magisk |
| Hook framework | LSPosed (Zygisk) |

It is not tested on any other device, firmware, or application version.

### Feature list

1. Keep screen on
2. DPI density 180 / 240 / reset
3. Disable watch-face auto-return
4. Disable watch-face status icons
5. Disable auto screen-off when the arm is lowered
6. Disable charging animation
7. Disable charging sound
8. Disable headphone high-volume warning
9. Disable low-battery dialog
10. Remove emergency call from the power menu
11. Screen-cover behavior (none / screen off / screen off + home)
12. Disable system updates
13. Lock the update directory (placeholder files)
14. Turn off system logging (disable logd; requires reboot)

Most changes apply instantly; disabling logd requires a reboot. Features that rely on obfuscated class names may stop working after an OTA.

### Install

```bash
adb install release/OPlusWearTool.apk
```

Enable the module in LSPosed (the scope is statically declared in the manifest), open the app, and turn on the desired switches.

### Reference binaries

The original factory reference applications (the hook targets) are **not shipped** in this repository: the GMS package alone is about 113 MB and exceeds GitHub's 100 MB limit, and they are third-party copyrighted material. See [reference/README.md](reference/README.md) for the version list and `adb` extraction steps.

### Build and details

There is no Gradle environment; use `build.sh` with a manual JDK + Android build-tools toolchain. Detailed implementation notes are in [docs/OPlusWearTool_功能实现说明.md](docs/OPlusWearTool_功能实现说明.md), and the full Chinese documentation is in [README.zh-CN.md](README.zh-CN.md).

### License and terms

Licensed under the MIT License — see [LICENSE](LICENSE). Terms: [DISCLAIMER.md](DISCLAIMER.md). For learning and research on your own device only.

---

## 简体中文

面向一加/OPPO Wear OS 手表的工具箱（**root + LSPosed**）。单 APK 同时作为设置应用与 Xposed 模块，**所有开关默认关闭**，手动打开才生效。

### 测试环境

| 项目 | 信息 |
|---|---|
| 设备 | OnePlus Watch 2 全球版（OPWWE231） |
| 系统 | Wear OS 5.0（Android 14，SDK 34） |
| 固件 | OPWWE231_11_A.190 |
| Root | Magisk |
| Hook 框架 | LSPosed（Zygisk） |

未在其他任何设备、固件或应用版本上测试。

### 功能清单

1. 屏幕常亮
2. DPI 密度 180 / 240 / 复位
3. 禁用表盘自动返回
4. 禁用表盘状态图标
5. 禁用垂手自动灭屏
6. 禁用充电动画
7. 禁用充电声音
8. 禁用耳机高音量警告
9. 禁用低电量弹窗
10. 移除电源菜单紧急呼叫
11. 屏幕遮盖行为（无 / 灭屏 / 灭屏+回主页）
12. 禁用系统更新
13. 锁定更新目录（占位文件）
14. 关闭系统日志（禁用 logd，需重启）

多数改动即时生效，禁用 logd 需重启。依赖混淆类名的功能在 OTA 后可能失效。

### 安装

```bash
adb install release/OPlusWearTool.apk
```

在 LSPosed 中启用模块（作用域已在 Manifest 静态声明），打开 App 按需打开开关。

### 参考二进制

原厂参考应用（hook 目标）**不随仓库发布**：其中 GMS 包约 113MB，超过 GitHub 100MB 限制，且为第三方版权文件。版本清单与 `adb` 提取步骤见 [reference/README.md](reference/README.md)。

### 构建与详情

无 Gradle 环境，使用 `build.sh` 配合手工 JDK + Android build-tools 工具链。完整实现原理见 [docs/OPlusWearTool_功能实现说明.md](docs/OPlusWearTool_功能实现说明.md)，详细中文文档见 [README.zh-CN.md](README.zh-CN.md)。

### 许可证与条款

采用 MIT 许可证，见 [LICENSE](LICENSE)；使用条款见 [DISCLAIMER.md](DISCLAIMER.md)。仅供在你自己的设备上学习研究。

---

## 繁體中文

面向 OnePlus/OPPO Wear OS 手錶的工具箱（**root + LSPosed**）。單一 APK 同時做為設定應用程式與 Xposed 模組，**所有開關預設關閉**，手動開啟才生效。

### 測試環境

| 項目 | 資訊 |
|---|---|
| 裝置 | OnePlus Watch 2 全球版（OPWWE231） |
| 系統 | Wear OS 5.0（Android 14，SDK 34） |
| 韌體 | OPWWE231_11_A.190 |
| Root | Magisk |
| Hook 框架 | LSPosed（Zygisk） |

未在其他任何裝置、韌體或應用程式版本上測試。

### 功能清單

1. 螢幕恆亮
2. DPI 密度 180 / 240 / 重設
3. 停用錶面自動返回
4. 停用錶面狀態圖示
5. 停用垂手自動滅屏
6. 停用充電動畫
7. 停用充電聲音
8. 停用耳機高音量警告
9. 停用低電量彈窗
10. 移除電源選單緊急呼叫
11. 螢幕遮蓋行為（無 / 滅屏 / 滅屏+回主頁）
12. 停用系統更新
13. 鎖定更新目錄（佔位檔案）
14. 關閉系統紀錄（停用 logd，需重新啟動）

多數變更即時生效，停用 logd 需重新啟動。依賴混淆類別名稱的功能在 OTA 後可能失效。

### 安裝

```bash
adb install release/OPlusWearTool.apk
```

在 LSPosed 中啟用模組（作用域已在 Manifest 靜態宣告），開啟 App 按需開啟開關。

### 參考二進位

原廠參考應用程式（hook 目標）**不隨倉庫發布**：其中 GMS 套件約 113MB，超過 GitHub 100MB 限制，且為第三方程式權檔案。版本清單與 `adb` 擷取步驟見 [reference/README.md](reference/README.md)。

### 建置與詳情

無 Gradle 環境，使用 `build.sh` 搭配手工 JDK + Android build-tools 工具鏈。完整實作原理見 [docs/OPlusWearTool_功能實現說明.md](docs/OPlusWearTool_功能實現說明.md)，詳細中文文件見 [README.zh-CN.md](README.zh-CN.md)。

### 授權條款與條件

採用 MIT 授權條款，見 [LICENSE](LICENSE)；使用條款見 [DISCLAIMER.md](DISCLAIMER.md)。僅供在你自己的裝置上學習研究。

---

## Donate

**English:** If you would like to donate to me:

**简体中文：** 如果你想捐赠支持我：

**繁體中文：** 如果你想捐贈支持我：

- USDT (BEP20): `0xf411865df639a6c39ba628856c4b193a3f7779a0`
- USDT (TRC20): `TCcHxQaE9As3a2nUBPYXXgue4HsPeHot8s`
- USDT (ERC20): `0xf411865df639a6c39ba628856c4b193a3f7779a0`
- HKD (FPS): Bank `930 EPAYLINKS TECHNOLOGY CO., LIMITED`; Account `ricklou2@outlook.com`
