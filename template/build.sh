#!/bin/bash
# COUI 横幅精简 —— 构建脚本
# 依赖：JDK 17、Gradle 8.7、Android SDK(platform 36 / build-tools 34)、aapt2(见 BUILDING.md)
set -euo pipefail

BASE=$(cd "$(dirname "$0")" && pwd)
cd "$BASE"

GRADLE=${GRADLE:-gradle}
KEYSTORE=${KEYSTORE:-$HOME/.android/release.jks}
KS_PASS=${KS_PASS:-}
KEY_PASS=${KEY_PASS:-$KS_PASS}
OUT=$BASE/dist
VERSION=${VERSION:-2.9}

echo "== 1. 编译 release APK"
"$GRADLE" :module:assembleRelease --no-daemon --console=plain

UNSIGNED=$BASE/module/build/outputs/apk/release/module-release-unsigned.apk
[ -f "$UNSIGNED" ] || { echo "找不到 $UNSIGNED"; exit 1; }

echo "== 2. 16 KB 页对齐"
ZIPALIGN=${ZIPALIGN:-zipalign}
"$ZIPALIGN" -f -P 16 4 "$UNSIGNED" "$OUT/aligned.apk"

echo "== 3. 签名"
if [ ! -f "$KEYSTORE" ]; then
  echo "缺少 keystore：$KEYSTORE（可用 KEYSTORE=/path/to/key.jks 指定）"
  exit 1
fi
apksigner sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$OUT/couiheadsup-$VERSION.apk" \
  "$OUT/aligned.apk"

rm -f "$OUT/aligned.apk"
ls -lh "$OUT/couiheadsup-$VERSION.apk"
echo "== OK"
