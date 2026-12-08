package io.github.freesol916.bannerlite;

import android.view.View;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * ColorOS 横幅通知（HeadsUp）的 hook 安装。
 *
 * 目标实现（ColorOS 17 / Android 17 SystemUI）：
 *   com.oplus.systemui.notification.headsup.windowframe.HeadsUpLayout      ← 横幅容器（FrameLayout）
 *   com.oplus.systemui.notification.headsup.windowframe.HeadsUpContainerWindow
 *   com.oplus.systemui.notification.headsup.FloatingActionHelper         ← 浮窗回复（长按/点「浮窗回复」时进入浮动窗口）
 *   com.android.systemui.statusbar.notification.row.ExpandableNotificationRow ← 通知行视图
 *
 * 所有 hook 都用反射按「类名 + 方法名」挂载，找不到就跳过，避免版本差异导致整模块失效。
 */
final class HeadUpHooks {

    static final String CLS_HEADSUP_LAYOUT =
            "com.oplus.systemui.notification.headsup.windowframe.HeadsUpLayout";
    static final String CLS_HEADSUP_CONTAINER =
            "com.oplus.systemui.notification.headsup.windowframe.HeadsUpContainerWindow";
    static final String CLS_FLOATING_ACTION =
            "com.oplus.systemui.notification.headsup.FloatingActionHelper";
    static final String CLS_HUN_MANAGER =
            "com.android.systemui.statusbar.notification.headsup.HeadsUpManagerImpl";
    static final String CLS_OPLUS_HUN_MANAGER =
            "com.oplus.systemui.notification.headsup.OplusHeadsUpManagerExImpl";
    static final String CLS_BG_EXT =
            "com.oplus.systemui.statusbar.notification.row.NotificationBackgroundViewExtImp";
    static final String CLS_BACKGROUND_VIEW =
            "com.android.systemui.statusbar.notification.row.NotificationBackgroundView";
    static final String CLS_EXPANDABLE_ROW =
            "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow";

    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
    private static volatile Object hunManager;
    private static final java.util.WeakHashMap<View, Boolean> KEEP_ALIVE = new java.util.WeakHashMap<>();

    private HeadUpHooks() {
    }

