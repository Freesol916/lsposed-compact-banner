package io.github.freesol916.compactbanner;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 全局简洁横幅（ColorOS 17 / Android 17）
 *
 * 背景：ColorOS 的「全屏时显示简洁横幅通知」只在顶层应用全屏时才启用，
 * 真正的实现是 com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper
 * 的 isSimpleBannerEnable(NotificationEntry, Bundle)：
 *   OplusHeadsUpCoordinator.bindForAsyncHeadsUp() 里 if (isSimpleBannerEnable) -> showBanner() 并 return，
 *   也就是走「简洁横幅」就会跳过普通 heads-up。
 *
 * 本模块把这个判定强制为 true，从而任何界面都用简洁横幅。
 *
 * v1.1 修复「正文空白」：简洁横幅取正文的顺序是
 *   1) android.messages 最后一条（仅当 android.text 为 null）
 *   2) android.text
 * 判断用的是 null 检查，所以 android.text 为**空字符串**时不会落到 messages 分支，
 * 横幅就只剩标题、正文一片空白。凡是把内容放在 android.bigText / textLines / subText
 * 的通知（图片、超长文本、群消息摘要等）都会中招。
 * 这里在判定之前先把可用的正文回填进 extras，再走原来的强制逻辑。
 */
public class CompactBannerModule extends XposedModule {

    private static final String TAG = "CompactBanner";
    private static final String TARGET_PKG = "com.android.systemui";

    private static final String CLS_BANNER_HELPER =
            "com.oplus.systemui.notification.interruption.fullscreenbanner.FullScreenBannerHelper";
    private static final String CLS_ENTRY =
            "com.android.systemui.statusbar.notification.collection.NotificationEntry";
    private static final String CLS_HUN_IMPL =
            "com.android.systemui.statusbar.notification.headsup.HeadsUpManagerImpl";

    private static final String K_TITLE = "android.title";
    private static final String K_TEXT = "android.text";
    private static final String K_BIG_TEXT = "android.bigText";
    private static final String K_MESSAGES = "android.messages";
    private static final String K_TEXT_LINES = "android.textLines";
    private static final String K_SUB_TEXT = "android.subText";

    /** 回填正文的最大长度，太长会把简洁横幅撑开。 */
    private static final int MAX_LEN = 512;

