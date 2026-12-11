# COUI 横幅精简

<p>
  <img alt="android" src="https://img.shields.io/badge/ColorOS_17-Android_17_/SDK_37-374151?style=flat-square">
  <img alt="lsposed" src="https://img.shields.io/badge/LibXposed-API_102-7c3aed?style=flat-square">
  <img alt="version" src="https://img.shields.io/badge/version-4.2-2563eb?style=flat-square">
  <img alt="scope" src="https://img.shields.io/badge/scope-com.android.systemui-1f2937?style=flat-square">
  <img alt="license" src="https://img.shields.io/badge/license-Apache--2.0-16a34a?style=flat-square">
</p>

ColorOS 17 的通知横幅（heads-up）默认是一张大卡片：应用名、时间、群名、消息、浮窗回复按钮各占一行，挡屏幕，还容易误触跳进小窗。

这个模块把它压成一行，去掉多余按钮，并把模糊、透明度、液态玻璃光效这些材质参数开放出来调。

- 作用域：`com.android.systemui`（`staticScope=true`）
- 框架：LSPosed / LibXposed **API 102**
- 系统：ColorOS 17（Android 17，SDK 37），界面组件最低 API 34

## 能调什么

| 分类 | 功能 | 说明 |
|---|---|---|
| 文字 | 群名与消息合并一行 | 拼成「群名 · 消息」，超长自动省略 |
| 文字 | 隐藏横幅头部 | 去掉应用名、时间与箭头，保留头像 |
| 文字 | 点击横幅无反应 | 点击不触发小窗回复，只有下拉手势才拉出 |
| 文字 | 去除「浮窗回复」按钮 | 隐藏按钮并拦截浮窗回复入口 |
| 尺寸与行为 | 留白压缩 | 40–100%，越小越紧凑 |
| 尺寸与行为 | 横幅停留时长 | 0 = 跟随系统，1–30 秒自由设置 |
| 材质 | 背景模糊 | ColorOS 横幅材质模糊的开关 |
| 材质 | 液态玻璃光效 | 叠加顶部高光与细描边，模拟玻璃质感 |
| 材质 | 光效强度 | 0–100% |
| 材质 | 背景不透明度 | 10–100% |
| 形状 | 横幅圆角 | 0–40dp |
| 形状 | 左右边距 | 0–40dp |

## 怎么做

ColorOS 17 的横幅实现在 `com.oplus.systemui.notification.headsup.*`，全部按类名反射挂载，找不到类就跳过，不会让整个模块失效。

| Hook 点 | 用途 |
|---|---|
| `HeadsUpLayout.onViewAdded / onLayout / addView / updateChildren …` | 布局变化后调度一次视图修剪 |
| `HeadsUpLayout.startActionModeForChild` | 手势位移不足时返回 null → 点击无反应 |
| `HeadsUpLayout.setHeadsUpBlur` | 改写布尔参数 → 模糊开关 |
| `HeadsUpLayout.dispatchTouchEvent` | 只观察位移，区分点击与下拉 |
| `FloatingActionHelper.startActionMode` | 拦截浮窗回复入口 |
| `HeadsUpManagerImpl.showNotification` | 按包名屏蔽横幅；记录 key 供停留时长使用 |
| `HeadsUpManagerImpl.extendHeadsUp` | 周期性保活，实现自定义停留时长 |
| `ExpandableNotificationRow.setHeadsUp` | 兜底触发器 |

视图修剪按资源 id 精确处理，不靠坐标猜：

```
id=notification_top_line   → GONE（应用名 + 时间）
id=expand_button           → GONE（∨ 箭头）
id=alternate_expand_target → GONE（232×224 的展开热区，顶部空白的真正来源）
id=actions_container       → GONE（空的按钮区）
id=icon                    → 保留（头像）
id=title + id=text         → 合并成一行
```

合并时先看 `id=title` 的文本里有没有 `\n`。ColorOS 有时把「群名 + 消息」塞进同一个 TextView，直接 `singleLine` 会把消息截掉，所以有换行时先拼成「群名 · 消息」再收成一行。

## 界面

设置界面用 [COUI-Kit](https://github.com/itoseo/COUI-Kit)（`io.github.itoseo:coui`，Android Jetpack Compose 的 ColorOS 组件库）构建：

- `CouiTheme` + `Scaffold` + `NavigationBar`（三个 Tab：内容 / 外观 / 关于）
- `Group` / `Item` / `Divider` / `Switch` / `Slider` / `Text(CouiTextKind.*)`
- 大标题用 `CouiTextKind.HomeTitle`（40sp semibold），与 ColorOS 设置页一致
- 无 ActionBar，标题由 Compose 绘制；应用图标为自适应图标，系统会自动裁圆

## 安装

1. 安装 Release 里的 APK（最新 `bannerlite-4.2`）
2. LSPosed 中启用模块，作用域勾选 **系统界面**（`com.android.systemui`）
3. 重启一次 System UI
4. 打开模块 App 调参，改动即时生效，不用再重启

## 构建

见 [BUILDING.md](BUILDING.md)，或直接跑：

```bash
./build.sh
```

产物在 `dist/`。

## 已知情况

- 只适配 ColorOS 17 的横幅实现。其它 ROM 上模块会正常加载但找不到目标类，等于不生效
- APK 约 22 MB，Compose 运行时占大头
- 每台机器安装路径不同，LSPosed 记录的模块路径如果没自动更新，要在管理器里重新勾选一次

## 许可

Apache License 2.0
