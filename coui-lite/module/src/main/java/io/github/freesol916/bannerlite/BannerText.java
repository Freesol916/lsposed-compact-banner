package io.github.freesol916.bannerlite;

import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 横幅文字排版：
 *  - 把「标题（群名/昵称）」与「正文（消息）」合并到同一行显示，超长自动省略；
 *  - 标题保持加粗，正文自动降字号、降透明度，中间用分隔点隔开；
 *  - 合并后重新平衡上下内边距，让卡片视觉重心居中。
 *
 * 完全按「TextView + 屏幕坐标」判断行，不依赖 ColorOS 具体布局 id，微信/QQ/其他应用通用。
 */
public final class BannerText {

    /** 最近一次合并后的标题 TextView：BannerFit 用它作为「内容锚点」向上收敛父容器。 */
    static volatile java.lang.ref.WeakReference<TextView> LAST_TITLE = null;

    static TextView lastTitle() {
        java.lang.ref.WeakReference<TextView> ref = LAST_TITLE;
        return ref == null ? null : ref.get();
    }

    private static final class Item {
        final TextView view;
        final int top;
        final int left;

        Item(TextView view, int top, int left) {
            this.view = view;
            this.top = top;
            this.left = left;
        }
    }

    private BannerText() {
    }

    // ---------------------------------------------------------------- 按资源 id 精确处理

    static String idNameOf(View v) {
        int id = v.getId();
        if (id == View.NO_ID) {
            return null;
        }
        try {
            return v.getResources().getResourceEntryName(id);
        } catch (Throwable t) {
            return null;
        }
    }

