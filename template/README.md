# LSPosed 模块界面框架模板（Compose + COUI-Kit）

这不是一个能直接装的功能模块，是给**以后写新模块**用的脚手架：Gradle 工程、COUI 风格的设置界面、打包签名流程都已经调通，新模块直接改业务逻辑即可。

来源是 COUI 横幅精简（bannerlite 4.x）的工程——那套功能已经废弃，但界面框架和构建链是好用的，留着复用。

## 里面有什么

| 路径 | 用途 |
| --- | --- |
| `settings.gradle.kts` / `build.gradle.kts` / `gradle.properties` | Gradle 8.7 + AGP 8.6.1 + Kotlin，compileSdk 36，JDK 17 |
| `module/build.gradle.kts` | 模块 App 的构建配置，含 `aapt2FromMavenOverride` 等本机可用的绕行设置 |
| `module/src/main/kotlin/.../ui/ComposeSettingsActivity.kt` | **设置界面**：三个 Tab + HorizontalPager + 底部导航 + 分组卡片 + 开关/滑块/信息行 |
| `build.sh` | 命令行打包：aapt2 → javac → d8 → zipalign → apksigner |
| `BUILDING.md` | 构建细节与踩过的坑 |

## 直接用要注意

- `ComposeSettingsActivity.kt` 里有大量横幅专属内容（`Config.K_MERGE`、`Config.K_HIDE_HEADER` 等设置项、横幅说明页文案），新模块要替换成自己的配置项。
- Hook 部分的源码（`module/src/main/java/`）不建议照搬——那是横幅专用的强反射逻辑，且已经证明会误伤 SystemUI，新模块请重新写。
- 改包名前先确认 LSPosed 能刷新到新包名：装完要打开一次 LSPosed 管理器让它重新扫描，否则模块根本不加载。

## 构建要点

```bash
VERSION_CODE=100 VERSION_NAME=1.0 bash build.sh
```

Gradle 路线（本机可用）：

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64
./gradle-8.7/bin/gradle :module:assembleRelease --no-daemon
```

签名用的是 `/root/workspace/1dm/build/dsh.jks`（别名 `dsh`，口令 `dshmodule`），zipalign 记得加 `-P 16`。
