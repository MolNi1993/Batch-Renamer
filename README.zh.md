<p align="center">
  <img src="docs/icon.png" width="112" alt="Batch Renamer 应用图标">
</p>

<h1 align="center">Batch Renamer</h1>

<p align="center">
  <b>在 Android 上一次重命名大量文件——完全离线。</b><br>
  编号 · 查找替换 · 前缀/后缀 · 实时预览
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 5.0" src="https://img.shields.io/badge/Version-5.0-success"></a>
  <img alt="No internet permission" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Batch Renamer 可一次性重命名整个文件夹中的文件：连续编号、查找并替换文本，或添加前缀/后缀。实时预览会显示每个新名称，并在任何更改之前提示冲突。文件扩展名始终保留。

**下载：** APK 位于 [Releases 页面](../../releases/latest)。需要 Android 11 或更高版本。

<p align="center">
  <img src="docs/screenshots/zh/1_select.png" width="19%" alt="选择文件和重命名方式">
  <img src="docs/screenshots/zh/2_preview.png" width="19%" alt="新名称的实时预览">
  <img src="docs/screenshots/zh/3_progress.png" width="19%" alt="显示已用时间和剩余时间的进度">
  <img src="docs/screenshots/zh/4_settings.png" width="19%" alt="带语言列表的设置">
  <img src="docs/screenshots/zh/5_language.png" width="19%" alt="首次启动时选择语言">
</p>

## 功能

- **选择**单个文件、一个文件夹或包含所有子文件夹的文件夹——多次选择会累加，重复项会被识别。可选文件类型筛选（例如 `jpg, png`）；按名称（自然排序）或修改日期排序。
- **重命名方式：**连续编号（可在每个文件夹中重新开始）、查找并替换（可忽略大小写）、添加前缀或后缀。
- **实时预览**分为两个可折叠区域——“将被重命名”和“保持不变”——并检查冲突：重复的目标名称、已存在的文件、无效字符。
- **安全互换：**如果新旧名称相互重叠，会通过临时名称分两步完成重命名。
- **进度条**显示百分比、已用时间和预计剩余时间——在应用内和通知中均可见。
- **后台运行：**以带通知（含“取消”）的前台服务运行，离开应用或关闭屏幕后仍会继续，受 Android 对此类任务 6 小时的限制。
- **按钮**：清空列表、重置某一栏、全部重置以及退出应用。
- **11 种语言：**英语、德语、中文（普通话）、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语。首次启动时选择语言，之后可在菜单 ⋮ → 设置 中更改。
- **调试日志：**每次使用生成一个 `.txt` 文件（保留最近 50 个），可通过菜单 ⋮ 查看、保存或分享。安装后 24 小时内记录，之后仅在每次启动后的可设定时段内记录（默认 1 分钟，最长可设为始终）；也可手动开启。崩溃始终会被记录。

## 隐私与权限

- 无网络权限、无广告、无跟踪、无第三方库。
- 只访问您在系统文件选择器中选中的文件和文件夹（Storage Access Framework）。
- 通知和前台服务仅用于在后台显示进度。
- 调试日志保存在设备上，除非您自己分享。

## 从源码构建

要求：JDK 17+ 和 Android SDK（平台 36）。在项目文件夹中运行：

```
./gradlew assembleRelease
```

如果没有 `keystore.properties` 文件，将构建未签名的 APK。如需签名，请将您的 keystore 与包含 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword` 的 `keystore.properties` 放在一起。

## 项目结构

| 文件 | 作用 |
|---|---|
| `MainActivity.java` | 界面、选择、预览、进度与计时、菜单、重置/退出 |
| `SettingsActivity.java` | 设置：语言、调试日志时段 |
| `LanguageActivity.java` | 首次启动时选择语言 |
| `RenameService.java` | 执行重命名的前台服务 |
| `Planner.java, RenameRules.java` | 命名逻辑、排序、冲突检查（纯 Java） |
| `DebugLog.java, LogProvider.java` | 按时间控制的调试日志、日志文件分享 |
| `LocaleHelper.java` | 界面语言 |
| `tools/i18n/` | 翻译表及 res/values*/strings.xml 生成器 |

## 许可证

Apache License 2.0——见 [LICENSE](LICENSE)。