    static View findByIdName(View root, String name) {
        java.util.List<View> all = findAllByIdName(root, name);
        View best = null;
        int bestScore = Integer.MIN_VALUE;
        for (View v : all) {
            int score = 0;
            if (v.getVisibility() == View.VISIBLE) {
                score += 10;
            } else if (v.getVisibility() == View.INVISIBLE) {
                score += 5;
            }
            if (v.getWidth() > 0 && v.getHeight() > 0) {
                score += 3;
            }
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                if (cs != null && cs.length() > 0) {
                    score += 2;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best;
    }

    /** 收集所有同 id 的 View（一个横幅里可能有多套 content 布局）。 */
    static java.util.List<View> findAllByIdName(View root, String name) {
        java.util.List<View> out = new java.util.ArrayList<>();
        collectByIdName(root, name, out);
        return out;
    }

    private static void collectByIdName(View v, String name, java.util.List<View> out) {
        if (v == null) {
            return;
        }
        if (name.equals(idNameOf(v))) {
            out.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectByIdName(g.getChildAt(i), name, out);
            }
        }
    }

    private static boolean hideByIdName(View root, String name) {
        boolean changed = false;
        for (View v : findAllByIdName(root, name)) {
            if (v.getVisibility() != View.GONE) {
                v.setVisibility(View.GONE);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * 去掉「微信 / 刚刚 / ∨」这一条顶栏，但保留左侧头像（id=icon）。
     * 顺便把 header 的固定高度解开，让顶部空白跟着收缩。
     */
    static boolean trimHeaderById(View root) {
        if (!Config.enabled() || !Config.hideHeader()) {
            return false;
        }
        boolean changed = false;
        changed |= hideByIdName(root, "notification_top_line");
        changed |= hideByIdName(root, "expand_button");
        changed |= hideByIdName(root, "app_name_text");
        changed |= hideByIdName(root, "actions_container");
        changed |= hideByIdName(root, "alternate_expand_target");

        View header = findByIdName(root, "notification_header");
        if (header != null) {
            changed |= relaxToContent(header);

            View headerParent = header.getParent() instanceof View ? (View) header.getParent() : null;
            if (headerParent != null) {
                changed |= relaxToContent(headerParent);
            }
        }
        View main = findByIdName(root, "notification_main_column");
        if (main != null) {
            changed |= zeroTopMargin(main);
        }
        if (changed) {
            CouiHeadModule.log("header trimmed by id (top_line / expand_button / actions)");
        }
        return changed;
    }

    /** 把控件高度松成 wrap_content，去掉最小高度。 */
    private static boolean relaxToContent(View v) {
        boolean changed = false;
        if (v.getMinimumHeight() > 0) {
            v.setMinimumHeight(0);
            changed = true;
        }
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && lp.height > 0) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            v.setLayoutParams(lp);
            changed = true;
        }
        return changed;
    }

    /** 把 marginTop / paddingTop 清零，让内容顶到最上面。 */
    private static boolean zeroTopMargin(View v) {
        boolean changed = false;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (mlp.topMargin != 0) {
                mlp.topMargin = 0;
                v.setLayoutParams(mlp);
                changed = true;
            }
        }
        if (v.getPaddingTop() > 0) {
            v.setPadding(v.getPaddingLeft(), 0, v.getPaddingRight(), v.getPaddingBottom());
            changed = true;
        }
        return changed;
    }

    public static boolean mergeTitleBody(View root) {
        if (root == null || !Config.enabled() || !Config.mergeTitleBody()) {
            return false;
        }
        try {
            trimHeaderById(root);

            TextView idTitle = asText(findByIdName(root, "title"));
            TextView idText = asText(findByIdName(root, "text"));
            boolean textUsable = idText != null && idText != idTitle && !isGone(idText)
                    && idText.getText() != null && idText.getText().toString().trim().length() > 0;
            CouiHeadModule.logOnce("lookup:" + (idTitle != null) + (idText != null) + textUsable,
                    "id lookup: title=" + (idTitle != null)
                    + " text=" + (idText != null) + " usable=" + textUsable);
            if (idTitle != null && textUsable) {
                return mergeTwo(root, idTitle, idText);
            }
            if (idTitle != null) {
                LAST_TITLE = new java.lang.ref.WeakReference<>(idTitle);
                boolean changed = tidyTitle(idTitle);
                adjustSpacing(idTitle);
                relaxHeights(idTitle);
                CouiHeadModule.logOnce("tidy:" + brief(String.valueOf(idTitle.getText())),
                        "title tidied: \"" + brief(String.valueOf(idTitle.getText())) + "\"");
                return changed;
            }

            List<Item> items = new ArrayList<>();
            collect(root, items);
            if (items.size() < 2) {
                return false;
            }
            List<List<Item>> rows = groupRows(items);
            if (rows.size() < 2) {
                return false;
            }
            hideHeaderRow(rows);

            if (rows.size() < 3) {
                return false;
            }
            List<Item> titleRow = rows.get(rows.size() - 2);
            List<Item> bodyRow = rows.get(rows.size() - 1);
            if (titleRow.isEmpty() || bodyRow.isEmpty()) {
                return false;
            }
            TextView title = pickLongest(titleRow).view;
            if (title == null) {
                return false;
            }
            // 走坐标法时也复用同一套合并逻辑

            String titleText = title.getText() == null ? "" : title.getText().toString().trim();
            if (titleText.isEmpty()) {
                return false;
            }

            StringBuilder body = new StringBuilder();
            for (Item it : bodyRow) {
                String s = it.view.getText() == null ? "" : it.view.getText().toString().trim();
                if (s.isEmpty() || s.equals(titleText)) {
                    continue;
                }
                if (body.length() > 0) {
                    body.append(' ');
                }
                body.append(s);
            }
            if (body.length() == 0) {
                return false;
            }

            int titleColor = title.getCurrentTextColor();
            int bodyColor = (titleColor & 0x00FFFFFF) | 0xB8000000;

            SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(titleText);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append("  ·  ");
            int bodyStart = sb.length();
            sb.append(body);
            sb.setSpan(new RelativeSizeSpan(0.88f), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.NORMAL), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(bodyColor), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

            title.setText(sb);
            title.setSingleLine(true);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);

            for (Item it : bodyRow) {
                it.view.setVisibility(View.GONE);
            }

            adjustSpacing(title);
            relaxHeights(title);
            title.requestLayout();
            if (title.getParent() instanceof View) {
                ((View) title.getParent()).requestLayout();
            }
            CouiHeadModule.log("merged title+body: \"" + brief(titleText) + "\" + \"" + brief(body.toString()) + "\"");
            return true;
        } catch (Throwable t) {
            CouiHeadModule.log("mergeTitleBody failed", t);
            return false;
        }
    }

    /**
     * 处理「群名 + 消息被塞进同一个 title」的情况（maxLines=2、文本里有 \n）。
     * 有换行：把两段拼成「群名 · 消息」再收成一行，消息不会丢；
     * 没换行：只是软折行，压成单行安全。
     */
    private static boolean tidyTitle(TextView tv) {
        CharSequence cs = tv.getText();
        String raw = cs == null ? "" : cs.toString();
        int nl = raw.indexOf('\n');
        if (nl > 0) {
            String head = raw.substring(0, nl).trim();
            String tail = raw.substring(nl + 1).trim().replace('\n', ' ');
            if (!head.isEmpty() && !tail.isEmpty()) {
                applyMerged(tv, head, tail);
                return true;
            }
        }
        if (tv.getMaxLines() != 1 && tv.getLineCount() > 1) {
            return singleLine(tv);
        }
        return false;
    }

