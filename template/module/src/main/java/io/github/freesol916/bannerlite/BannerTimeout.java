package io.github.freesol916.bannerlite;

import android.os.Handler;
import android.os.Looper;

/**
 * 横幅停留时长控制。
 *
 * 思路：不去猜 ColorOS 内部超时字段，而是自己计时——
 *  - 横幅出现时记下 key 和时间；
 *  - 每 500ms 调一次 HeadsUpManagerImpl.extendHeadsUp() 保活（比系统默认长也不会消失）；
 *  - 到达设定秒数后调 removeNotification(key, true, reason) 立即收起。
 *
 * 这样设 1 秒能比系统默认更早收起，设 30 秒也能一直挂着，两端都自由。
 */
public final class BannerTimeout {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile Object manager;
    private static volatile String currentKey;
    private static volatile long shownAt;
    private static Runnable loop;

    private BannerTimeout() {
    }

    static void bind(Object mgr) {
        manager = mgr;
    }

    /** 横幅出现时调用。dwellSec <= 0 表示跟随系统默认时长。 */
    static void onShown(String key) {
        if (!Config.enabled() || key == null) {
            return;
        }
        final int dwellSec = Config.dwellSec();
        if (dwellSec <= 0) {
            return;
        }
        currentKey = key;
        shownAt = System.currentTimeMillis();
        stopLoop();

        loop = new Runnable() {
            @Override
            public void run() {
                Object mgr = manager;
                String key = currentKey;
                if (mgr == null || key == null || !key.equals(currentKey)) {
                    return;
                }
                long elapsed = System.currentTimeMillis() - shownAt;
                if (elapsed >= dwellSec * 1000L) {
                    dismiss(mgr, key, dwellSec);
                    currentKey = null;
                    return;
                }
                extend(mgr);
                MAIN.postDelayed(this, 500);
            }
        };
        MAIN.postDelayed(loop, 500);
        CouiHeadModule.log("banner dwell timer start: " + dwellSec + "s / " + key);
    }

    static void stopLoop() {
        if (loop != null) {
            MAIN.removeCallbacks(loop);
            loop = null;
        }
    }

    private static void extend(Object mgr) {
        try {
            mgr.getClass().getMethod("extendHeadsUp").invoke(mgr);
        } catch (Throwable ignored) {
        }
    }

    private static void dismiss(Object mgr, String key, int dwellSec) {
        try {
            Object r = mgr.getClass()
                    .getMethod("removeNotification", String.class, boolean.class, String.class)
                    .invoke(mgr, key, true, "COUI_TIMEOUT");
            CouiHeadModule.log("banner dismissed after " + dwellSec + "s: " + key + " (ret=" + r + ")");
        } catch (Throwable t) {
            CouiHeadModule.log("dismiss failed", t);
        }
    }
}
