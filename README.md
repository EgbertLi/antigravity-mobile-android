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

### ✨ 主要特性（v1.2.10）
- **均衡模式移动端易触控优化**：针对手机拇指操作强化顶栏图标、底部输入框（`+`、`🛡️` 权限与 `→` 发送统一 40×40 圆形与 10px 间距）、审批按钮组与会话列表热区，精准保护右上角头像与图标字体对齐；三指菜单支持免刷新实时开关对比，结合独立 `data-ag-touch-enabled` 属性、SPA 路由拦截与前台轻量巡检确保跨页切换永不失效。
- **`Add Context` 三格上传卡片与直达相册/相机**：在网页点 `+` 弹出的 `Add Context` 底部菜单中，将高频上传项（**Photos 相册多选**、**Camera 拍照上传**、**Files 系统文件**）重构为顶部 3 格圆角大卡片，下方分组呈现 `Folder / Mentions / Actions`，并严格限定仅作用于浮层菜单，彻底避免误匹配聊天正文。
- **手机端完整 `Project Settings` 适配**：平时 100% 保持原汁原味的手机布局；长按项目点击 `Project Settings`（或在移动端设置中点击 `Projects`）时，自动以无闪屏过渡唤起完整项目设置（`Resources / + Add Resource`、`Add GitHub resources`、`Setup script`、`Delete Project`），顶部单行标签栏与右侧独立 `40×40` 圆形关闭钮严格分离不压字、自动隐藏底层穿透头像，所有二级弹窗约束在手机屏宽内，关闭即自动还原纯手机布局。
- **常驻系统状态栏 & 网页主题实时融色**：正常显示顶部状态栏与底部手势条，并实时采样网页真实表面背景色同步系统栏颜色与图标反色，浅色/深色无缝一体，告别上下蓝灰/黑边。
- **键盘 / 语音输入法自动顶起**：接入 `WindowInsetsCompat.Type.ime()` 动态内边距，打开输入法或语音键盘不再遮挡输入框和发送栏。
- **原生级侧滑返回手势**：通过 `OnBackPressedDispatcher` 智能返回：先关二级弹窗/弹层 → 会话页返回侧边栏首页 → 首页双滑「再返回一次退到后台」（防误触退出、不回弹旧会话）。
- **麦克风 / 语音 & 相机权限**：完整实现 `WebChromeClient.onPermissionRequest` 动态授权与媒体播放配置，支持网页语音交互。
- **后台保活 & 悬浮系统通知**：
  - `dataSync` 前台保活服务 + 2 秒后台原生心跳；
  - 桥接网页 `Notification` API，并在后台任务完成/收到新回复或需要审批时弹出顶部悬浮通知（带最新回复摘要），自动忽略后台任务条（`N task running`）的停止按钮防止误判抑制通知；
  - 三指轻点菜单内置 **📢 悬浮通知设置**、**🧪 测试悬浮通知**、**⚡ 电池优化设置** 一键直达按钮（适配小米澎湃 OS / MIUI 等国产系统）。
- **完整文件下载 & APK 一键安装**：支持 `https://` 与网页 `blob:`/`data:` 文件下载，自动识别真实文件名（如 `.apk`）保存到手机 `Download` 目录；内置 `REQUEST_INSTALL_PACKAGES` 权限与未知来源授权引导，点击「下载完成」通知即可直接安装更新。
- **三指快捷菜单 & 多账号切换**：任意页面三指轻点即可切 Google 多账号（记住 `/u/0/`、`/u/1/`）、清缓存重登、刷新或实时调整通知与易触控开关。

### 🛠️ 本地编译
```bash
# 确保已配置 ANDROID_HOME 或 local.properties (sdk.dir=...)
./gradlew assembleRelease
```
产物位于 `app/build/outputs/apk/release/app-release.apk`。

---

## 🌐 English

### ✨ Highlights (v1.2.10)
- **Balanced Mobile Touch Comfort Mode**: Enlarges high-frequency mobile targets (top header icons, unified 40×40 circular `+` / permission shield / send composer buttons with 10px spacing, approval action bars, and conversation rows) with invisible hit-slop while preserving avatar alignment; includes a live no-reload toggle in the 3-finger menu, SPA route hooks, and a lightweight foreground watchdog so sizing persists cleanly across views.
- **3-Card Upload Grid in `Add Context` (Photos, Camera & Files)**: Redesigns the `+` `Add Context` bottom sheet into a 3-column mobile card grid for **Photos** (Android Photo Picker multi-select), **Camera** (`FileProvider`), and **Files** above grouped workspace context rows (`Folder / Mentions / Actions`), strictly scoped to floating overlays so chat prose is never matched.
- **Mobile-Adapted `Project Settings` Sheet**: Keeps pure mobile layout everywhere; when tapping `Project Settings` on a project (or `Projects` in the mobile Settings sheet), smoothly mounts the full Project Settings panel (`Resources / + Add Resource`, `Add GitHub resources`, `Setup script`, `Delete Project`) in a single-column mobile layout with a dedicated right-side circular close button (`calc(100% - 56px)` tab strip with zero overlap, hidden background header avatar) and screen-clamped sub-popups, then restores pure mobile mode automatically on close.
- **Live Seamless System Bar Theme Sync**: Continuously samples the web page's real surface color and syncs Android status/navigation bar colors and icon contrast seamlessly across pure-black dark mode, light mode, and in-app theme switches.
- **IME / Voice Keyboard Resize**: Dynamic `WindowInsetsCompat.Type.ime()` padding keeps the composer bar visible above text and voice keyboards.
- **Smart Edge-Swipe Back Navigation**: Closes sub-popovers and modals first, navigates from conversations back to the sidebar root, and uses double-back-to-background at the root without bouncing back into closed conversations.
- **Microphone / Camera Permissions**: Runtime `RECORD_AUDIO` and `CAMERA` handling via `WebChromeClient.onPermissionRequest`.
- **Background Keep-Alive & Floating Heads-Up Notifications**: Foreground `dataSync` service, 2-second native background heartbeat, Web Notification API bridge, and background new-reply / approval floating alerts (ignoring background task tray stop buttons so active daemons never block reply alerts) with quick shortcuts for channel & battery settings.
- **Full File Downloads & 1-Tap APK Install**: Supports `https://`, `blob:`, and `data:` downloads with real `<a download>` filename preservation, `REQUEST_INSTALL_PACKAGES` declaration, and automatic unknown-app-sources prompt + installer launch from the download-complete notification.

### 🛠️ Building from Source
```bash
./gradlew assembleRelease
```

---

## 🙏 Credits & License
- Upstream project: [SucyMambavarang/antigravity_app](https://github.com/SucyMambavarang/antigravity_app)
- Licensed under the [MIT License](LICENSE).