    /** 包名 -> 静音到期时间戳。过期自动失效，不需要定时器。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> MUTED =
            new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void onPackageReady(PackageReadyParam param) {
        super.onPackageReady(param);
        String pkg = param.getPackageName();
        if (!TARGET_PKG.equals(pkg)) {
            return;
        }
        try {
            prefs = getRemotePreferences("config");
        } catch (Throwable t) {
            log(5, TAG, "remote prefs unavailable: " + t);
        }
        log(3, TAG, "loaded into " + pkg + " (api=" + getApiVersion() + ", framework=" + getFrameworkName() + ")");
        try {
            install(param.getClassLoader());
            log(3, TAG, "hooks installed");
        } catch (Throwable t) {
            log(6, TAG, "install failed: " + t, t);
        }
    }

    private void install(ClassLoader cl) throws Throwable {
        Class<?> helper = Class.forName(CLS_BANNER_HELPER, false, cl);
        Class<?> entry = Class.forName(CLS_ENTRY, false, cl);

        Method m = helper.getDeclaredMethod("isSimpleBannerEnable", entry, Bundle.class);
        m.setAccessible(true);
        hook(m)
                .setId("compact_banner.always_simple")
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept(chain -> {
                    Object entryArg = chain.getArg(0);
                    Object bundleArg = chain.getArg(1);

                    // 先补全正文，再决定是否强制简洁
                    CharSequence filled = fillMissingText(entryArg, bundleArg);

                    // 全屏意图（来电/闹钟等）保持系统原逻辑，避免把全屏来电界面压缩成横幅
                    if (hasFullScreenIntent(entryArg)) {
                        return chain.proceed();
                    }

                    Bundle extras = bundleArg instanceof Bundle ? (Bundle) bundleArg : null;
                    boolean hasText = filled != null
                            || (extras != null && (!isEmpty(extras.getCharSequence(K_TEXT))
                                    || !isEmpty(extras.getCharSequence(K_BIG_TEXT))));
                    boolean hasTitle = extras != null && !isEmpty(extras.getCharSequence(K_TITLE));
                    boolean forced = hasText || hasTitle;

                    int n = CALLS.incrementAndGet();
                    if (n <= 8 || n % 20 == 0) {
                        log(3, TAG, "isSimpleBannerEnable #" + n + " -> "
                                + (forced ? "true(forced)" : "orig")
                                + (filled != null ? " [filled: " + brief(filled) + "]" : ""))
                        ;
                        log(3, TAG, "  extras:" + describe(extras));
                    }
                    return forced ? (Object) Boolean.TRUE : chain.proceed();
                });
        log(3, TAG, "hooked " + CLS_BANNER_HELPER + "#isSimpleBannerEnable");

        // 点击横幅时，若该通知带有快捷回复（RemoteInput），ColorOS 会走
        // onClick -> hideBanner + pipReply(sbn, null) -> startZoomWindow，
        // 拉起小窗回复。横幅本来就小，点一下就弹小窗非常容易误触。
        // 这里把 pipReply 直接截断：小窗不再拉起，横幅照常收起。
        Method pip = null;
        for (Method mm : helper.getDeclaredMethods()) {
            if ("pipReply".equals(mm.getName())) {
                pip = mm;
                break;
            }
        }
        if (pip != null) {
            pip.setAccessible(true);
            hook(pip)
                    .setId("compact_banner.block_pip_reply")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        if (!blockReplyClick()) {
                            return chain.proceed();     // 开关关掉就走系统原逻辑
                        }
                        int n = PIP_BLOCKED.incrementAndGet();
                        if (n <= 5 || n % 30 == 0) {
                            log(3, TAG, "pipReply blocked (tap won't open the reply window) #" + n);
                        }
                        return null;      // 不调用原方法 = 不拉起小窗
                    });
            log(3, TAG, "hooked " + CLS_BANNER_HELPER + "#pipReply (reply window disabled)");
        } else {
            log(5, TAG, "pipReply not found, tap may still open the reply window");
        }

        // 上滑收起横幅 = HeadsUpManager.snooze(sbn)，用户主动表达"这条别烦我"。
        // 顺着这个信号把该应用静音 5 分钟：期间它的横幅一律不弹，通知照常在通知栏里。
        installMuteHooks(cl, entry);
    }

    private void installMuteHooks(ClassLoader cl, Class<?> entryCls) {
        Class<?> hunImpl;
        try {
            hunImpl = Class.forName(CLS_HUN_IMPL, false, cl);
        } catch (Throwable t) {
            log(5, TAG, "HeadsUpManagerImpl not found, swipe-to-mute unavailable");
            return;
        }

        // 1. 记录静音
        try {
            Method snooze = hunImpl.getDeclaredMethod("snooze",
                    android.service.notification.StatusBarNotification.class);
            snooze.setAccessible(true);
            hook(snooze)
                    .setId("compact_banner.swipe_mute")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        try {
                            Object sbn = chain.getArg(0);
                            String pkg = packageOf(sbn);
                            if (pkg != null && muteEnabled()) {
                                long ms = muteMillis();
                                MUTED.put(pkg, System.currentTimeMillis() + ms);
                                log(3, TAG, "banner swiped away, muting " + pkg
                                        + " for " + (ms / 60000L) + " min");
                            }
                        } catch (Throwable t) {
                            log(5, TAG, "snooze bookkeeping failed: " + t);
                        }
                        return chain.proceed();
                    });
            log(3, TAG, "hooked " + CLS_HUN_IMPL + "#snooze (swipe to mute 5 min)");
        } catch (Throwable t) {
            log(5, TAG, "hook snooze failed: " + t);
        }

        // 2. 静音期内拦掉横幅
        try {
            Method show = hunImpl.getDeclaredMethod("showNotification", entryCls, boolean.class);
            show.setAccessible(true);
            hook(show)
                    .setId("compact_banner.mute_suppress")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        String pkg = null;
                        try {
                            pkg = packageOfEntry(chain.getArg(0));
                        } catch (Throwable ignored) {
                        }
                        if (pkg != null && isMuted(pkg)) {
                            long left = (MUTED.get(pkg) - System.currentTimeMillis()) / 1000;
                            log(3, TAG, "suppressed banner for " + pkg + " (" + left + "s left)");
                            return null;      // 不执行 = 这条通知不弹横幅
                        }
                        return chain.proceed();
                    });
            log(3, TAG, "hooked " + CLS_HUN_IMPL + "#showNotification (muted packages suppressed)");
        } catch (Throwable t) {
            log(5, TAG, "hook showNotification failed: " + t);
        }
    }

    private boolean muteEnabled() {
        try {
            return prefs == null || prefs.getBoolean("mute_enabled", true);
        } catch (Throwable t) {
            return true;
        }
    }

    private long muteMillis() {
        int m = 5;
        try {
            if (prefs != null) {
                m = prefs.getInt("mute_minutes", 5);
            }
        } catch (Throwable ignored) {
        }
        if (m < 1) {
            m = 5;
        }
        if (m > 1440) {
            m = 1440;
        }
        return m * 60_000L;
    }

    private boolean blockReplyClick() {
        try {
            return prefs == null || prefs.getBoolean("block_reply_click", true);
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean isMuted(String pkg) {
        Long until = MUTED.get(pkg);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() >= until) {
            MUTED.remove(pkg);
            return false;
        }
        return true;
    }

    private static String packageOf(Object sbn) {
        if (sbn == null) {
            return null;
        }
        try {
            return (String) sbn.getClass().getMethod("getPackageName").invoke(sbn);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String packageOfEntry(Object entry) {
        if (entry == null) {
            return null;
        }
        try {
            Object sbn = entry.getClass().getMethod("getSbn").invoke(entry);
            return packageOf(sbn);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 设置页写入的配置，SystemUI 进程里通过 lspd 代理读取。 */
    private android.content.SharedPreferences prefs;

