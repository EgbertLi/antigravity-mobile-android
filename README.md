# Antigravity Mobile (Enhanced Android Client)

**An unofficial, enhanced open-source Android WebView client for Google Antigravity (`antigravity.google.com`).**  
**基于开源项目深度增强的 Google Antigravity 网页版 Android 客户端（非官方第三方开源版本）。**

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v1.3.4-1A73E8.svg)](https://github.com/EgbertLi/antigravity-mobile-android/releases)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)

> Based on [SucyMambavarang/antigravity_app](https://github.com/SucyMambavarang/antigravity_app) (MIT License), with the original MIT license and upstream attribution preserved.

[简体中文](#-简体中文) • [English](#-english)

---

## 🇨🇳 简体中文

### ✨ 主要特性（v1.3.4）
- **`Remote Control` 帧内直连文件下载与预览子框全兼容（v1.3.4 新增）**：放开 `blob:` / `about:srcdoc` 等空主机名子框脚本注入，并在全 frame `document_start` 阶段即时缓存 `URL.createObjectURL` 原始 `Blob`（防 `URL.revokeObjectURL` 抢跑）；同步拦截附着/离屏 `<a>`（含 Shadow DOM、`anchor.click()`、`dispatchEvent('click')` 与 `window.open`）直连原生 `saveBase64File` 与新增 `downloadHttpFile` 通道，彻底解决 `Remote Control` 模式下打开云端会话文件预览点击 `Download xxx.apk` / `.zip` 无响应与文件名丢失问题。
- **`Projects` 列表快捷 `⋮` 操作按钮与 `Remote Control` 设置防假死（v1.3.4 新增）**：通过左右图标几何配对在 `Projects` 每一行 `+` 按钮左侧提供 `<span role="button">⋮</span>`（云端项目一键唤出 `Project Settings / Archive / Delete` 菜单免长按，无前端菜单的本地工作区给出友好提示与一键复制名称）；同时在 `Remote Control` 子框 `Settings` 中自动隐藏仅云端有效的 `Projects >` 并加入超时回退，避免误点吞掉 `Client Settings >`。
- **`ask_question` 交互弹窗防误触与两行重排（v1.3.3）**：将弹窗顶部翻页、收起/展开与关闭按钮调整为更顺手的尺寸与实体间距（展开态 `32px` / 收起态 `30px`，中性灰底、无红底、无热区外扩防误触关闭），展开态顶栏自动拆分为两行释放完整问题标题宽度；底部将 `Other` 输入行与 `Skip` / `Continue ↵` / `Submit` 胶囊按钮分排呈现并统一高度对齐，解决提交按钮变形重叠问题。
- **底部输入框停止方块（Stop square）修复（v1.3.3）**：新增纯 CSS 色块停止按钮识别（不依赖 `<svg>`），生成期间稳定维持 `40×40` 圆形外观与居中 `12×12` 红色圆角方块，避免错位为竖条圆角矩形或误把麦克风当发送钮。
- **内嵌「额度与用量分析」原生二级页（v1.3.2）**：在控制中心（三指抽屉 & `Settings → Client Settings`）提供通用的本地自定义看板入口，以右进左出原生二级页 + **完全隔离的独立次级 `WebView`** 加载个人用量看板（不打断底层主会话、不注入主站触控脚本），首次粘贴带 `?token=...` 链接时自动持久化 Cookie 并在本机脱敏只保存纯净基础地址（公开代码零硬编码）。
- **全文件类型预览路径自动折行 & 工具栏重排（v1.3.2）**：将文件预览工具栏原位拆为两行——第一行完整折行展示面包屑路径（覆盖 `.md`、代码、JSON、二进制等全文件类型，不再挤在窄缝里左右横滑），第二行 `Preview | Raw` 居左、右侧操作图标放大并贴齐最右边缘。
- **`Remote Control` 主机页防误触优化（v1.3.2）**：将顶部刷新钮做成独立圆胶囊并与下方主机卡片拉开物理间距，同时为删除垃圾桶按钮挂载 Material 3 二次确认弹窗，杜绝手滑误删远程主机。
- **Remote Control 全量兼容（v1.3.1）**：通过全 frame `document_start` 注入与跨 frame `postMessage` 状态同步，使 **Remote Control** 工作区完整享有与 Remote Conversations 一致的易触控放大、`Add Context` 三格上传卡片、侧滑返回、顶栏去冗余 `[!]` 气泡与跨 frame 右上角间距对齐，以及丝滑不跳动的主页列表滚动。
- **全新现代品牌图标 & 无裁边开屏页**：采用钴蓝深靛渐变与纯白悬浮丝带 `A` 图标，严格居中对齐 Android `66dp` 安全显示区并配套极简状态栏通知图标；开屏呼吸动画完整无裁边。
- **Material 3 双形态控制中心（平时 100% 隐藏）**：
  - **三指轻点**：任意页面随时唤出 Material 3 底部快捷抽屉（刷新页面、切换 Google 多账号、3 个核心功能开关、折叠式高级排障）；
  - **网页设置直达**：在网页 `Settings` 菜单内注入原生风格 `Client Settings >`，点击零闪烁右进左出原生二级子页（`< Back` 平滑返回设置列表）；
  - 自动跟随网页浅色/深色主题切换，无常驻底部导航栏干扰。
- **顶部 `2dp` 极细加载进度条 & 原生断网重试页**：页面加载时顶部平滑推进并在完成后柔和淡出；断网或加载失败时以 Material 3 原生页替代 Chrome 默认错误页，提供「重新加载」与「打开控制中心 / 检查网址」。
- **均衡模式移动端易触控优化**：针对手机拇指操作优化顶栏图标、底部输入框（`+`、`🛡️` 权限与 `→` 发送统一 40×40 圆形与 10px 间距）、审批按钮组、会话列表以及 **`Queued Messages` 排队消息卡片**操作按钮（`→` / `✎` / `🗑`）；隐藏顶栏低频 `Send feedback` 感叹号气泡并自动重排右侧间距（保留 `Settings → Give Feedback`）；控制中心支持免刷新实时开关对比。
- **`Add Context` 三格上传卡片与直达相册/相机**：在 `+` 号 `Add Context` 底部菜单中，将高频上传项（**Photos 相册多选**、**Camera 拍照上传**、**Files 系统文件**）重排为顶部 3 格圆角大卡片，下方分组呈现 `Folder / Mentions / Actions`。
- **手机端完整 `Project Settings` 单列适配**：平时 100% 保持原手机布局；长按项目点 `Project Settings` 或在 `Settings` 中点 `Projects >`（自动跳过 `General` 直达首个项目标签）时，以无闪屏主题色遮罩过渡唤起完整项目设置（`Resources / + Add Resource`、`Add GitHub resources`、`Setup script`、`Delete Project`），单行标签栏与独立 `40×40` 圆形关闭钮不压字，所有二级弹窗约束在手机屏宽内，关闭即自动还原纯手机布局。
- **手感与阅读细节打磨**：
  - 实时采样网页真实背景色同步系统状态栏与导航栏，浅色/深色无缝一体；
  - 流畅软键盘顶起与收起，无二次抖动与滞后；关键操作附带克制轻触觉反馈；
  - 代码块 `<pre>` `12px` 柔和圆角，代码块与宽表格加入 `overscroll-behavior-x: contain`，横向滑代码不易误触边缘返回手势。
- **原生级侧滑返回手势**：通过 `OnBackPressedDispatcher` 智能返回：先关二级弹窗/弹层 → 会话页返回侧边栏首页 → 首页双滑「再返回一次退到后台」（防误触退出、不回弹旧会话）。
- **麦克风 / 语音 & 相机权限**：完整实现 `WebChromeClient.onPermissionRequest` 动态授权与媒体播放配置，支持网页语音交互。
- **后台保活 & 悬浮系统通知**：
  - `dataSync` 前台保活服务 + 2 秒后台原生心跳；
  - 桥接网页 `Notification` API，并在后台任务完成/收到新回复或需要审批时弹出顶部悬浮通知（带最新回复摘要），自动忽略后台任务条（`N task running`）停止按钮防止误抑制通知；
  - 控制中心高级排障内置 **测试通知**、**悬浮设置**、**电池优化** 一键直达入口（适配小米澎湃 OS / MIUI 等国产系统）。
- **完整文件下载 & APK 一键安装**：支持 `https://`、`blob:`、`data:` 下载与真实文件名还原，内置 `REQUEST_INSTALL_PACKAGES` 权限与未知来源授权引导，点击「下载完成」通知即可直接安装更新。

### 📥 下载安装
前往 [Releases](https://github.com/EgbertLi/antigravity-mobile-android/releases) 页面下载最新版的 `Antigravity-Mobile-v*.apk` 直接安装即可。

### 🛠️ 本地编译
```bash
# 确保已配置 ANDROID_HOME 或 local.properties (sdk.dir=...)
./gradlew assembleRelease
```
产物位于 `app/build/outputs/apk/release/app-release.apk`。

---

## 🌐 English

### ✨ Highlights (v1.3.4)
- **Direct In-Frame File Downloads in `Remote Control` (New in v1.3.4)**: Enables `document_start` script injection in empty-hostname preview subframes (`blob:` / `about:srcdoc`), caches created `Blob` objects at `URL.createObjectURL` to defeat immediate `URL.revokeObjectURL` races, and synchronously intercepts attached/detached `<a>` clicks (including Shadow DOM, `anchor.click()`, `dispatchEvent('click')`, and `window.open`) directly into `saveBase64File` plus a new `downloadHttpFile` bridge — restoring reliable `.apk` / `.zip` downloads with accurate filenames inside `Remote Control`.
- **One-Tap `⋮` Project Row Menu & `Remote Control` Settings Guard (New in v1.3.4)**: Pairs left folder/cloud icons with right `+` icons across `Projects` rows to inject a `<span role="button">⋮</span>` menu button (opens native `Project Settings / Archive / Delete` menus for cloud projects with a single tap, and shows a clean Material 3 guidance dialog with one-tap name copy for local workspaces without a web menu); hides the cloud-only `Projects >` row inside `Remote Control` Settings iframes with an automatic timeout fallback.
- **`ask_question` Prompt Card Touch Polish & 2-Row Layout (v1.3.3)**: Refines header expand/collapse and close buttons (`32px` expanded / `30px` collapsed, neutral gray pills, zero slop overlap) with clear physical separation to prevent accidental closes, expands the header into two rows for full-width question titles, and separates the `Other` input row from right-aligned `34px` `Skip` / `Continue ↵` / `Submit` capsules to eliminate overlap and circle-squashing bugs.
- **Composer Stop Square Fix (v1.3.3)**: Detects pure-CSS Stop indicators (without `<svg>`) so the generating Stop button keeps a crisp `40×40` circular container with a centered `12×12` red rounded square instead of falling back to a stretched chip rectangle.
- **Built-In Usage & Quota Dashboard Sub-Page (v1.3.2)**: Adds a configurable local dashboard entry inside the Control Center (3-finger sheet & `Settings → Client Settings`) backed by a horizontal native sub-page and an **isolated secondary `WebView`** (keeps the main session alive, injects no main-site scripts, automatically persists auth cookies, and strips `?token=` query parameters before saving to `SharedPreferences` — zero hardcoded private URLs or secrets).
- **Two-Row File Preview Toolbar with Auto-Wrapping Paths (v1.3.2)**: Unwraps cramped file preview paths onto a dedicated full-width wrapping row across all file types (`.md`, source code, JSON, binaries, etc.), while keeping `Preview | Raw` on the left and enlarged action icons aligned flush right on Row 2.
- **Remote Control Host List Safety Polish (v1.3.2)**: Visually separates the top Refresh pill from padded host cards and guards the Delete button with a Material 3 confirmation modal to prevent accidental host removal.
- **Full Remote Control Mode Compatibility (v1.3.1)**: Uses all-frames `document_start` script injection and cross-frame `postMessage` synchronization so **Remote Control** workspaces receive the exact same Touch Comfort sizing, 3-card `Add Context` upload grid, edge-swipe back navigation, self-healing feedback-icon hiding with cross-frame top-bar spacing balance, and jitter-free Home list scrolling.
- **Modern App Icon & Polished Splash Screen**: Features a cobalt-to-indigo gradient icon with a frosted-white levitating ribbon `A` centered strictly inside Android's `66dp` adaptive safe zone, paired with a crisp monochrome status-bar notification icon (`ic_stat_antigravity`) and clip-free breathing splash animation.
- **Dual-Mode Material 3 Control Center (100% Hidden Until Needed)**:
  - **3-Finger Tap**: Opens a refined Jetpack Compose Material 3 Bottom Sheet from anywhere (reload, switch Google accounts, 3 core toggles, and collapsible diagnostics/URL settings);
  - **`Settings → Client Settings >`**: Pushes a seamless, zero-flash horizontal native sub-page (`< Back` returns cleanly to the web Settings list);
  - Automatically syncs with live Light/Dark web themes with zero permanent bottom navigation bar clutter.
- **Top `2dp` Smooth Loading Bar & Native Offline Retry Screen**: Subtle animated top progress bar that fades out cleanly on completion, plus a Material 3 offline/error fallback replacing Chrome's default error page.
- **Balanced Mobile Touch Comfort & Top-Bar Declutter**: Enlarges high-frequency mobile targets (top header icons, unified 40×40 circular `+` / permission shield / send composer buttons with 10px spacing, approval bars, conversation rows, and **`Queued Messages`** action buttons), hides the redundant top-bar `Send feedback` icon while rebalancing right-side spacing (keeping `Settings → Give Feedback`), and provides a live no-reload toggle.
- **3-Card Upload Grid in `Add Context` (Photos, Camera & Files)**: Redesigns the `+` `Add Context` bottom sheet into a 3-column card grid for **Photos** (Android Photo Picker multi-select), **Camera** (`FileProvider`), and **Files** above grouped workspace context rows (`Folder / Mentions / Actions`).
- **Mobile-Adapted `Project Settings` Sheet**: Keeps pure mobile layout everywhere; when tapping `Project Settings` on a project (or `Settings → Projects >`, which automatically jumps to your first project tab), smoothly presents full Project Settings (`Resources / + Add Resource`, `Add GitHub resources`, `Setup script`, `Delete Project`) in a single-column mobile layout with screen-clamped sub-popups and restores pure mobile mode on close.
- **Native Polish & Reading Comfort**: Live system-bar color sync, responsive IME keyboard handling without post-focus jiggle or close lag, subtle haptic feedback, `12px` rounded `<pre>` code blocks, and `overscroll-behavior-x: contain` on code blocks and wide tables to prevent accidental back-swipes.
- **Smart Edge-Swipe Back, Permissions, Notifications & Downloads**: Context-aware back navigation with double-back protection, runtime mic/camera permissions, `dataSync` foreground keep-alive with floating reply/approval alerts, and `https://` / `blob:` / `data:` downloads with 1-tap APK install flow.

### 🛠️ Building from Source
```bash
./gradlew assembleRelease
```

---

## ⚠️ Disclaimer / 免责声明
- **English**: This is an **unofficial, independent third-party open-source client** wrapper for the Google Antigravity web app. It is **not affiliated with, endorsed by, or sponsored by Google LLC**. All trademarks and web service content belong to their respective owners.
- **中文**：本项目为**非官方的独立第三方开源客户端**，仅对 Google Antigravity 网页端提供移动端 WebView 体验增强，与 Google LLC 无任何官方关联、背书或授权关系。所有商标及网页服务内容均归原权利人所有。

## 🙏 Credits & License
- Upstream project: [SucyMambavarang/antigravity_app](https://github.com/SucyMambavarang/antigravity_app) (MIT License)
- Licensed under the [MIT License](LICENSE).
