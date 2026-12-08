package com.dsh.couihead;

import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

/**
 * 横幅外观调整：圆角、背景不透明度、左右边距、垂直偏移。
 * 都作用在视图层，不碰系统逻辑，出问题最多是「看起来没变」。
 */
public final class BannerLook {

    /** 已经加过玻璃层的背景，避免重复叠加。 */
    private static final java.util.WeakHashMap<View, Boolean> GLASS_APPLIED = new java.util.WeakHashMap<>();

    private BannerLook() {
    }

    public static void apply(View root) {
        if (root == null || !Config.enabled() || !Config.compact()) {
            return;
        }
        try {
            float density = root.getResources().getDisplayMetrics().density;

            int radiusDp = Config.radiusDp();
            if (radiusDp > 0) {
                View host = findBackgroundHost(root);
                if (host != null) {
                    final float r = radiusDp * density;
                    host.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(View view, Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
                        }
                    });
                    host.setClipToOutline(true);
                    host.invalidateOutline();
                }
            }

            if (Config.glassEnabled()) {
                applyGlass(findBackgroundHost(root), density);
            }

            int alphaPct = Config.bgAlpha();
            if (alphaPct < 100) {
                View host = findBackgroundHost(root);
                if (host != null && host.getBackground() != null) {
                    host.getBackground().mutate().setAlpha(alphaPct * 255 / 100);
                    host.invalidate();
                }
            }

            int marginDp = Config.marginDp();
            if (marginDp > 0) {
                ViewGroup.LayoutParams lp = root.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    int m = Math.round(marginDp * density);
                    if (mlp.leftMargin != m || mlp.rightMargin != m) {
                        mlp.leftMargin = m;
                        mlp.rightMargin = m;
                        root.setLayoutParams(mlp);
                    }
                }
            }

            int offsetY = Config.offsetYDp();
            float target = offsetY * density;
            if (Math.abs(root.getTranslationY() - target) > 0.5f) {
                root.setTranslationY(target);
            }
        } catch (Throwable t) {
            CouiHeadModule.log("BannerLook failed", t);
        }
    }

    /**
     * 液态玻璃光效：在原卡片背景上叠一层「顶部白色高光 → 透明」的渐变，
     * 再补一圈极细的亮边，模拟 COUI 的玻璃材质在光下的反光。
     * 强度由 glassLevel 控制，改强度时重建该层。
     */
    private static void applyGlass(View host, float density) {
        if (host == null || GLASS_APPLIED.containsKey(host)) {
            return;
        }
        try {
            Drawable bg = host.getBackground();
            if (bg == null) {
                return;
            }
            int level = Config.glassLevel();
            int topAlpha = Math.round(level * 0.55f);        // 0-55，越高高光越明显
            int edgeAlpha = Math.round(level * 0.45f);       // 0-45，描边亮度
            int topColor = (topAlpha << 24) | 0xFFFFFF;
            int midColor = 0x00FFFFFF;
            int edgeColor = (edgeAlpha << 24) | 0xFFFFFF;

            GradientDrawable glow = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{topColor, midColor, midColor});
            float radius = Math.max(Config.radiusDp(), 24) * density;
            glow.setCornerRadius(radius);

            GradientDrawable edge = new GradientDrawable();
            edge.setCornerRadius(radius);
            edge.setStroke(Math.max(1, Math.round(density)), edgeColor);

            LayerDrawable layered = new LayerDrawable(new Drawable[]{bg, glow, edge});
            host.setBackground(layered);
            GLASS_APPLIED.put(host, Boolean.TRUE);
            CouiHeadModule.logOnce("glass:" + level, "glass effect applied, level=" + level);
        } catch (Throwable t) {
            CouiHeadModule.log("applyGlass failed", t);
        }
    }

    /** 找到横幅里承载卡片背景的那层（通常是最外层带背景的容器）。 */
    private static View findBackgroundHost(View root) {
        View found = null;
        View cur = root;
        int depth = 0;
        while (cur instanceof ViewGroup && depth < 4) {
            ViewGroup g = (ViewGroup) cur;
            View next = null;
            for (int i = 0; i < g.getChildCount(); i++) {
                View child = g.getChildAt(i);
                if (child.getVisibility() != View.GONE) {
                    next = child;
                    break;
                }
            }
            if (next == null) {
                break;
            }
            if (next.getBackground() != null) {
                found = next;
                break;
            }
            cur = next;
            depth++;
        }
        if (found == null) {
            ViewGroup g = root instanceof ViewGroup ? (ViewGroup) root : null;
            if (g != null) {
                for (int i = 0; i < g.getChildCount(); i++) {
                    View child = g.getChildAt(i);
                    if (child.getBackground() != null) {
                        return child;
                    }
                }
            }
        }
        return found;
    }
}