    private static final java.util.concurrent.atomic.AtomicInteger CALLS =
            new java.util.concurrent.atomic.AtomicInteger();

    /** pipReply 被拦下来的次数，用于日志。 */
    private static final java.util.concurrent.atomic.AtomicInteger PIP_BLOCKED =
            new java.util.concurrent.atomic.AtomicInteger();

    /** MessagingStyle.Message 反射句柄，懒加载缓存，避免每条通知都 Class.forName。 */
    private static volatile Class<?> sMessageCls;
    private static volatile Method sGetMessageFromBundle;
    private static volatile Method sGetText;

    private static Object messageText(Object messageBundle) throws Throwable {
        if (sGetMessageFromBundle == null) {
            Class<?> cls = Class.forName("android.app.Notification$MessagingStyle$Message");
            sGetMessageFromBundle = cls.getMethod("getMessageFromBundle", Bundle.class);
            sGetText = cls.getMethod("getText");
            sMessageCls = cls;
        }
        Object msg = sGetMessageFromBundle.invoke(null, messageBundle);
        if (msg == null) {
            return null;
        }
        return sGetText.invoke(msg);
    }

    /**
     * android.text 为空（null、空串、纯空白）时，从其他字段里找一条能当正文的文本写回去。
     * 返回写入的内容；没找到返回 null。系统限制正文长度，这里截到 512 字符，避免把
     * 超长 bigText 塞进去把横幅撑开。
     */
    /** 日志里描述 extras 的关键字段，用来定位到底是哪个字段空了。 */
    private static String describe(Bundle extras) {
        if (extras == null) {
            return " <null>";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(" title=").append(brief(extras.getCharSequence(K_TITLE)));
        sb.append(" text=").append(brief(extras.getCharSequence(K_TEXT)));
        CharSequence big = extras.getCharSequence(K_BIG_TEXT);
        sb.append(" big=").append(big == null ? "-" : String.valueOf(big.length()));
        try {
            Parcelable[] msgs = extras.getParcelableArray(K_MESSAGES);
            sb.append(" msgs=").append(msgs == null ? 0 : msgs.length);
        } catch (Throwable t) {
            sb.append(" msgs=?");
        }
        try {
            CharSequence[] lines = extras.getCharSequenceArray(K_TEXT_LINES);
            sb.append(" lines=").append(lines == null ? 0 : lines.length);
        } catch (Throwable t) {
            sb.append(" lines=?");
        }
        CharSequence sub = extras.getCharSequence(K_SUB_TEXT);
        sb.append(" sub=").append(brief(sub));
        return sb.toString();
    }

    /** 日志用短摘要：留引号看得出空串和 null 的区别。 */
    private static String brief(CharSequence s) {
        if (s == null) {
            return "<null>";
        }
        String str = s.toString();
        if (str.length() == 0) {
            return "\"\"";
        }
        str = str.replace("\n", " ");
        return str.length() > 24 ? str.substring(0, 24) + "…" : str;
    }

    private CharSequence fillMissingText(Object entry, Object extrasArg) {
        try {
            Notification n = notificationOf(entry);
            Bundle extras = extrasArg instanceof Bundle ? (Bundle) extrasArg : (n != null ? n.extras : null);
            if (extras == null) {
                return null;
            }
            CharSequence original = extras.getCharSequence(K_TEXT);
            if (!isEmpty(original)) {
                return null;        // 原本就有正文，不动
            }
            if (original != null) {
                // 有值但全是空白/零宽字符，记一条，方便判断是哪个应用这么干
                log(3, TAG, "blank text (len=" + original.length() + "), trying fallback");
            }

            CharSequence found = null;

            CharSequence big = extras.getCharSequence(K_BIG_TEXT);
            if (!isEmpty(big)) {
                found = big;
            }

            if (found == null) {
                found = lastMessageText(extras);
            }

            if (found == null) {
                CharSequence[] lines = extras.getCharSequenceArray(K_TEXT_LINES);
                if (lines != null) {
                    for (int i = lines.length - 1; i >= 0; i--) {
                        if (!isEmpty(lines[i])) {
                            found = lines[i];
                            break;
                        }
                    }
                }
            }

            if (found == null) {
                CharSequence sub = extras.getCharSequence(K_SUB_TEXT);
                if (!isEmpty(sub)) {
                    found = sub;
                }
            }

            if (found == null) {
                return null;
            }

            String s = found.toString();
            if (s.length() > MAX_LEN) {
                // 按码位截断：直接 substring 可能把 emoji 的代理对劈成半个字符
                int end = s.offsetByCodePoints(0, Math.min(s.codePointCount(0, s.length()), MAX_LEN));
                s = s.substring(0, end);
            }
            CharSequence value = s;

            extras.putCharSequence(K_TEXT, value);
            if (n != null && n.extras != null && n.extras != extras) {
                n.extras.putCharSequence(K_TEXT, value);
            }
            return value;
        } catch (Throwable t) {
            log(5, TAG, "fillMissingText failed: " + t);
            return null;
        }
    }

    /** MessagingStyle 最后一条消息的文本。 */
    private static CharSequence lastMessageText(Bundle extras) {
        try {
            Parcelable[] msgs = extras.getParcelableArray(K_MESSAGES);
            if (msgs == null || msgs.length == 0) {
                return null;
            }
            Object last = msgs[msgs.length - 1];
            if (!(last instanceof Bundle)) {
                return null;
            }
            // android.jar 里没有公开的 getMessageFromBundle，走反射（句柄已缓存）
            Object t = messageText(last);
            if (!(t instanceof CharSequence)) {
                return null;
            }
            CharSequence text = (CharSequence) t;
            return isEmpty(text) ? null : text;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Notification notificationOf(Object entry) {
        if (entry == null) {
            return null;
        }
        try {
            Object sbn = entry.getClass().getMethod("getSbn").invoke(entry);
            if (sbn == null) {
                return null;
            }
            Object n = sbn.getClass().getMethod("getNotification").invoke(sbn);
            return n instanceof Notification ? (Notification) n : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean hasFullScreenIntent(Object entry) {
        Notification n = notificationOf(entry);
        return n != null && n.fullScreenIntent != null;
    }

    /** null、空串、纯空白、零宽字符都算空。 */
    private static boolean isEmpty(CharSequence s) {
        if (s == null) {
            return true;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\t' && c != '\n' && c != '\r' && c != '\u200b' && c != '\u00a0') {
                return false;
            }
        }
        return true;
    }
}
