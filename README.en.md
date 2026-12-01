# Global Compact Banner (ColorOS 17)

[简体中文](README.md) | **English**

An LSPosed module that makes ColorOS's **compact heads-up notification** available everywhere,
not only while an app is fullscreen.

ColorOS ships a switch "Show compact banner in fullscreen". This module forces the compact
banner path for every notification, in every app, on every screen.

- Scope: `com.android.systemui` only (`staticScope=true`)
- Framework: LSPosed (LibXposed API 102)
- Tested on: ColorOS 17 / Android 17

## How it works

SystemUI has two banner paths:

- `com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper`
  - `isSimpleBannerEnable(NotificationEntry, Bundle)` decides whether the compact banner is used
  - `showBanner(entry)` shows it; `refreshTargetY()` positions it below the status bar
- `com.oplus.systemui.statusbar.notification.collection.coordinator.OplusHeadsUpCoordinator`
  - `bindForAsyncHeadsUp(PostedEntry)`: if the helper says yes -> `showBanner()` and **return**, so the normal heads-up never appears

The original decision requires `HeadsUpHelper.getTopIsFullscreen()`, which is why it only worked
in fullscreen. The module replaces exactly that one decision:

- force it to `true`
- keep two safety guards: (1) notifications without title and text fall back to the original logic,
  (2) notifications with a `fullScreenIntent` (incoming calls, alarms) are left untouched

Nothing else is patched: media notifications, snoozed notifications and VoIP suppression still
follow the stock rules.

## Install

1. Install `dist/compactbanner-*.apk`
2. Enable it in LSPosed and tick the **System UI** scope
3. Restart System UI (or reboot)

Self test: `adb shell am start -n io.github.freesol916.compactbanner/.TestActivity`
(Android 13+ needs `pm grant io.github.freesol916.compactbanner android.permission.POST_NOTIFICATIONS`)

## Disable

Disable the module in LSPosed and restart System UI. No system files are modified.

## Build

No Gradle required, see [BUILDING.en.md](BUILDING.en.md).

## Limitations

- Verified on ColorOS 17 / Android 17 only; on other ROMs the target classes are missing and the module does nothing
- The compact banner is a separate window pinned below the status bar, so it feels slightly different from the stock heads-up
- Whether an app may banner at all is still decided by the system; the module only changes the style
