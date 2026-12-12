package io.github.freesol916.bannerlite;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewGroup.LayoutParams;
import android.view.ViewGroup.MarginLayoutParams;

import java.util.WeakHashMap;

/**
 * 让横幅卡片真正收缩到内容高度。
 *
 * ColorOS 的横幅是「头部行（应用名/时间）+ 标题 + 正文」三层的固定高度布局，
 * 我们把头部文字隐藏、正文合并到标题一行之后，原来那两层的固定高度、minHeight、
 * 顶部 margin 仍然占着位置 —— 结果就是：卡片还是那么高，内容被挤到底部，
 * 卡片上方留出一大片空白。
 *
 * 这里做三件事：
 *  1. 递归收起「所有子都被隐藏」的空容器（不碰带背景的卡片层、不碰还有可见子的容器）；
 *  2. 从合并后的标题往上逐层：固定高度 → wrap_content、minHeight → 0、
 *     顶部 margin → 0、上下内边距 → min(原值, vPadDp)；
 *  3. 收敛完把内容在卡片里垂直居中（Row 的中心 gravity）。
 */
final class BannerFit {

    /** 原始值，保证反复调用幂等（不会一次次把已经改成 0 的值当成新的原始值）。 */
    private static final WeakHashMap<View, Integer> ORIG_HEIGHT = new WeakHashMap<>();
    private static final WeakHashMap<View, Integer> ORIG_MARGIN_TOP = new WeakHashMap<>();
    private static final WeakHashMap<View, int[]> ORIG_PADDING = new WeakHashMap<>();

    private BannerFit() {
    }

    static boolean apply(View root, View anchor) {
        if (root == null || anchor == null || !Config.enabled() || !Config.compact()) {
            return false;
        }
        try {
            int vPad = Math.round(Config.vPadDp() * anchor.getResources().getDisplayMetrics().density);
            boolean changed = false;
            changed |= collapseEmptyGroups(root, 0);
            changed |= collapseChain(root, anchor, vPad);
            changed |= centerColumn(anchor);
            if (changed) {
                root.requestLayout();
                root.invalidate();
            }
            return changed;
        } catch (Throwable t) {
            CouiHeadModule.log("BannerFit failed", t);
            return false;
        }
    }

    // ------------------------------------------------------------------ 空容器

