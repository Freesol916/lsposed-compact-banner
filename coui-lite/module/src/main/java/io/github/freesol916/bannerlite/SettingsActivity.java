package io.github.freesol916.bannerlite;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import android.text.Editable;
import android.text.TextWatcher;

/**
 * 设置界面 —— 采用 COUI（ColorOS UI）设计语言：
 * 浅灰底 + 20dp 圆角白卡片 + 分组标题 + 自绘 COUI 开关，主色 ColorOS 蓝 #0A59F7。
 * 配置写入 SharedPreferences("config")，由 LSPosed 远程偏好镜像给 SystemUI 进程，改完即时生效。
 */
public class SettingsActivity extends Activity {

    // COUI 17 真实 token
    private static final int ACCENT_LIGHT = 0xFF0080FF;   // coui_color_blue
    private static final int ACCENT_DARK = 0xFF1A8CFF;    // coui_color_blue_dark
    private static final float CARD_RADIUS_DP = 24f;      // COUIRoundCorner.Normal.XL
    private boolean dark;
    private int accent = ACCENT_LIGHT;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Config.bind(getSharedPreferences(Config.GROUP, Context.MODE_PRIVATE));
        int mode = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        dark = mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        accent = dark ? ACCENT_DARK : ACCENT_LIGHT;
        setContentView(build());
    }

    // ------------------------------------------------------------------ 结构

    private View build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(dark ? 0xFF000000 : 0xFFF0F1F2);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, statusBarHeight() + dp(16), pad, dp(32));
        scroll.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView title = new TextView(this);
        title.setText("横幅通知精简");
        title.setTextSize(28);   // COUI couiTextHeadlineL
        title.setTypeface(medium());
        title.setTextColor(primary());
        title.setPadding(0, 0, 0, 0);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("ColorOS 横幅通知");
        sub.setTextSize(13);
        sub.setTextColor(secondary());
        sub.setPadding(0, dp(4), 0, dp(4));
        root.addView(sub);

        // ---- 横幅 ----
        LinearLayout banner = card();
        root.addView(banner, cardParams());
        header(banner, "横幅");
        switchRow(banner, "启用模块", "总开关，关闭后不做任何修改", Config.K_ENABLED, Config.D_ENABLED);
        divider(banner);
        switchRow(banner, "简洁模式", "压缩留白、限制正文行数", Config.K_COMPACT, Config.D_COMPACT);
        divider(banner);
        switchRow(banner, "去除「浮窗回复」按钮", "隐藏横幅上的浮窗回复按钮并拦截浮窗回复", Config.K_HIDE_REPLY, Config.D_HIDE_REPLY);
        divider(banner);
        switchRow(banner, "隐藏横幅头部", "去掉应用名与时间那一行", Config.K_HIDE_HEADER, Config.D_HIDE_HEADER);
        divider(banner);
        switchRow(banner, "隐藏应用图标", "只留标题与内容", Config.K_HIDE_ICON, Config.D_HIDE_ICON);

        // ---- 尺寸 ----
        LinearLayout size = card();
        root.addView(size, cardParams());
        header(size, "尺寸");
        segRow(size, "正文最多行数", Config.K_LINES, new int[]{1, 2, 3}, new String[]{"1 行", "2 行", "3 行"});
        divider(size);
        sliderRow(size, "横幅最大高度", Config.K_MAX_HEIGHT, 0, 140, Config.D_MAX_HEIGHT, "dp");
        divider(size);
        sliderRow(size, "留白压缩", Config.K_PAD_SCALE, 40, 100, Config.D_PAD_SCALE, "%");

        // ---- 外观 ----
        LinearLayout look = card();
        root.addView(look, cardParams());
        header(look, "外观");
        sliderRow(look, "横幅圆角", Config.K_RADIUS, 0, 40, Config.D_RADIUS, "dp", true);
        divider(look);
        sliderRow(look, "背景不透明度", Config.K_BG_ALPHA, 10, 100, Config.D_BG_ALPHA, "%");
        divider(look);
        sliderRow(look, "左右边距", Config.K_MARGIN, 0, 40, Config.D_MARGIN, "dp");
        divider(look);
        sliderRow(look, "垂直偏移", Config.K_OFFSET_Y, -60, 60, Config.D_OFFSET_Y, "dp");

        // ---- 行为 ----
        LinearLayout behavior = card();
        root.addView(behavior, cardParams());
        header(behavior, "行为");
        switchRow(behavior, "常驻不自动消失", "横幅一直挂着，直到手动划掉", Config.K_KEEP_ALIVE, Config.D_KEEP_ALIVE);
        divider(behavior);
        switchRow(behavior, "隐藏时间戳", "去掉「刚刚 / 3 分钟前」", Config.K_HIDE_TIME, Config.D_HIDE_TIME);
        divider(behavior);
        sliderRow(behavior, "横幅停留时长", Config.K_DWELL, 0, 30, Config.D_DWELL, "秒", true);

        // ---- 屏蔽 ----
        LinearLayout block = card();
        root.addView(block, cardParams());
        header(block, "屏蔽横幅");
        textRow(block, "不弹横幅的应用", "包名用逗号分隔，如 com.tencent.mm,com.taobao");

        // ---- 调试 ----
        LinearLayout debug = card();
        root.addView(debug, cardParams());
        header(debug, "调试");
        switchRow(debug, "输出横幅视图树", "开启后在 logcat 打印横幅控件结构", Config.K_DEBUG, Config.D_DEBUG);
        divider(debug);
        actionRow(debug, "重启系统界面", "改完外观类参数后重启一次 SystemUI（需要 root）",
                this::restartSystemUi);

        // ---- 说明 ----
        LinearLayout tip = card();
        root.addView(tip, cardParams());
        TextView tipText = new TextView(this);
        tipText.setText("· 改动即时生效，无需重启 SystemUI\n"
                + "· 作用进程：com.android.systemui\n"
                + "· 在 LSPosed 里勾选本模块并重启一次 SystemUI 后开始工作\n"
                + "· 最大高度 / 圆角设为 0 表示不生效，留白 100% 表示不压缩\n"
                + "· 屏蔽列表匹配包名前缀，子进程（如 com.tencent.mm:push）一并屏蔽\n"
                + "· 常驻依靠周期性延长横幅存活，可能略增耗电，按需开启");
        tipText.setTextSize(13);
        tipText.setLineSpacing(dp(4), 1f);
        tipText.setTextColor(secondary());
        int p = dp(16);
        tipText.setPadding(p, p, p, p);
        tip.addView(tipText);
        return scroll;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(CARD_RADIUS_DP));
        bg.setColor(dark ? 0xFF1A1A1A : 0xFFFFFFFF);
        card.setBackground(bg);
        card.setClipToOutline(true);
        return card;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        return lp;
    }

    private void header(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTypeface(medium());
        tv.setTextColor(secondary());
        int p = dp(16);
        tv.setPadding(p, dp(16), p, dp(4));
        card.addView(tv);
    }

    private void divider(LinearLayout card) {
        View line = new View(this);
        line.setBackgroundColor(dark ? 0x1FFFFFFF : 0x1F000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        card.addView(line, lp);
    }

    private LinearLayout rowShell() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(16);
        row.setPadding(p, dp(14), p, dp(14));
        return row;
    }

    private LinearLayout textColumn(String title, String sub) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(medium());
        t.setTextColor(primary());
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(13);
            s.setTextColor(secondary());
            s.setPadding(0, dp(3), 0, 0);
            col.addView(s);
        }
        return col;
    }

    private void switchRow(LinearLayout card, String title, String sub,
                           String key, boolean def) {
        LinearLayout row = rowShell();
        LinearLayout col = textColumn(title, sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        CouiSwitch sw = new CouiSwitch(this);
        sw.setChecked(Config.getBool(key, def), false);
        sw.setOnCheckedChangeListener((v, checked) -> Config.putBool(key, checked));
        row.addView(sw);
        card.addView(row);
    }

    private void segRow(LinearLayout card, String title, String key, int[] values, String[] labels) {
        LinearLayout row = rowShell();
        LinearLayout col = textColumn(title, null);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable track = new GradientDrawable();
        track.setCornerRadius(dp(16));
        track.setColor(dark ? 0xFF262626 : 0xFFF2F3F5);
        group.setBackground(track);
        group.setPadding(dp(4), dp(4), dp(4), dp(4));

        int current = Config.getInt(key, values[0]);
        TextView[] chips = new TextView[values.length];
        for (int i = 0; i < values.length; i++) {
            final int value = values[i];
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(14);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), dp(6), dp(14), dp(6));
            chips[i] = chip;
            chip.setOnClickListener(v -> {
                Config.putInt(key, value);
                for (int j = 0; j < values.length; j++) {
                    styleChip(chips[j], values[j] == value);
                }
            });
            styleChip(chip, value == current);
            group.addView(chip);
        }
        hs.addView(group);
        row.addView(hs);
        card.addView(row);
    }

    private void styleChip(TextView chip, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(selected ? (dark ? 0xFFFFFFFF : 0xFFFFFFFF) : Color.TRANSPARENT);
        chip.setBackground(bg);
        chip.setTextColor(selected ? (dark ? 0xFF000000 : 0xFF000000) : secondary());
        chip.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void sliderRow(LinearLayout card, String title, String key,
                           int min, int max, int def, String unit) {
        sliderRow(card, title, key, min, max, def, unit, false);
    }

    private void sliderRow(LinearLayout card, String title, String key,
                           int min, int max, int def, String unit, boolean zeroIsUnlimited) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, dp(12), p, dp(12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(medium());
        t.setTextColor(primary());
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView valueView = new TextView(this);
        valueView.setTextSize(15);
        valueView.setTextColor(accent);
        valueView.setTypeface(medium());
        head.addView(valueView);
        box.addView(head);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        int value = Math.max(min, Math.min(max, Config.getInt(key, def)));
        bar.setProgress(value - min);
        bar.setPadding(0, dp(8), 0, 0);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent));
        valueView.setText(format(value, unit, zeroIsUnlimited));

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                valueView.setText(format(v, unit, zeroIsUnlimited));
                if (fromUser) {
                    Config.putInt(key, v);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        card.addView(box);
    }

    private String format(int v, String unit, boolean zeroIsUnlimited) {
        if (zeroIsUnlimited && v == 0) {
            return "秒".equals(unit) ? "跟随系统" : "不限制";
        }
        return v + unit;
    }

    /** 可点击的动作行。 */
    private void actionRow(LinearLayout card, String title, String sub, Runnable action) {
        LinearLayout row = rowShell();
        LinearLayout col = textColumn(title, sub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(22);
        arrow.setTextColor(secondary());
        row.addView(arrow);
        row.setOnClickListener(v -> action.run());
        card.addView(row);
    }

    /** 通过 su 杀掉 SystemUI，系统会自动重启它 —— 与 LSPosed 管理器里的「重启系统界面」等效。 */
    private void restartSystemUi() {
        new Thread(() -> {
            String msg;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{
                        "sh", "-c", "su -c 'kill -9 $(pidof com.android.systemui)'"});
                int code = p.waitFor();
                msg = code == 0 ? "已请求重启系统界面" : "重启失败（code=" + code + "），请确认已授予 root";
            } catch (Throwable t) {
                msg = "重启失败：" + t.getMessage();
            }
            final String text = msg;
            runOnUiThread(() -> android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show());
        }, "couihead-restart").start();
    }

    /** 文本输入行（用于包名黑名单）。 */
    private void textRow(LinearLayout card, String title, String hint) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        box.setPadding(p, dp(12), p, dp(12));
        box.addView(textColumn(title, null));

        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(Config.getStr(Config.K_BLOCK_PKGS, Config.D_BLOCK_PKGS));
        et.setTextSize(14);
        et.setSingleLine(false);
        et.setMaxLines(3);
        et.setPadding(0, dp(6), 0, dp(6));
        et.setTextColor(primary());
        et.setHintTextColor(secondary());
        et.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                Config.putStr(Config.K_BLOCK_PKGS, s.toString().trim());
            }
        });
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        card.addView(box);
    }

    // ------------------------------------------------------------------ 颜色

    private Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    private int statusBarHeight() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : dp(24);
    }

    private int primary() {
        return dark ? 0xFFF2F2F2 : 0xE6000000;   // COUI labelPrimary
    }

    private int secondary() {
        return dark ? 0x99FFFFFF : 0x99000000;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
