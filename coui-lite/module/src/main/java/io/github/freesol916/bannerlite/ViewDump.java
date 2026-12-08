package io.github.freesol916.bannerlite;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * 调试用：把横幅视图树打到 logcat，便于确认 ColorOS 实际结构与按钮类名。
 * 仅在设置里打开「调试输出视图树」时生效。
 */
final class ViewDump {

    private static long lastDumpAt = 0L;

    private ViewDump() {
    }

    static void dump(View root) {
        long now = System.currentTimeMillis();
        if (now - lastDumpAt < 1500) {
            return;
        }
        lastDumpAt = now;
        StringBuilder sb = new StringBuilder();
        sb.append("---- HeadsUp tree ----\n");
        walk(root, 0, sb);
        for (String line : sb.toString().split("\n")) {
            CouiHeadModule.log(line);
        }
    }

    private static void walk(View v, int depth, StringBuilder sb) {
        if (v == null || depth > 14) {
            return;
        }
        sb.append(depth).append(' ');
        for (int i = 0; i < depth; i++) {
            sb.append('.');
        }
        sb.append(v.getClass().getName());
        int id = v.getId();
        if (id != View.NO_ID) {
            String name = null;
            try {
                name = v.getResources().getResourceEntryName(id);
            } catch (Throwable ignored) {
            }
            sb.append(" id=").append(name == null ? Integer.toHexString(id) : name);
        }
        sb.append(" vis=").append(v.getVisibility());
        sb.append(" ").append(v.getWidth()).append('x').append(v.getHeight());
        sb.append(" pad=").append(v.getPaddingLeft()).append('/').append(v.getPaddingTop())
                .append('/').append(v.getPaddingRight()).append('/').append(v.getPaddingBottom());
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) {
                String s = t.toString().replace('\n', ' ');
                if (s.length() > 40) {
                    s = s.substring(0, 40) + "…";
                }
                sb.append(" text=\"").append(s).append('"');
                sb.append(" maxLines=").append(((TextView) v).getMaxLines());
            }
        }
        sb.append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                walk(g.getChildAt(i), depth + 1, sb);
            }
        }
    }
}
