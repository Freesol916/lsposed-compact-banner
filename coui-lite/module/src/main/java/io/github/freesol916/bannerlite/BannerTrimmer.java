package io.github.freesol916.bannerlite;

import android.graphics.Rect;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import java.util.WeakHashMap;
import java.lang.reflect.Method;
import java.util.regex.Pattern;

/**
 * 横幅（HeadsUp）内容修剪：去「浮窗回复」按钮、压扁留白、限制行数与高度。
 * 全部操作基于通用 View 语义（文本 / 可见性 / padding / 测量尺寸），不依赖具体资源 id，
 * 因此 ColorOS 小版本更新只要类名不变就仍然生效。
 */
public final class BannerTrimmer {

    /** 需要整体移除的按钮文案（ColorOS 中英双语 + 常见变体）。 */
    private static final String[] REPLY_LABELS = {
            "浮窗回复", "浮窗回复通知", "浮窗内回复", "悬浮窗回复",
            "Reply", "Reply in floating window", "Floating reply", "Quick reply"
    };

    /** 横幅右上角时间戳：刚刚 / 3 分钟前 / 12:08 / 下午 3:20 之类。 */
    private static final Pattern TIME_PATTERN = Pattern.compile(
            "^((刚刚|现在|now|Just now)|\\d{1,2}\\s*(秒|分钟|小时)\\s*前|\\d{1,2}:\\d{2}(\\s*(上午|下午|AM|PM))?)$",
            Pattern.CASE_INSENSITIVE);

    private static final WeakHashMap<View, int[]> ORIGINAL_PADDING = new WeakHashMap<>();
    private static Method SET_MEASURED;

    private BannerTrimmer() {
    }

    public static void trim(View root) {
        if (root == null || !Config.enabled()) {
            return;
        }
        try {
            boolean dump = Config.debugDump() || FIRST_DUMP.compareAndSet(false, true);
            boolean changed = walk(root, 0);
            changed |= shrinkPadding(root);
            changed |= BannerText.mergeTitleBody(root);
            // 头部隐藏 + 正文合并之后，把因此空出来的那一圈高度真正收掉，
            // 否则卡片仍是「三行」的高度、内容贴在底边，上面留一大片白。
            View anchor = BannerText.lastTitle();
            if (anchor != null) {
                changed |= BannerFit.apply(root, anchor);
            }
            BannerLook.apply(root);
            BannerTouch.muteClicks(root);
            clampHeight(root);
            if (dump) {
                ViewDump.dump(root);
            }
            HeadUpHooks.startKeepAlive(root);
            if (changed) {
                root.requestLayout();
                root.invalidate();
            }
        } catch (Throwable t) {
            CouiHeadModule.log("trim failed", t);
        }
    }

    /** 限制横幅容器高度，直接缩小它对屏幕的占用。 */
    public static void clampHeight(View root) {
        if (root == null || !Config.enabled() || !Config.compact()) {
            return;
        }
        int maxDp = Config.maxHeightDp();
        if (maxDp <= 0) {
            return;
        }
        try {
            int maxPx = Math.round(maxDp * root.getResources().getDisplayMetrics().density);
            android.view.ViewGroup.LayoutParams lp = root.getLayoutParams();
            if (lp != null && lp.height > 0 && lp.height <= maxPx) {
                return;
            }
            if (root.getMeasuredHeight() > maxPx || (lp != null && lp.height > maxPx)) {
                if (lp != null) {
                    lp.height = maxPx;
                    root.setLayoutParams(lp);
                }
            }
        } catch (Throwable t) {
            CouiHeadModule.log("clampHeight failed", t);
        }
    }