    static void install(XposedModule m, ClassLoader cl) {
        // 1. 横幅容器：布局变化后修剪内容 + 限制高度
        Class<?> layout = load(cl, CLS_HEADSUP_LAYOUT);
        if (layout != null) {
            hookViewTriggers(m, layout, "HeadsUpLayout");
        } else {
            m.log(5, CouiHeadModule.TAG, "HeadsUpLayout not found: " + CLS_HEADSUP_LAYOUT);
        }

        // 2. 浮窗回复：拦截进入浮动回复窗口的入口
        Class<?> floating = load(cl, CLS_FLOATING_ACTION);
        if (floating != null) {
            hookFloating(m, floating);
        } else {
            m.log(5, CouiHeadModule.TAG, "FloatingActionHelper not found");
        }

        // 2.5 触摸行为：点击无反应 / 下拉才拉出小窗
        if (layout != null) {
            hookTouch(m, layout);
        }

        // 2.8 背景模糊：ColorOS 用 setHeadsUpBlur 控制横幅材质模糊
        if (layout != null) {
            hookNamed(m, layout, "setHeadsUpBlur", chain -> {
                if (!Config.enabled()) {
                    return chain.proceed();
                }
                java.util.List<Object> args = new java.util.ArrayList<>(chain.getArgs());
                boolean touched = false;
                for (int i = 0; i < args.size(); i++) {
                    if (args.get(i) instanceof Boolean) {
                        args.set(i, Config.blurEnabled());
                        touched = true;
                        break;
                    }
                }
                if (touched) {
                    CouiHeadModule.logOnce("blur:" + Config.blurEnabled(),
                            "headsUpBlur forced to " + Config.blurEnabled());
                    return chain.proceed(args.toArray());
                }
                return chain.proceed();
            }, "HeadsUpLayout.setHeadsUpBlur");
        }

        // 2.9 材质：系统会反复调用 setRadius / setDrawableAlpha / setBlurBackgroundEnabled
        //     覆盖外观，所以必须在这个入口改写参数，而不是设置一次。
        Class<?> bgView = load(cl, CLS_BACKGROUND_VIEW);
        if (bgView != null) {
            installMaterialHooks(m, bgView);
        } else {
            m.log(5, CouiHeadModule.TAG, "NotificationBackgroundView not found");
        }

        // 2.95 液态玻璃：接管 ColorOS 真正绘制材质的入口
        //      NotificationBackgroundViewExtImp.draw(Canvas, Drawable)
        //      在系统绘制完之后叠加高光与描边，才能保证不被后续重绘覆盖。
        Class<?> bgExt = load(cl, CLS_BG_EXT);
        if (bgExt != null) {
            hookNamed(m, bgExt, "draw", chain -> {
                Object result = chain.proceed();
                if (Config.enabled() && Config.glassEnabled()) {
                    try {
                        Object canvas = chain.getArg(0);
                        Object drawable = chain.getArg(1);
                        if (canvas instanceof android.graphics.Canvas
                                && drawable instanceof android.graphics.drawable.Drawable) {
                            BannerLook.drawGlassOverlay(
                                    (android.graphics.Canvas) canvas,
                                    (android.graphics.drawable.Drawable) drawable,
                                    chain.getThisObject());
                        }
                    } catch (Throwable t) {
                        CouiHeadModule.log("glass overlay failed", t);
                    }
                }
                return result;
            }, "NotificationBackgroundViewExtImp.draw");
        } else {
            m.log(5, CouiHeadModule.TAG, "NotificationBackgroundViewExtImp not found");
        }

        // 3. 横幅管理器：按应用屏蔽 / 常驻延长
        installManagerHooks(m, cl);

        // 4. 兜底触发器：通知行被标记为 heads up 时，延迟修剪一次
        Class<?> row = load(cl, CLS_EXPANDABLE_ROW);
        if (row != null) {
            hookNamed(m, row, "setHeadsUp", chain -> {
                Object r = chain.proceed();
                if (Boolean.TRUE.equals(chain.getArg(0))) {
                    schedule((View) chain.getThisObject());
                }
                return r;
            }, "ExpandableNotificationRow.setHeadsUp");
            hookNamed(m, row, "onNotificationUpdated", chain -> {
                Object r = chain.proceed();
                schedule((View) chain.getThisObject());
                return r;
            }, "ExpandableNotificationRow.onNotificationUpdated");
        }
    }

    /** 圆角 / 透明度 / 模糊：在系统每次写入时把参数换成用户配置值。 */
    private static void installMaterialHooks(XposedModule m, Class<?> bgView) {
        hookNamed(m, bgView, "setRadius", chain -> {
            if (!Config.enabled() || Config.radiusDp() <= 0) {
                return chain.proceed();
            }
            java.util.List<Object> args = new java.util.ArrayList<>(chain.getArgs());
            float r = Config.radiusDp() * densityOf(chain.getThisObject());
            for (int i = 0; i < Math.min(2, args.size()); i++) {
                if (args.get(i) instanceof Float) {
                    args.set(i, r);
                }
            }
            CouiHeadModule.logOnce("radius:" + Config.radiusDp(),
                    "setRadius overridden to " + Config.radiusDp() + "dp");
            return chain.proceed(args.toArray());
        }, "NotificationBackgroundView.setRadius");

        hookNamed(m, bgView, "setDrawableAlpha", chain -> {
            if (!Config.enabled() || Config.bgAlpha() >= 100) {
                return chain.proceed();
            }
            CouiHeadModule.logOnce("alpha:" + Config.bgAlpha(),
                    "setDrawableAlpha overridden to " + Config.bgAlpha() + "%");
            return chain.proceed(new Object[]{Config.bgAlpha() * 255 / 100});
        }, "NotificationBackgroundView.setDrawableAlpha");

        hookNamed(m, bgView, "setBlurBackgroundEnabled", chain -> {
            if (!Config.enabled()) {
                return chain.proceed();
            }
            CouiHeadModule.logOnce("blur:" + Config.blurEnabled(),
                    "setBlurBackgroundEnabled overridden to " + Config.blurEnabled());
            return chain.proceed(new Object[]{Config.blurEnabled()});
        }, "NotificationBackgroundView.setBlurBackgroundEnabled");
    }

