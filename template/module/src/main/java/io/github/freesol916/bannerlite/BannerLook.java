package io.github.freesol916.bannerlite;

import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

/**
 * 横幅外观调整：圆角、背景不透明度、左右边距、垂直偏移。
 * 都作用在视图层，不碰系统逻辑，出问题最多是「看起来没变」。
 */
public final class BannerLook {

    private BannerLook() {
    }

    public static void apply(View root) {
        if (root == null || !Config.enabled() || !Config.compact()) {
            return;
        }
        try {
            float density = root.getResources().getDisplayMetrics().density;
            View diagBg = findBackgroundHost(root);
            if (diagBg != null) {
                Object base = null, custom = null;
                try { base = diagBg.getClass().getMethod("getBaseBackgroundLayer").invoke(diagBg); }
                catch (Throwable ignored) { }
                try { custom = diagBg.getClass().getMethod("getCustomBackground").invoke(diagBg); }
                catch (Throwable ignored) { }
                CouiHeadModule.logOnce("diag", "bg=" + diagBg.getClass().getName()
                        + " size=" + diagBg.getWidth() + "x" + diagBg.getHeight()
                        + " base=" + (base == null ? "null" : base.getClass().getSimpleName())
                        + " custom=" + (custom == null ? "null" : custom.getClass().getSimpleName())
                        + " viewBg=" + (diagBg.getBackground() == null ? "null" : diagBg.getBackground().getClass().getSimpleName())
                        + " root=" + root.getClass().getSimpleName()
                        + " rootSize=" + root.getWidth() + "x" + root.getHeight());
            }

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
