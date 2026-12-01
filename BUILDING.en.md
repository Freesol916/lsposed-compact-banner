# Building

No Gradle: `build.sh` assembles the APK with the Android build-tools directly.

## Requirements

| Item | Purpose |
|---|---|
| `aapt2` | compile/link resources |
| `zipalign`, `apksigner` | align and sign |
| JDK 11+ | `javac`, `java` |
| `android.jar` | link platform; use API 31/32 for `aapt2` |
| `d8.jar` | dex conversion (run via `java -cp`) |
| LibXposed API 102 `classes` | `io.github.libxposed.api.*` |

Note: Debian's `aapt2 2.19` only accepts `android.jar` for API <= 32 (newer ones fail with
`entry offsets overlap`), so link with API 31/32 while compiling `javac`/`d8` against a newer jar.

## Run

```bash
SDK=/path/to/sdk \
ANDROID_JAR=$SDK/android-12/android.jar \
JAVAJAR=$SDK/android-36/android.jar \
D8_JAR=$SDK/android-14/lib/d8.jar \
LIBX_CLASSES=/path/to/libxposed/classes \
KEYSTORE=/path/to/your.jks \
./build.sh
```

Without `KEYSTORE` the script generates a throwaway one (`build/dsh.jks`, password `dshmodule`).
Use your own key for releases: LSPosed identifies modules by signature, so changing it requires a reinstall.

Output: `dist/compactbanner-<versionName>.apk`.
