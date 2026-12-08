package io.github.freesol916.bannerlite;

import android.content.SharedPreferences;

/**
 * 配置读写：模块 App 侧写 SharedPreferences("config")，
 * SystemUI 侧由 LSPosed 远程偏好镜像读取，两边键名一致。
 */
public final class Config {

    public static final String GROUP = "config";

    public static final String K_ENABLED      = "enabled";        // 总开关
    public static final String K_COMPACT      = "compact";        // 简洁模式
    public static final String K_HIDE_REPLY   = "hideReply";      // 去除浮窗回复按钮
    public static final String K_HIDE_HEADER  = "hideHeader";     // 隐藏头部（应用名/时间行）
    public static final String K_HIDE_ICON    = "hideIcon";       // 隐藏应用图标
    public static final String K_LINES        = "contentLines";   // 正文最多行数
    public static final String K_MAX_HEIGHT   = "maxHeightDp";    // 横幅最大高度(dp)，0=不限制
    public static final String K_PAD_SCALE    = "padScale";       // 留白缩放百分比
    public static final String K_DEBUG        = "debugDump";      // 打印横幅视图树
    public static final String K_RADIUS       = "radiusDp";       // 横幅圆角(dp)，0=不改
    public static final String K_BG_ALPHA     = "bgAlpha";        // 背景不透明度(%)
    public static final String K_MARGIN       = "marginDp";       // 左右边距(dp)
    public static final String K_OFFSET_Y     = "offsetYDp";      // 垂直偏移(dp)
    public static final String K_HIDE_TIME    = "hideTime";       // 隐藏时间戳
    public static final String K_KEEP_ALIVE   = "keepAlive";      // 常驻不自动消失
    public static final String K_BLOCK_PKGS   = "blockPkgs";      // 屏蔽横幅的应用包名
    public static final String K_MERGE        = "mergeTitleBody"; // 群名与消息合并一行
    public static final String K_BLOCK_CLICK  = "blockClick";     // 点击横幅无反应
    public static final String K_TEXT_GAP     = "textGapDp";      // 标题与正文的上间距
    public static final String K_V_PAD        = "vPadDp";         // 内容区上下内边距
    public static final String K_DWELL        = "dwellSec";       // 横幅停留秒数，0=跟随系统
    public static final String K_BLUR         = "blurEnabled";    // 横幅背景模糊开关
    public static final String K_GLASS        = "glassEnabled";   // 液态玻璃光效
    public static final String K_GLASS_LEVEL  = "glassLevel";     // 光效强度 0-100

    public static final boolean D_ENABLED     = true;
    public static final boolean D_COMPACT     = true;
    public static final boolean D_HIDE_REPLY  = true;
    public static final boolean D_HIDE_HEADER = true;
    public static final boolean D_HIDE_ICON   = false;
    public static final int     D_LINES       = 1;
    public static final int     D_MAX_HEIGHT  = 0;
    public static final int     D_PAD_SCALE   = 85;
    public static final boolean D_DEBUG       = false;
    public static final int     D_RADIUS      = 0;
    public static final int     D_BG_ALPHA    = 100;
    public static final int     D_MARGIN      = 0;
    public static final int     D_OFFSET_Y    = 0;
    public static final boolean D_HIDE_TIME   = false;
    public static final boolean D_KEEP_ALIVE  = false;
    public static final String  D_BLOCK_PKGS  = "";
    public static final boolean D_MERGE       = true;
    public static final boolean D_BLOCK_CLICK = true;
    public static final int     D_TEXT_GAP    = 2;
    public static final int     D_V_PAD       = 8;
    public static final int     D_DWELL       = 0;
    public static final boolean D_BLUR        = true;
    public static final boolean D_GLASS       = false;
    public static final int     D_GLASS_LEVEL = 60;

    private static volatile SharedPreferences sp;

    private Config() {
    }

    public static void bind(SharedPreferences prefs) {
        sp = prefs;
    }

    public static SharedPreferences prefs() {
        return sp;
    }

    private static SharedPreferences p() {
        return sp;
    }

