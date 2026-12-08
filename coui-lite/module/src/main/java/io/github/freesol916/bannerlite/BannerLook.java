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
 * setCustomBackground(Drawable)       自定义背景（液态玻璃光效走这里）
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

        int alphaPct = Config.bgAlpha();
        if (alphaPct < 100) {
            boolean ok = invoke(bg, "setDrawableAlpha", new Class<?>[]{int.class},
                    alphaPct * 255 / 100);
            logOnce("alpha:" + alphaPct, "setDrawableAlpha(" + alphaPct + "%) ok=" + ok);
        }

        int radiusDp = Config.radiusDp();
        if (radiusDp > 0) {
            float r = radiusDp * density;
            boolean ok = invoke(bg, "setRadius", new Class<?>[]{float.class, float.class, boolean.class},
                    r, r, Boolean.FALSE);
            logOnce("radius:" + radiusDp, "setRadius(" + radiusDp + "dp) ok=" + ok);
        }

        if (Config.glassEnabled()) {
            applyGlass(bg, density);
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

    /**
     * 液态玻璃光效：在横幅原有背景之上叠一层「顶部高光 + 细亮边」，再交给
     * setCustomBackground 接管。拿不到原背景时如实记日志，不假装生效。
     */
    private static void applyGlass(View bg, float density) {
        try {
            Drawable base = asDrawable(call(bg, "getCustomBackground", new Class<?>[]{}));
            if (base == null) {
                base = asDrawable(call(bg, "getBaseBackgroundLayer", new Class<?>[]{}));
            }
            if (base == null) {
                logOnce("glass-nobase", "glass skipped: no base drawable");
                return;
            }
            int level = Config.glassLevel();
            int topAlpha = Math.round(level * 0.55f);
            int edgeAlpha = Math.round(level * 0.45f);
            int topColor = (Math.min(topAlpha, 255) << 24) | 0xFFFFFF;
            int edgeColor = (Math.min(edgeAlpha, 255) << 24) | 0xFFFFFF;

            GradientDrawable glow = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{topColor, 0x00FFFFFF, 0x00FFFFFF});
            float radius = Math.max(Config.radiusDp(), 24) * density;
            glow.setCornerRadius(radius);

            GradientDrawable edge = new GradientDrawable();
            edge.setCornerRadius(radius);
            edge.setStroke(Math.max(1, Math.round(density)), edgeColor);

            LayerDrawable layered = new LayerDrawable(new Drawable[]{base, glow, edge});
            boolean ok = invoke(bg, "setCustomBackground", new Class<?>[]{Drawable.class}, layered);
            logOnce("glass:" + level, "glass applied level=" + level + " ok=" + ok);
        } catch (Throwable t) {
            CouiHeadModule.log("applyGlass failed", t);
        }
    }

    // ------------------------------------------------------------------ 绘制接管

    private static Paint glowPaint;
    private static Paint edgePaint;
    private static int cachedLevel = -1;

    /**
     * 在 ColorOS 自己的材质绘制完成后，往同一个 Canvas 上叠一层液态玻璃：
     * 顶部白色高光渐变 + 一圈极细亮边。圆角取系统当前的 clip 半径，
     * 所以跟着横幅本身的圆角走，不会突出来。
     */
    public static void drawGlassOverlay(android.graphics.Canvas canvas,
                                        Drawable base,
                                        Object ext) {
        if (canvas == null || base == null) {
            return;
        }
        android.graphics.Rect bounds = base.getBounds();
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            return;
        }
        int level = Config.glassLevel();
        if (glowPaint == null || cachedLevel != level) {
            rebuildPaints(level);
        }
        float radius = radiusOf(ext, "getClipTopRadius", bounds.width() * 0.06f);

        int topAlpha = Math.min(255, Math.round(level * 0.55f));
        glowPaint.setShader(new android.graphics.LinearGradient(
                0, bounds.top, 0, bounds.top + bounds.height() * 0.55f,
                (topAlpha << 24) | 0xFFFFFF,
                0x00FFFFFF,
                android.graphics.Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                radius, radius, glowPaint);

        canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom,
                radius, radius, edgePaint);

        logOnce("glassdraw:" + level, "glass drawn on native canvas, level=" + level);
    }

    private static void rebuildPaints(int level) {
        cachedLevel = level;
        glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(Math.max(1f, 1.5f));
        edgePaint.setColor((Math.min(255, Math.round(level * 0.45f)) << 24) | 0xFFFFFF);
    }

    private static float radiusOf(Object ext, String method, float fallback) {
        try {
            Object v = ext.getClass().getMethod(method).invoke(ext);
            if (v instanceof Float) {
                float f = (Float) v;
                if (f > 0f && f < 400f) {
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return fallback;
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
