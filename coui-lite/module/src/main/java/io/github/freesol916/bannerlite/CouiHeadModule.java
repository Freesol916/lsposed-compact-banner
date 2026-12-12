package io.github.freesol916.bannerlite;

import android.content.SharedPreferences;

import io.github.libxposed.api.XposedModule;

/**
 * COUI 横幅通知精简 —— LibXposed API 102 入口。
 * 作用域：com.android.systemui（ColorOS 的横幅实现 com.oplus.systemui.notification.headsup.*）。
 * META-INF/xposed/java_init.list 指向本类，staticScope 由 module.prop 声明。
 */
public class CouiHeadModule extends XposedModule {

    public static final String TAG = "CouiHead";
    public static final String SYSTEMUI = "com.android.systemui";

    private static volatile XposedModule inst;

    @Override
    public void onPackageReady(PackageReadyParam param) {
        super.onPackageReady(param);
        String pkg = param.getPackageName();
        if (!SYSTEMUI.equals(pkg)) {
            return;
        }
        inst = this;
        try {
            SharedPreferences prefs = getRemotePreferences(Config.GROUP);
            Config.bind(prefs);
            log(3, TAG, "remote prefs bound: " + (prefs != null));
        } catch (Throwable t) {
            log(5, TAG, "remote prefs unavailable, using defaults: " + t);
        }
        String buildTag;
        try {
            android.content.pm.PackageInfo pi = null;
            buildTag = "4.15";
        } catch (Throwable t) {
            buildTag = "?";
        }
        log(3, TAG, "loaded into " + pkg + " (api=" + getApiVersion()
                + ", framework=" + getFrameworkName() + ", module=" + buildTag + ")");
        try {
            HeadUpHooks.install(this, param.getClassLoader());
            log(3, TAG, "hooks installed");
        } catch (Throwable t) {
            log(6, TAG, "install failed", t);
        }
    }

    public static XposedModule self() {
        return inst;
    }

    public static void log(String msg) {
        XposedModule m = inst;
        if (m != null) {
            m.log(4, TAG, msg);
        }
    }

    public static void log(String msg, Throwable t) {
        XposedModule m = inst;
        if (m != null) {
            m.log(6, TAG, msg, t);
        }
    }

    /** 同样的日志只打一次：横幅每帧都会重新 trim，不打节流会直接把 logcat 刷满。 */
    private static final java.util.HashSet<String> LOGGED = new java.util.HashSet<>();

    public static void logOnce(String key, String msg) {
        synchronized (LOGGED) {
            if (LOGGED.size() > 96) {
                LOGGED.clear();
            }
            if (!LOGGED.add(key)) {
                return;
            }
        }
        log(msg);
    }
}
