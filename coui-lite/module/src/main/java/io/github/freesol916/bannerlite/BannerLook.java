package io.github.freesol916.bannerlite;

import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

import java.lang.reflect.Method;

/**
 * 横幅材质与形状。
 *
 * ColorOS 的横幅背景是 {@code NotificationBackgroundView}（id=backgroundNormal），它自己 onDraw
 * 画背景，{@code getBackground()} 返回 null —— 所以必须走它自己的公开接口：
 *
 * <pre>
 * setBlurBackgroundEnabled(boolean)   背景模糊开关
 * setDrawableAlpha(int)               背景不透明度
 * setRadius(float, float, boolean)    圆角
 * setCustomBackground(Drawable)       自定义背景（预留，当前未启用）
 * </pre>
 *
 * 每一项都会打日志说明是否真的调用成功，避免“看起来改了但其实没生效”。
 */
public final class BannerLook {

    private static final java.util.HashSet<String> LOGGED = new java.util.HashSet<>();

    private BannerLook() {
    }

    public static void apply(View root) {
        if (root == null || !Config.enabled()) {
            return;
        }
        View bg = findBackgroundView(root);
        if (bg == null) {
            logOnce("no-bg", "NotificationBackgroundView not found");
            return;
        }
        float density = root.getResources().getDisplayMetrics().density;

        boolean blurOk = invoke(bg, "setBlurBackgroundEnabled", new Class<?>[]{boolean.class},
                Config.blurEnabled());
        logOnce("blur:" + Config.blurEnabled(),
                "setBlurBackgroundEnabled(" + Config.blurEnabled() + ") ok=" + blurOk);

        // 不透明度要无条件写一次：系统启动横幅时可能自带一个很低的 alpha，
        // 只在 <100% 时才设置会让「100%」这种默认值变成没人管，横幅就透成一片。
        int alphaPct = Config.bgAlpha();
        boolean alphaOk = invoke(bg, "setDrawableAlpha", new Class<?>[]{int.class},
                alphaPct * 255 / 100);
        logOnce("alpha:" + alphaPct, "setDrawableAlpha(" + alphaPct + "%) ok=" + alphaOk);

        int radiusDp = Config.radiusDp();
        if (radiusDp > 0) {
            float r = radiusDp * density;
            boolean ok = invoke(bg, "setRadius", new Class<?>[]{float.class, float.class, boolean.class},
                    r, r, Boolean.FALSE);
            logOnce("radius:" + radiusDp, "setRadius(" + radiusDp + "dp) ok=" + ok);
        }

        int marginDp = Config.marginDp();
        if (marginDp > 0) {
            android.view.ViewGroup.LayoutParams lp = root.getLayoutParams();
            if (lp instanceof android.view.ViewGroup.MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) lp;
                int m = Math.round(marginDp * density);
                if (mlp.leftMargin != m || mlp.rightMargin != m) {
                    mlp.leftMargin = m;
                    mlp.rightMargin = m;
                    root.setLayoutParams(mlp);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 工具

    private static Object call(View v, String name, Class<?>[] types, Object... args) {
        try {
            Method m = v.getClass().getMethod(name, types);
            return m.invoke(v, args);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean invoke(View v, String name, Class<?>[] types, Object... args) {
        return call(v, name, types, args) != null || succeeded(v, name, types, args);
    }

    /** 调用无返回值方法时 call() 只能返回 null，单独判断一次是否成功。 */
    private static boolean succeeded(View v, String name, Class<?>[] types, Object... args) {
        try {
            Method m = v.getClass().getMethod(name, types);
            m.invoke(v, args);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Drawable asDrawable(Object o) {
        return o instanceof Drawable ? (Drawable) o : null;
    }

    /** 找横幅里真正的背景层：优先 id=backgroundNormal，其次按类名匹配。 */
    private static View findBackgroundView(View root) {
        View byId = BannerText.findByIdName(root, "backgroundNormal");
        if (byId != null) {
            return byId;
        }
        return findByClass(root, "NotificationBackgroundView", 0);
    }

    private static View findByClass(View v, String simpleName, int depth) {
        if (v == null || depth > 6) {
            return null;
        }
        if (v.getClass().getSimpleName().contains(simpleName)) {
            return v;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findByClass(g.getChildAt(i), simpleName, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void logOnce(String key, String message) {
        if (LOGGED.size() > 64) {
            LOGGED.clear();
        }
        if (LOGGED.add(key)) {
            CouiHeadModule.log(message);
        }
    }
}