    /** 把标题与正文按「标题粗体 + 正文小字浅色」写进同一个 TextView。 */
    private static void applyMerged(TextView title, String head, String tail) {
        int titleColor = title.getCurrentTextColor();
        int bodyColor = (titleColor & 0x00FFFFFF) | 0xB8000000;

        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(head);
        sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append("  ·  ");
        int bodyStart = sb.length();
        sb.append(tail);
        sb.setSpan(new RelativeSizeSpan(0.88f), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.NORMAL), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(bodyColor), bodyStart, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        title.setText(sb);
        title.setSingleLine(true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
    }

    /** 强制单行 + 尾部省略。 */
    private static boolean singleLine(TextView tv) {
        if (tv.getMaxLines() == 1 && TextUtils.TruncateAt.END.equals(tv.getEllipsize())) {
            return false;
        }
        tv.setSingleLine(true);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return true;
    }

    private static boolean isGone(View v) {
        return v.getVisibility() == View.GONE;
    }

    private static TextView asText(View v) {
        return v instanceof TextView ? (TextView) v : null;
    }

    /** 把两个 TextView 合并成一行：标题粗体 + 正文降字号降透明度。 */
    private static boolean mergeTwo(View root, TextView title, TextView bodyView) {
        String titleText = title.getText() == null ? "" : title.getText().toString().trim();
        String bodyText = bodyView.getText() == null ? "" : bodyView.getText().toString().trim();
        if (titleText.isEmpty() || bodyText.isEmpty()) {
            return false;
        }
        LAST_TITLE = new java.lang.ref.WeakReference<>(title);
        // 已经合并过（正文已隐藏、标题里已带分隔符）就不再重复 setText ——
        // 否则每次 onLayout 都会触发 requestLayout，形成布局循环、白刷日志与耗电。
        CharSequence already = title.getText();
        if (bodyView.getVisibility() == View.GONE && already != null
                && already.toString().contains("  ·  ")) {
            return false;
        }
        applyMerged(title, titleText, bodyText);
        bodyView.setVisibility(View.GONE);

        adjustSpacing(title);
        relaxHeights(title);
        title.requestLayout();
        CouiHeadModule.logOnce("merged:" + brief(titleText), "merged title+body: \"" + brief(titleText)
                + "\" + \"" + brief(bodyText) + "\"");
        return true;
    }

    // ---------------------------------------------------------------- 收集与分行

    private static void collect(View v, List<Item> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) {
            return;
        }
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            String text = cs == null ? "" : cs.toString().trim();
            if (!text.isEmpty() && tv.getWidth() > 0 && tv.getHeight() > 0
                    && !isExcluded(tv, text)) {
                int[] loc = new int[2];
                tv.getLocationInWindow(loc);
                out.add(new Item(tv, loc[1], loc[0]));
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), out);
            }
        }
    }

    /** 排除回复按钮、时间戳、纯图标说明等不该参与合并的文本。 */
    private static boolean isExcluded(TextView tv, String text) {
        String low = text.toLowerCase();
        if (low.equals("reply") || low.contains("浮窗") || low.contains("回复")) {
            return true;
        }
        if (BannerTrimmer.looksLikeTime(text)) {
            return true;
        }
        // 太短且可点击的，多半是按钮
        return text.length() <= 2 && tv.isClickable();
    }

    private static List<List<Item>> groupRows(List<Item> items) {
        Collections.sort(items, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                if (a.top != b.top) {
                    return a.top < b.top ? -1 : 1;
                }
                return a.left < b.left ? -1 : (a.left == b.left ? 0 : 1);
            }
        });
        List<List<Item>> rows = new ArrayList<>();
        List<Item> current = null;
        int lastTop = Integer.MIN_VALUE;
        int tolerance = 24;
        for (Item it : items) {
            if (current == null || it.top - lastTop > tolerance) {
                current = new ArrayList<>();
                rows.add(current);
                lastTop = it.top;
            }
            current.add(it);
        }
        return rows;
    }

    private static Item pickLongest(List<Item> row) {
        Item best = null;
        int bestLen = -1;
        for (Item it : row) {
            int len = it.view.getText() == null ? 0 : it.view.getText().length();
            if (len > bestLen) {
                bestLen = len;
                best = it;
            }
        }
        return best;
    }

    /**
     * 去掉最上面那行「应用名 + 时间 + 收起箭头」，只留群名和消息。
     *
     * 只隐藏头部行里的文字和小图标（箭头），**不动容器**——容器里往往还装着左侧头像，
     * 整块隐藏会把图标一起干掉。
     */
    private static void hideHeaderRow(List<List<Item>> rows) {
        if (!Config.hideHeader() || rows.isEmpty() || rows.size() < 2) {
            return;
        }
        List<Item> header = rows.get(0);
        if (header.isEmpty()) {
            return;
        }
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (Item it : header) {
            top = Math.min(top, it.top);
            bottom = Math.max(bottom, it.top + it.view.getHeight());
            it.view.setVisibility(View.GONE);
        }
        int hiddenIcons = hideSmallIconsInBand(header.get(0).view, top, bottom);
        CouiHeadModule.log("header row hidden: " + header.size() + " text(s), "
                + hiddenIcons + " icon(s), band " + top + "-" + bottom);
    }

    /** 隐藏同一水平带里的小图标（时间旁的展开箭头之类），保留头像这种大图。 */
    private static int hideSmallIconsInBand(View root, int bandTop, int bandBottom) {
        View decor = root.getRootView();
        if (decor == null) {
            decor = root;
        }
        java.util.List<android.widget.ImageView> icons = new java.util.ArrayList<>();
        collectIcons(decor, icons);
        float density = root.getResources().getDisplayMetrics().density;
        int maxSize = Math.round(34f * density);
        int count = 0;
        for (android.widget.ImageView iv : icons) {
            if (iv.getVisibility() != View.VISIBLE) {
                continue;
            }
            int[] loc = new int[2];
            iv.getLocationInWindow(loc);
            int h = iv.getHeight();
            int w = iv.getWidth();
            if (loc[1] < bandTop - 4 || loc[1] > bandBottom + 4) {
                continue;
            }
            if (w <= 0 || h <= 0 || w > maxSize || h > maxSize) {
                continue;   // 头像一般 40dp 以上，别碰
            }
            iv.setVisibility(View.GONE);
            count++;
        }
        return count;
    }

    private static void collectIcons(View v, java.util.List<android.widget.ImageView> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) {
            return;
        }
        if (v instanceof android.widget.ImageView) {
            out.add((android.widget.ImageView) v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectIcons(g.getChildAt(i), out);
            }
        }
    }

    private static View commonAncestor(View a, View b) {
        java.util.HashSet<View> chain = new java.util.HashSet<>();
        View cur = a;
        while (cur != null) {
            chain.add(cur);
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
        }
        cur = b;
        while (cur != null) {
            if (chain.contains(cur)) {
                return cur;
            }
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
        }
        return a;
    }

    // ---------------------------------------------------------------- 间距

    /**
     * 合并成一行后把上层的固定高度解开，让卡片跟着内容收缩，
     * 否则会留下原来「标题+正文两行」那么高的空白底边。
     */
    private static void relaxHeights(View start) {
        View current = start;
        for (int level = 0; level < 3; level++) {
            if (!(current.getParent() instanceof ViewGroup)) {
                break;
            }
            ViewGroup parent = (ViewGroup) current.getParent();
            if (parent.getMinimumHeight() > 0) {
                parent.setMinimumHeight(0);
            }
            ViewGroup.LayoutParams lp = parent.getLayoutParams();
            if (lp != null && lp.height > 0) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                parent.setLayoutParams(lp);
            }
            parent.requestLayout();
            current = parent;
        }
    }

    private static void adjustSpacing(TextView title) {
        float density = title.getResources().getDisplayMetrics().density;
        int gap = Math.round(Config.textGapDp() * density);
        title.setPadding(title.getPaddingLeft(), gap, title.getPaddingRight(), title.getPaddingBottom());

        int vPad = Math.round(Config.vPadDp() * density);
        View current = title;
        for (int level = 0; level < 3; level++) {
            if (!(current.getParent() instanceof ViewGroup)) {
                break;
            }
            ViewGroup g = (ViewGroup) current.getParent();
            int top = g.getPaddingTop();
            int bottom = g.getPaddingBottom();
            int targetTop = Math.min(top, vPad);
            int targetBottom = Math.min(bottom, vPad);
            if (targetTop != top || targetBottom != bottom) {
                g.setPadding(g.getPaddingLeft(), targetTop, g.getPaddingRight(), targetBottom);
                g.requestLayout();
            }
            current = g;
        }
    }

    private static String brief(String s) {
        return s.length() > 18 ? s.substring(0, 18) + "…" : s;
    }
}