    private static boolean walk(View v, int depth) {
        if (v == null || depth > 32) {
            return false;
        }
        boolean changed = false;

        if (v instanceof TextView) {
            changed |= handleText((TextView) v);
        }

        String cls = v.getClass().getName();
        if (Config.compact() && Config.hideIcon() && isIconLike(cls) && v.getVisibility() == View.VISIBLE) {
            v.setVisibility(View.GONE);
            changed = true;
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                changed |= walk(g.getChildAt(i), depth + 1);
            }
        }
        return changed;
    }

    private static boolean handleText(TextView tv) {
        CharSequence cs = tv.getText();
        String text = cs == null ? "" : cs.toString();
        boolean changed = false;

        if (Config.hideReply() && isReplyLabel(text) && isClickableLike(tv)) {
            logOnce("reply:" + text, "hide reply button: \"" + text + "\" (" + tv.getClass().getName() + ")");
            hideWithBar(tv);
            return true;
        }

        if (Config.compact() && Config.hideTime() && looksLikeTime(text)) {
            tv.setVisibility(View.GONE);
            return true;
        }

        if (Config.compact()) {
            int lines = Config.lines();
            if (text.length() > 0 && tv.getMaxLines() != lines && tv.getLineCount() > lines) {
                tv.setMaxLines(lines);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                changed = true;
            }
        }
        return changed;
    }

    /** 是否是「浮窗回复」这类按钮文案。 */
    private static boolean isReplyLabel(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty() || t.length() > 12) {
            return false;
        }
        for (String label : REPLY_LABELS) {
            if (t.equalsIgnoreCase(label)) {
                return true;
            }
        }
        if (t.contains("浮窗")) {
            return true;
        }
        // 「回复」两字太常见，必须落在可点击按钮上才算
        if ((t.equals("回复") || t.equalsIgnoreCase("reply")) && t.length() <= 12) {
            return true;
        }
        return false;
    }

    /** 只对"能点的按钮式文本"判定，避免正文里出现「回复」二字被误删。 */
    private static boolean isClickableLike(View v) {
        View cur = v;
        for (int i = 0; i < 3 && cur != null; i++) {
            if (cur.isClickable() || cur.isLongClickable() || cur instanceof android.widget.Button) {
                return true;
            }
            android.view.ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    /** 隐藏按钮；如果它独占一个按钮条，就把按钮条一起隐藏，避免留下一条空白。 */
    private static void hideWithBar(View v) {
        v.setVisibility(View.GONE);
        ViewParent parent = v.getParent();
        for (int level = 0; level < 3 && parent instanceof ViewGroup; level++) {
            ViewGroup g = (ViewGroup) parent;
            if (g == v.getRootView() || visibleChildCount(g) > 1) {
                break;
            }
            g.setVisibility(View.GONE);
            parent = g.getParent();
        }
    }

    private static int visibleChildCount(ViewGroup g) {
        int n = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (g.getChildAt(i).getVisibility() != View.GONE) {
                n++;
            }
        }
        return n;
    }

    private static boolean shrinkPadding(View v) {
        if (!Config.compact()) {
            return false;
        }
        int scale = Config.padScale();
        if (scale >= 100) {
            return false;
        }
        try {
            int[] orig = ORIGINAL_PADDING.get(v);
            if (orig == null) {
                orig = new int[]{v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom()};
                ORIGINAL_PADDING.put(v, orig);
            }
            int l = orig[0] * scale / 100;
            int t = orig[1] * scale / 100;
            int r = orig[2] * scale / 100;
            int b = orig[3] * scale / 100;
            if (l == v.getPaddingLeft() && t == v.getPaddingTop()
                    && r == v.getPaddingRight() && b == v.getPaddingBottom()) {
                return false;
            }
            v.setPadding(l, t, r, b);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static final java.util.HashSet<String> LOGGED = new java.util.HashSet<>();
    private static final java.util.concurrent.atomic.AtomicBoolean FIRST_DUMP =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    /** 同样的日志只打一次，避免横幅每次布局都刷屏。 */
    private static void logOnce(String key, String message) {
        if (LOGGED.size() > 64) {
            LOGGED.clear();
        }
        if (LOGGED.add(key)) {
            CouiHeadModule.log(message);
        }
    }

    /** 判断一段文本是不是横幅右上角的「时间戳」。 */
    static boolean looksLikeTime(String raw) {
        if (raw == null) {
            return false;
        }
        String t = raw.trim();
        return t.length() > 0 && t.length() <= 14 && TIME_PATTERN.matcher(t).matches();
    }

    private static boolean isHeaderLike(String cls) {
        String low = cls.toLowerCase();
        return low.contains("headerview") || low.contains("notificationheader")
                || low.endsWith("header");
    }

    private static boolean isIconLike(String cls) {
        String low = cls.toLowerCase();
        return low.contains("appiconview") || low.contains("notificationiconview");
    }

    /** 供调试：当前横幅的可视区域，占用多少高度。 */
    public static String describe(View v) {
        if (v == null) {
            return "null";
        }
        Rect r = new Rect();
        v.getGlobalVisibleRect(r);
        return v.getClass().getSimpleName() + " " + r.width() + "x" + r.height()
                + " vis=" + v.getVisibility();
    }
}
