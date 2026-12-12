package io.github.freesol916.compactbanner;

import android.os.Bundle;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 全局简洁横幅（ColorOS 17 / Android 17）
 *
 * 背景：ColorOS 的「全屏时显示简洁横幅通知」只在顶层应用全屏时才启用，
 * 真正的实现是 com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper
 * 的 isSimpleBannerEnable(NotificationEntry, Bundle)：
 *   OplusHeadsUpCoordinator.bindForAsyncHeadsUp() 里 if (isSimpleBannerEnable) -> showBanner() 并 return，
 *   也就是走「简洁横幅」就会跳过普通 heads-up。
 *
 * 本模块把这个判定强制为 true，从而任何界面都用简洁横幅。
 */
public class CompactBannerModule extends XposedModule {

    private static final String TAG = "CompactBanner";
    private static final String TARGET_PKG = "com.android.systemui";

    private static final String CLS_BANNER_HELPER =
            "com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper";
    private static final String CLS_ENTRY =
            "com.android.systemui.statusbar.notification.collection.NotificationEntry";

    @Override
    public void onPackageReady(PackageReadyParam param) {
        super.onPackageReady(param);
        String pkg = param.getPackageName();
        if (!TARGET_PKG.equals(pkg)) {
            return;
        }
        log(3, TAG, "loaded into " + pkg + " (api=" + getApiVersion() + ", framework=" + getFrameworkName() + ")");
        try {
            install(param.getClassLoader());
            log(3, TAG, "hooks installed");
        } catch (Throwable t) {
            log(6, TAG, "install failed: " + t, t);
        }
    }

    private void install(ClassLoader cl) throws Throwable {
        Class<?> helper = Class.forName(CLS_BANNER_HELPER, false, cl);
        Class<?> entry = Class.forName(CLS_ENTRY, false, cl);

        Method m = helper.getDeclaredMethod("isSimpleBannerEnable", entry, Bundle.class);
        m.setAccessible(true);
        hook(m)
                .setId("compact_banner.always_simple")
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    // 全屏意图（来电/闹钟等）保持系统原逻辑，避免把全屏来电界面压缩成横幅
                    if (hasFullScreenIntent(chain.getArg(0))) {
                        return chain.proceed();
                    }
                    boolean forced = true;
                    Object arg = chain.getArg(1);
                    if (arg instanceof Bundle) {
                        Bundle extras = (Bundle) arg;
                        CharSequence title = extras.getCharSequence("android.title");
                        CharSequence text = extras.getCharSequence("android.text");
                        if (isEmpty(title) && isEmpty(text)) {
                            forced = false;
                        }
                    }
                    int n = CALLS.incrementAndGet();
                    if (n <= 8 || n % 20 == 0) {
                        log(3, TAG, "isSimpleBannerEnable #" + n + " -> " + (forced ? "true(forced)" : "orig"));
                    }
                    return forced ? (Object) Boolean.TRUE : chain.proceed();
                });
        log(3, TAG, "hooked " + CLS_BANNER_HELPER + "#isSimpleBannerEnable");
    }

    private static final java.util.concurrent.atomic.AtomicInteger CALLS =
            new java.util.concurrent.atomic.AtomicInteger();

    private static boolean hasFullScreenIntent(Object entry) {
        if (entry == null) {
            return false;
        }
        try {
            Object sbn = entry.getClass().getMethod("getSbn").invoke(entry);
            if (sbn == null) {
                return false;
            }
            Object n = sbn.getClass().getMethod("getNotification").invoke(sbn);
            if (n instanceof android.app.Notification) {
                return ((android.app.Notification) n).fullScreenIntent != null;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isEmpty(CharSequence s) {
        return s == null || s.length() == 0;
    }
}