    /** 后序遍历：先处理子，再处理自己，避免父容器被子容器挡住判断。 */
    private static boolean collapseEmptyGroups(View v, int depth) {
        if (v == null || depth > 12) {
            return false;
        }
        boolean changed = false;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                changed |= collapseEmptyGroups(g.getChildAt(i), depth + 1);
            }
        }
        if (v.getVisibility() != View.VISIBLE) {
            return changed;
        }
        if (v.getBackground() != null) {
            return changed;         // 带背景的这一层就是卡片本身，不能收
        }
        // ColorOS 的 NotificationBackgroundView 自己 onDraw 画背景，getBackground() 恒为 null，
        // 而且它通常没有子 View —— 只按上面那条判断会把它当成空容器 GONE 掉，
        // 横幅就变成全透明只剩一个图标。凡是这类自绘背景层一律放过。
        if (isSelfDrawnBackground(v)) {
            return changed;
        }
        if (hasVisibleChild(v)) {
            return changed;
        }
        if (v.getHeight() == 0 && v.getPaddingTop() == 0 && v.getPaddingBottom() == 0) {
            return changed;         // 本来就不占高度
        }
        v.setVisibility(View.GONE);
        LayoutParams lp = v.getLayoutParams();
        if (lp instanceof MarginLayoutParams) {
            MarginLayoutParams mlp = (MarginLayoutParams) lp;
            mlp.topMargin = 0;
            mlp.bottomMargin = 0;
            v.setLayoutParams(mlp);
        }
        CouiHeadModule.logOnce("collapse:" + v.getClass().getSimpleName(),
                "collapse empty bar: " + v.getClass().getSimpleName() + " h=" + v.getHeight());
        return true;
    }

    /**
     * SystemUI 自己的窗口级容器。collapseChain 会从通知内容列一路往上找可压缩的父层，
     * 一旦走到这里说明已经出了横幅范围 —— 再动它就是在改锁屏、亮度条、状态栏本身，
     * 表现是整个界面塌掉、横幅背景消失。
     */
    private static boolean isSystemChrome(View v) {
        String n = v.getClass().getSimpleName();
        return n.contains("Keyguard")
                || n.contains("Brightness")
                || n.contains("Mirror")
                || n.contains("Shade")
                || n.contains("DisplayPanel")
                || n.contains("RootView")
                || n.contains("StatusBar")
                || n.contains("NavigationBar")
                || n.contains("Scrim");
    }

    /** 判断是不是系统自绘的背景层（不靠 View.background，而是自己 onDraw）。 */
    private static boolean isSelfDrawnBackground(View v) {
        String cn = v.getClass().getSimpleName();
        if (cn.contains("Background") || cn.contains("background")) {
            return true;
        }
        int id = v.getId();
        if (id != View.NO_ID) {
            try {
                String name = v.getResources().getResourceEntryName(id);
                if (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("background")) {
                    return true;
                }
            } catch (Throwable ignored) {
                // 资源名拿不到就按类名判断
            }
        }
        return false;
    }

    private static boolean hasVisibleChild(View v) {
        if (!(v instanceof ViewGroup)) {
            // 叶子：文本被隐藏的 TextView 自己不算"可见"
            if (v instanceof android.widget.TextView) {
                CharSequence cs = ((android.widget.TextView) v).getText();
                return cs != null && cs.toString().trim().length() > 0;
            }
            return true;
        }
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (g.getChildAt(i).getVisibility() != View.GONE) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 逐层解开

    private static boolean collapseChain(View root, View anchor, int vPad) {
        boolean changed = false;
        View cur = anchor;
        for (int level = 0; level < 12; level++) {
            ViewParent parent = cur.getParent();
            if (!(parent instanceof ViewGroup)) {
                break;
            }
            ViewGroup g = (ViewGroup) parent;
            if (g == root) {
                break;              // HeadsUpLayout 是窗口容器，尺寸由系统动画控制，不动
            }
            if (isSystemChrome(g)) {
                break;              // 已经出了横幅范围，别碰 SystemUI 自己的容器
            }
            if (isSelfDrawnBackground(g)) {
                cur = g;
                continue;       // 背景层的高度交给系统，别改成 WRAP_CONTENT
            }
            LayoutParams lp = g.getLayoutParams();
            if (lp != null && lp.height > 0) {
                if (!ORIG_HEIGHT.containsKey(g)) {
                    ORIG_HEIGHT.put(g, lp.height);
                }
                lp.height = LayoutParams.WRAP_CONTENT;
                g.setLayoutParams(lp);
                changed = true;
            }
            if (g.getMinimumHeight() > 0) {
                g.setMinimumHeight(0);
                changed = true;
            }
            int[] pad = ORIG_PADDING.get(g);
            if (pad == null) {
                pad = new int[]{g.getPaddingLeft(), g.getPaddingTop(), g.getPaddingRight(), g.getPaddingBottom()};
                ORIG_PADDING.put(g, pad);
            }
            int top = Math.min(pad[1], vPad);
            int bottom = Math.min(pad[3], vPad);
            if (top != g.getPaddingTop() || bottom != g.getPaddingBottom()) {
                g.setPadding(pad[0], top, pad[2], bottom);
                changed = true;
            }
            // 和内容并列的「空行」：时间戳/应用名/按钮条被隐藏后，容器还在占高度，
            // 内容因此被挤到下半部分 —— 这类兄弟节点一起归零。
            changed |= zeroEmptySiblings(g, cur);
            if (lp instanceof MarginLayoutParams) {
                MarginLayoutParams mlp = (MarginLayoutParams) lp;
                if (mlp.topMargin > 0) {
                    ORIG_MARGIN_TOP.put(g, mlp.topMargin);
                    mlp.topMargin = 0;
                    g.setLayoutParams(mlp);
                    changed = true;
                }
            }
            cur = g;
        }
        return changed;
    }

    /** 把「没有任何可见内容」的兄弟节点高度归零（不动当前内容链）。 */
    private static boolean zeroEmptySiblings(ViewGroup parent, View keep) {
        if (isSystemChrome(parent)) {
            return false;
        }
        boolean changed = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == keep || child.getVisibility() == View.GONE) {
                continue;
            }
            if (isSelfDrawnBackground(child) || isSystemChrome(child)) {
                continue;       // 背景层和系统容器都不归零
            }
            if (hasVisibleContent(child)) {
                continue;
            }
            if (child.getHeight() == 0) {
                continue;
            }
            child.setVisibility(View.GONE);
            LayoutParams lp = child.getLayoutParams();
            if (lp != null && lp.height != 0) {
                lp.height = 0;
                child.setLayoutParams(lp);
            }
            CouiHeadModule.logOnce("zeroSib:" + child.getClass().getSimpleName(),
                    "zero empty sibling: " + child.getClass().getSimpleName()
                            + " h=" + child.getHeight());
            changed = true;
        }
        return changed;
    }

    /** 子树里是否还有"看得见的内容"：有字的 TextView，或够大的 ImageView。 */
    private static boolean hasVisibleContent(View v) {
        if (v == null || v.getVisibility() == View.GONE) {
            return false;
        }
        if (v instanceof android.widget.TextView) {
            CharSequence cs = ((android.widget.TextView) v).getText();
            if (cs != null && cs.toString().trim().length() > 0) {
                return true;
            }
        }
        if (v instanceof android.widget.ImageView) {
            return v.getWidth() > 0 && v.getHeight() > 0;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasVisibleContent(g.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 垂直居中

    /**
     * 内容只剩一行时，卡片往往仍按「三行」的高度撑开，内容贴在上边或下边。
     * 把合并标题的父列改成垂直居中，视觉上就不会出现「上方一大片空白、文字压在底边」。
     */
    private static boolean centerColumn(View anchor) {
        ViewParent parent = anchor.getParent();
        if (!(parent instanceof ViewGroup)) {
            return false;
        }
        ViewGroup column = (ViewGroup) parent;
        if (!(column instanceof android.widget.LinearLayout)) {
            return false;           // 只处理确定是纵向排列的列容器
        }
        android.widget.LinearLayout ll = (android.widget.LinearLayout) column;
        if (ll.getOrientation() != android.widget.LinearLayout.VERTICAL) {
            return false;
        }
        if ((ll.getGravity() & android.view.Gravity.CENTER_VERTICAL) == android.view.Gravity.CENTER_VERTICAL) {
            return false;
        }
        ll.setGravity((ll.getGravity() & ~android.view.Gravity.VERTICAL_GRAVITY_MASK)
                | android.view.Gravity.CENTER_VERTICAL);
        return true;
    }
}