    private static float densityOf(Object view) {
        if (view instanceof View) {
            return ((View) view).getResources().getDisplayMetrics().density;
        }
        return 3f;
    }

    /**
     * 横幅管理器（com.android.systemui...headsup.HeadsUpManagerImpl）：
     *  - showNotification(entry) 前按包名黑名单直接吞掉，横幅不弹；
     *  - 保存实例，配合 extendHeadsUp() 实现「常驻不自动消失」。
     */
    private static void installManagerHooks(XposedModule m, ClassLoader cl) {
        Class<?> manager = load(cl, CLS_HUN_MANAGER);
        if (manager == null) {
            manager = load(cl, CLS_OPLUS_HUN_MANAGER);
        }
        if (manager == null) {
            m.log(5, CouiHeadModule.TAG, "HeadsUpManagerImpl not found");
            return;
        }
        final Class<?> mgrClass = manager;
        for (Constructor<?> c : mgrClass.getDeclaredConstructors()) {
            try {
                m.hook(c)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object r = chain.proceed();
                            hunManager = chain.getThisObject();
                            BannerTimeout.bind(hunManager);
                            return r;
                        });
            } catch (Throwable ignore) {
            }
        }
        hookNamed(m, mgrClass, "showNotification", chain -> {
            Object entry = chain.getArgs().isEmpty() ? null : chain.getArg(0);
            if (Config.enabled()) {
                String pkg = packageOf(entry);
                if (pkg != null && Config.isBlocked(pkg)) {
                    CouiHeadModule.log("blocked heads-up from " + pkg);
                    return null;
                }
            }
            Object r = chain.proceed();
            if (Config.enabled() && Config.dwellSec() > 0) {
                BannerTimeout.onShown(keyOf(entry));
            }
            return r;
        }, "HeadsUpManagerImpl.showNotification");
    }

    /** 从 NotificationEntry 里取 key（0|包名|id|uid|tag）。 */
    static String keyOf(Object entry) {
        if (entry == null) {
            return null;
        }
        try {
            Object key = entry.getClass().getMethod("getKey").invoke(entry);
            if (key instanceof String) {
                return (String) key;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 从 NotificationEntry 里取包名（getKey() / getSbn() 两条路）。 */
    static String packageOf(Object entry) {
        if (entry == null) {
            return null;
        }
        try {
            Object key = entry.getClass().getMethod("getKey").invoke(entry);
            if (key instanceof String) {
                String[] parts = ((String) key).split("\\|");
                if (parts.length > 1) {
                    return parts[1];
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Object sbn = entry.getClass().getMethod("getSbn").invoke(entry);
            if (sbn != null) {
                Object pkg = sbn.getClass().getMethod("getPackageName").invoke(sbn);
                if (pkg instanceof String) {
                    return (String) pkg;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 常驻：横幅显示期间周期性调用 extendHeadsUp()，让它不走到自动消失。 */
    static void startKeepAlive(final View root) {
        if (root == null || !Config.enabled() || !Config.keepAlive()) {
            return;
        }
        if (KEEP_ALIVE.put(root, Boolean.TRUE) != null) {
            return;   // 已经在循环里，别叠
        }
        root.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!Config.keepAlive() || !root.isAttachedToWindow()) {
                    return;
                }
                Object mgr = hunManager;
                if (mgr != null) {
                    try {
                        mgr.getClass().getMethod("extendHeadsUp").invoke(mgr);
                    } catch (Throwable ignored) {
                    }
                }
                root.postDelayed(this, 1200);
            }
        }, 1200);
    }

    /** HeadsUpLayout 上所有可能代表「内容/尺寸变了」的方法，统一在返回后调度一次修剪。 */
    private static void hookViewTriggers(XposedModule m, Class<?> cls, String tag) {
        String[] names = {
                "onMeasure", "onLayout", "onViewAdded", "onViewAddedInternal",
                "addView", "updateChildren", "onHeightChanged", "requestChildrenUpdate",
                "onAttachedToWindow", "onConfigurationChanged"
        };
        for (String name : names) {
            hookNamed(m, cls, name, chain -> {
                Object r = chain.proceed();
                View self = (View) chain.getThisObject();
                if ("onMeasure".equals(name)) {
                    BannerTrimmer.clampHeight(self);
                }
                schedule(self);
                return r;
            }, tag + "." + name);
        }
        // 所有构造器：横幅实例一建立就挂监听，抢在第一次绘制前
        for (Constructor<?> c : cls.getDeclaredConstructors()) {
            try {
                m.hook(c)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(chain -> {
                            Object r = chain.proceed();
                            schedule((View) chain.getThisObject());
                            return r;
                        });
            } catch (Throwable ignore) {
                // 某些构造器无法 hook，跳过
            }
        }
    }

    private static void hookFloating(XposedModule m, Class<?> cls) {
        hookNamed(m, cls, "startActionMode", chain -> {
            if (!Config.enabled()) {
                return chain.proceed();
            }
            boolean drag = BannerTouch.isDragGesture();
            if (Config.blockClick() && !drag) {
                CouiHeadModule.log("FloatingActionHelper.startActionMode blocked (tap)");
                return null;
            }
            if (Config.hideReply() && !drag) {
                CouiHeadModule.log("FloatingActionHelper.startActionMode blocked (hideReply)");
                return null;
            }
            return chain.proceed();
        }, "FloatingActionHelper.startActionMode");
    }

    /**
     * 触摸分流：
     *  - dispatchTouchEvent 里记录手势位移（只观察，不消费）；
     *  - startActionModeForChild 是「点击横幅弹浮窗回复」的入口，非下拉手势时直接返回 null。
     */
    private static void hookTouch(XposedModule m, Class<?> cls) {
        hookNamed(m, cls, "dispatchTouchEvent", chain -> {
            Object arg = chain.getArg(0);
            if (arg instanceof android.view.MotionEvent) {
                BannerTouch.observe((android.view.MotionEvent) arg);
            }
            return chain.proceed();
        }, "HeadsUpLayout.dispatchTouchEvent");

        hookNamed(m, cls, "startActionModeForChild", chain -> {
            if (Config.enabled() && Config.blockClick() && !BannerTouch.isDragGesture()) {
                CouiHeadModule.log("startActionModeForChild blocked (tap)");
                return null;
            }
            return chain.proceed();
        }, "HeadsUpLayout.startActionModeForChild");
    }

    /** 按方法名 hook 全部同名重载。 */
    static void hookNamed(XposedModule m, Class<?> cls, String name, XposedInterface.Hooker body, String tag) {
        int ok = 0;
        for (Method method : cls.getDeclaredMethods()) {
            if (!method.getName().equals(name)) {
                continue;
            }
            try {
                m.hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(body);
                ok++;
            } catch (Throwable t) {
                // 抽象方法 / native 方法 hook 失败，忽略
            }
        }
        if (ok == 0) {
            m.log(4, CouiHeadModule.TAG, "hook missed: " + tag);
        }
    }

    static Class<?> load(ClassLoader cl, String name) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 合并同一帧内的多次触发，避免布局循环。 */
    static void schedule(View v) {
        if (v == null || !Config.enabled()) {
            return;
        }
        v.postDelayed(() -> {
            if (!IN_FLIGHT.compareAndSet(false, true)) {
                return;
            }
            try {
                BannerTrimmer.trim(v);
            } finally {
                IN_FLIGHT.set(false);
            }
        }, 120);
    }
}