    public static boolean getBool(String key, boolean def) {
        SharedPreferences s = p();
        if (s == null) {
            return def;
        }
        try {
            return s.getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static int getInt(String key, int def) {
        SharedPreferences s = p();
        if (s == null) {
            return def;
        }
        try {
            return s.getInt(key, def);
        } catch (Throwable t) {
            try {
                return Integer.parseInt(String.valueOf(s.getString(key, String.valueOf(def))));
            } catch (Throwable t2) {
                return def;
            }
        }
    }

    public static void putBool(String key, boolean v) {
        SharedPreferences s = p();
        if (s != null) {
            s.edit().putBoolean(key, v).apply();
        }
    }

    public static String getStr(String key, String def) {
        SharedPreferences s = p();
        if (s == null) {
            return def;
        }
        try {
            String v = s.getString(key, def);
            return v == null ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }

    public static void putStr(String key, String v) {
        SharedPreferences s = p();
        if (s != null) {
            s.edit().putString(key, v).apply();
        }
    }

    public static void putInt(String key, int v) {
        SharedPreferences s = p();
        if (s != null) {
            s.edit().putInt(key, v).apply();
        }
    }

    // ---- 语义化读取 ----
    public static boolean enabled()     { return getBool(K_ENABLED, D_ENABLED); }
    public static boolean compact()     { return getBool(K_COMPACT, D_COMPACT); }
    public static boolean hideReply()   { return getBool(K_HIDE_REPLY, D_HIDE_REPLY); }
    public static boolean hideHeader()  { return getBool(K_HIDE_HEADER, D_HIDE_HEADER); }
    public static boolean hideIcon()    { return getBool(K_HIDE_ICON, D_HIDE_ICON); }
    public static boolean debugDump()   { return getBool(K_DEBUG, D_DEBUG); }
    public static int lines()           { int v = getInt(K_LINES, D_LINES); return v < 1 ? 1 : Math.min(v, 6); }
    public static int maxHeightDp()     { int v = getInt(K_MAX_HEIGHT, D_MAX_HEIGHT); return v < 0 ? 0 : v; }
    public static int padScale()        { int v = getInt(K_PAD_SCALE, D_PAD_SCALE); return v < 20 ? 20 : Math.min(v, 150); }
    public static boolean hideTime()    { return getBool(K_HIDE_TIME, D_HIDE_TIME); }
    public static boolean keepAlive()   { return getBool(K_KEEP_ALIVE, D_KEEP_ALIVE); }
    public static int radiusDp()        { int v = getInt(K_RADIUS, D_RADIUS); return v <= 0 ? 0 : Math.min(v, 40); }
    public static int bgAlpha()         { int v = getInt(K_BG_ALPHA, D_BG_ALPHA); return v < 10 ? 10 : Math.min(v, 100); }
    public static int marginDp()        { int v = getInt(K_MARGIN, D_MARGIN); return v < 0 ? 0 : Math.min(v, 40); }
    public static int offsetYDp()       { int v = getInt(K_OFFSET_Y, D_OFFSET_Y); return Math.max(-60, Math.min(v, 60)); }

    public static int dwellSec()           { int v = getInt(K_DWELL, D_DWELL); return v <= 0 ? 0 : Math.min(v, 120); }
    public static boolean blurEnabled()    { return getBool(K_BLUR, D_BLUR); }
    public static boolean glassEnabled()   { return getBool(K_GLASS, D_GLASS); }
    public static int glassLevel()         { int v = getInt(K_GLASS_LEVEL, D_GLASS_LEVEL); return Math.max(0, Math.min(v, 100)); }
    public static boolean mergeTitleBody() { return getBool(K_MERGE, D_MERGE); }
    public static boolean blockClick()     { return getBool(K_BLOCK_CLICK, D_BLOCK_CLICK); }
    public static int textGapDp()          { int v = getInt(K_TEXT_GAP, D_TEXT_GAP); return Math.max(0, Math.min(v, 16)); }
    public static int vPadDp()             { int v = getInt(K_V_PAD, D_V_PAD); return Math.max(0, Math.min(v, 24)); }

    /** 屏蔽横幅的应用包名集合（逗号/空格/换行分隔）。 */
    public static boolean isBlocked(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        String raw = getStr(K_BLOCK_PKGS, D_BLOCK_PKGS);
        if (raw == null || raw.trim().isEmpty()) {
            return false;
        }
        for (String part : raw.split("[,，\\s]+")) {
            String p = part.trim();
            if (!p.isEmpty() && (p.equalsIgnoreCase(pkg) || pkg.startsWith(p + "."))) {
                return true;
            }
        }
        return false;
    }
}
