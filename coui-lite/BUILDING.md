# 构建说明

## 环境要求

| 项 | 版本 | 说明 |
|---|---|---|
| JDK | **17** | AGP 的 `JdkImageTransform` 需要 `jlink`；JDK 21 若只装了 JRE 会失败 |
| Gradle | 8.7 | `settings.gradle.kts` 用 AGP 8.6.1，对应 Gradle 8.7 |
| Android SDK | platform 36 + build-tools 34 | `compileSdk = 36` |
| aapt2 | **aarch64 / x86_64 视宿主机** | 见下方「ARM 机器」 |
| Kotlin | 2.4.10 | 插件版本写在根 `build.gradle.kts` |

## 普通机器

```bash
export JAVA_HOME=/path/to/jdk-17
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle :module:assembleRelease
```

## ARM（aarch64）机器

Google 只发布 x86_64 的 aapt2，ARM 上 AGP 自带的会报 `Daemon startup failed`。
用第三方 aarch64 构建替换：

```bash
# 例如 Lzhiyong/android-sdk-tools 的 android-sdk-tools-static-aarch64.zip
unzip android-sdk-tools-static-aarch64.zip -d armtools
echo "android.aapt2FromMavenOverride=$PWD/armtools/build-tools/aapt2" >> gradle.properties
```

## 打包对齐与签名

Android 15+ 要求未压缩的 `.so` 按 16 KB 页对齐，否则安装后弹「此应用不符合 16 KB 对齐要求」：

```bash
zipalign -f -P 16 4 module/build/outputs/apk/release/module-release-unsigned.apk aligned.apk
apksigner sign --ks your.jks --out dist/couiheadsup.apk aligned.apk
```

`-P 16` 不能和 `-p` 同时用。

## 一键构建

```bash
./build.sh
```

脚本会依次执行：Gradle assembleRelease → 16 KB 对齐 → 签名 → 输出到 `dist/`。
签名用仓库外的 keystore，通过环境变量传入：

```bash
KEYSTORE=/path/to/key.jks KS_PASS=xxx KEY_PASS=xxx ./build.sh
```
