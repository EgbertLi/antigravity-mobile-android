# Antigravity Mobile (Enhanced Android Client)

**An enhanced open-source Android WebView client for Google Antigravity (`antigravity.google.com`).**  
**基于开源项目二次增强的 Google Antigravity 网页版 Android 客户端（支持云端会话与远程实例控制）。**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)

> Based on [SucyMambavarang/antigravity_app](https://github.com/SucyMambavarang/antigravity_app) (MIT License). All original MIT copyright and commit history are preserved.

[简体中文](#-简体中文) • [English](#-english)

---

## 🇨🇳 简体中文

### ✨ 主要特性（v1.2.9）
- **手机端完整 `Project Settings` 适配**：平时 100% 保持原汁原味的手机布局；长按项目点击 `Project Settings`（或在移动端设置中点击 `Projects`）时，自动以无闪屏过渡唤起完整项目设置（`Resources / + Add Resource`、`Add GitHub resources`、`Setup script`、`Delete Project`），并重排为适合手机竖屏的单列滚动页与单行项目切换栏，所有二级弹窗严格约束在手机屏宽内，关闭即自动还原纯手机布局。
- **常驻系统状态栏 & 挖孔屏适配**：正常显示顶部状态栏（自动适配浅色/深色主题与图标反色），告别顶部黑边。
- **键盘 / 语音输入法自动顶起**：接入 `WindowInsetsCompat.Type.ime()` 动态内边距，打开输入法或语音键盘不再遮挡输入框和发送栏。
- **原生级侧滑返回手势**：通过 `OnBackPressedDispatcher` 智能返回：先关二级弹窗/弹层 → 会话页返回侧边栏首页 → 首页双滑「再返回一次退到后台」（防误触退出、不回弹旧会话）。
- **`Add Context` 直达照片 / 相机 / 文件**：在网页点 `+` 弹出的 `Add Context` 菜单中直接注入原生风格 **Photos（系统相册多选）** 与 **Camera（拍照上传）** 两栏，点 **Files** 直接进系统文件管理。
- **麦克风 / 语音 & 相机权限**：完整实现 `WebChromeClient.onPermissionRequest` 动态授权与媒体播放配置，支持网页语音交互。
- **后台保活 & 悬浮系统通知**：
  - `dataSync` 前台保活服务 + 2 秒后台原生心跳；
  - 桥接网页 `Notification` API，并在后台任务完成/收到新回复或需要审批时弹出顶部悬浮通知（带最新回复摘要），自动忽略后台任务条（`N task running`）的停止按钮防止误判抑制通知；
  - 三指轻点菜单内置 **📢 悬浮通知设置**、**🧪 测试悬浮通知**、**⚡ 电池优化设置** 一键直达按钮（适配小米澎湃 OS / MIUI 等国产系统）。
- **完整文件下载**：支持 `https://` 与网页 `blob:`/`data:` 文件下载，自动识别真实文件名（如 `.apk`）保存到手机 `Download` 目录，并弹出可点击的「下载完成」通知直接打开/安装。
- **三指快捷菜单 & 多账号切换**：任意页面三指轻点即可切 Google 多账号（记住 `/u/0/`、`/u/1/`）、清缓存重登、刷新或调整通知开关。

### 🛠️ 本地编译
```bash
# 确保已配置 ANDROID_HOME 或 local.properties (sdk.dir=...)
./gradlew assembleRelease
```
产物位于 `app/build/outputs/apk/release/app-release.apk`。

---

## 🌐 English

### ✨ Highlights (v1.2.9)
- **Mobile-Adapted `Project Settings` Sheet**: Keeps pure mobile layout everywhere; when tapping `Project Settings` on a project (or `Projects` in the mobile Settings sheet), smoothly mounts the full Project Settings panel (`Resources / + Add Resource`, `Add GitHub resources`, `Setup script`, `Delete Project`) in a single-column mobile layout with a single-row project tab strip and screen-clamped sub-popups, then restores pure mobile mode automatically on close.
- **Proper Status Bar & Display Cutout Support**: Keeps system bars visible with adaptive light/dark icon contrast and `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`.
- **IME / Voice Keyboard Resize**: Dynamic `WindowInsetsCompat.Type.ime()` padding keeps the composer bar visible above text and voice keyboards.
- **Smart Edge-Swipe Back Navigation**: Closes sub-popovers and modals first, navigates from conversations back to the sidebar root, and uses double-back-to-background at the root without bouncing back into closed conversations.
- **Direct Photos, Camera & Files in `Add Context`**: Trusted-Types-safe native-styled **Photos** (Android Photo Picker multi-select) and **Camera** (`FileProvider`) entries injected directly into the `+` `Add Context` sheet alongside **Files**.
- **Microphone / Camera Permissions**: Runtime `RECORD_AUDIO` and `CAMERA` handling via `WebChromeClient.onPermissionRequest`.
- **Background Keep-Alive & Floating Heads-Up Notifications**: Foreground `dataSync` service, 2-second native background heartbeat, Web Notification API bridge, and background new-reply / approval floating alerts (ignoring background task tray stop buttons so active daemons never block reply alerts) with quick shortcuts for channel & battery settings.
- **Full File Downloads**: Supports `https://`, `blob:`, and `data:` downloads with real `<a download>` filename preservation and a clickable download-complete notification.

### 🛠️ Building from Source
```bash
./gradlew assembleRelease
```

---

## 🙏 Credits & License
- Upstream project: [SucyMambavarang/antigravity_app](https://github.com/SucyMambavarang/antigravity_app)
- Licensed under the [MIT License](LICENSE).
