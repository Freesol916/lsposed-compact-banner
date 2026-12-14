# 全局简洁横幅（ColorOS 17）

<p align="center">
  <a href="https://github.com/Freesol916/lsposed-compact-banner/releases/latest">
    <img alt="Release" src="https://img.shields.io/github/v/release/Freesol916/lsposed-compact-banner?style=for-the-badge&labelColor=0d1117&color=00e5ff&logo=github&logoColor=white">
  </a>
  <a href="https://github.com/Freesol916/lsposed-compact-banner/releases">
    <img alt="Downloads" src="https://img.shields.io/github/downloads/Freesol916/lsposed-compact-banner/total?style=for-the-badge&labelColor=0d1117&color=39ff88&logo=android&logoColor=white">
  </a>
  <a href="https://github.com/Xposed-Modules-Repo/io.github.freesol916.compactbanner">
    <img alt="LSPosed" src="https://img.shields.io/badge/LSPosed-API%20102-a855f7?style=for-the-badge&labelColor=0d1117">
  </a>
  <img alt="Target" src="https://img.shields.io/badge/ColorOS%2017-ff5c8a?style=for-the-badge&labelColor=0d1117">
</p>

**简体中文** | [English](README.en.md)

## 功能

- **任何界面都用简洁横幅**：hook `FullScreenBannerHelper#isSimpleBannerEnable` 强制返回 true，不修改通知的布局与材质
- **上滑静音**：把横幅滑走后，该应用的通知横幅静音一段时间（预设 5 分钟 / 30 分钟 / 1 小时 / 6 小时 / 24 小时，也支持 1-1440 分钟自定义），期间通知仍进通知栏
- **点击不拉起小窗回复**：点击横幅只收起，不弹快捷回复小窗，避免误触
- **重启系统界面**：设置页内置按钮，先校验 root 再执行，改完 hooks 不用开终端
- **检查更新**：读 LSPosed 仓库最新 release 与本地版本比对，有新版本直接跳转下载

设置界面基于 Compose + [COUI-Kit](https://github.com/itoseo/COUI-Kit)，与 ColorOS 视觉一致。

把 ColorOS 的「**全屏时**显示简洁横幅通知」变成**任何界面都生效**的 LSPosed 模块。

系统自带那个开关只在顶层应用处于全屏（看视频、打游戏、开会）时才启用简洁横幅；
启用本模块后，不管你在桌面、聊天还是刷信息流，通知都以那条**小小的一行横幅**出现，
不再弹出一大块卡片。

- 作用域：仅 `com.android.systemui`（`staticScope=true`）
- 框架：LSPosed（LibXposed API 102）
- 适用：ColorOS 17 / Android 17（依赖的是下面这套 Oplus 横幅实现，其它版本大概率找不到类，模块会自动不生效）

> 关键词：简洁横幅 · 横幅通知 · heads-up · HUN · FullScreenBanner · ColorOS · Oplus · LSPosed · LibXposed

## 原理

ColorOS 17 的横幅有两条通道，都在 SystemUI 里：

- `com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper`
  - `isSimpleBannerEnable(NotificationEntry, Bundle)` —— 简洁横幅的总判定
  - `showBanner(entry)` —— 显示简洁横幅；`refreshTargetY()` 用「状态栏高度 + 间距」算位置，所以非全屏也能正确定位
- `com.oplus.systemui.statusbar.notification.collection.coordinator.OplusHeadsUpCoordinator`
  - `bindForAsyncHeadsUp(PostedEntry)` 里：判定为 true → `showBanner()` 然后 **直接 return**，普通 heads-up 被跳过

而 `isSimpleBannerEnable` 的原始条件是「横幅对当前用户开启 + 状态栏存在 + (横屏 / `HeadsUpHelper.getTopIsFullscreen()` / 当前应用强制 / extras 带 `force_simple_banner`) + 没有 fullScreenIntent + 标题或正文非空」。

「只在全屏可用」就是卡在 `getTopIsFullscreen()` 这一项。本模块只替换这一个判定：

- 强制返回 true → 走简洁横幅通道
- 但保留两个安全条件，避免副作用：
  1. `extras` 里 title 与 text 都为空时，交回原逻辑（否则会出现空白横幅）
  2. `Notification.fullScreenIntent != null` 时交回原逻辑（来电、闹钟这类要保持全屏界面，不能被压成一条）

没有改任何别的逻辑：媒体通知、被 snooze 的通知、VoIP 抑制规则等仍由系统决定。

## 安装

1. 安装 `dist/compactbanner-*.apk`
2. 在 LSPosed 管理器里启用「全局简洁横幅」，作用域勾选 **系统界面（com.android.systemui）**
3. 重启 SystemUI 或重启手机

自测：`adb shell am start -n io.github.freesol916.compactbanner/.TestActivity`
（发一条高优先级通知；Android 13+ 需要先 `pm grant io.github.freesol916.compactbanner android.permission.POST_NOTIFICATIONS`）

## 关闭

在 LSPosed 里停用模块并重启 SystemUI 即可，系统行为完全恢复原样（模块不改任何系统文件）。

## 构建

不需要 Gradle：

```bash
SDK=/path/to/sdk \
ANDROID_JAR=/path/to/android-12/android.jar \
JAVAJAR=/path/to/android-36/android.jar \
D8_JAR=/path/to/android-14/lib/d8.jar \
LIBX_CLASSES=/path/to/libxposed-api-102-classes \
./build.sh
```

产物在 `dist/`。详细说明见 [BUILDING.md](BUILDING.md)。

## 已知限制

- 只在 ColorOS 17 / Android 17 的 SystemUI 上验证；类名不存在时模块什么也不做（不会崩）
- 简洁横幅是独立窗口，位置固定在状态栏下方；与原生的 heads-up 相比少了展开/长按操作的手感差异
- 通知是否允许横幅仍由系统（应用横幅权限、渠道重要性）决定，模块只改**样式**

## 致谢

- [LSPosed](https://github.com/LSPosed/LSPosed) / [libxposed](https://github.com/libxposed/api) 提供的框架与 API

## 版本说明

仓库只保留 **1.0**：这一版是最稳的，把简洁横幅强行开到所有界面，不碰横幅内部的布局与材质。

曾经尝试过的 4.x 系列（COUI 横幅精简 `io.github.freesol916.bannerlite`）已经放弃——它为了压缩横幅面积去改 SystemUI 的视图树，反复出事：背景层被当成空容器隐藏、`collapseChain` 越界压到锁屏和状态栏。相关代码不再维护，只把其中的设置界面与构建框架保留在 [`template/`](template/README.md)，供以后写新模块复用。
