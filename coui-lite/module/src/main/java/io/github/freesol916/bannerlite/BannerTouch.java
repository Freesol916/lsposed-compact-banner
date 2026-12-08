package io.github.freesol916.bannerlite;

import android.view.MotionEvent;
import android.view.View;

/**
 * 横幅触摸行为：
 *  - 记录手势位移，用于区分「点击」和「下拉」；
 *  - 点击：拦掉 ActionMode / 浮窗回复，让横幅点了没反应；
 *  - 下拉（位移超过阈值）：放行，正常拉出小窗回复。
 */
public final class BannerTouch {

    /** 位移超过这个值才算下拉手势。 */
    private static final float DRAG_THRESHOLD_DP = 14f;
    /** 抬手后多久内仍认为处于这次手势的判定窗口。 */
    private static final long GESTURE_WINDOW_MS = 900L;

    private static volatile float downY;
    private static volatile float maxDy;
    private static volatile long releasedAt;

    private BannerTouch() {
    }

    public static void observe(MotionEvent e) {
        if (e == null) {
            return;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                maxDy = 0f;
                releasedAt = 0L;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = Math.abs(e.getRawY() - downY);
                if (dy > maxDy) {
                    maxDy = dy;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                releasedAt = System.currentTimeMillis();
                break;
            default:
                break;
        }
    }

    /** 当前（或刚刚结束的）手势是否属于「下拉」。 */
    public static boolean isDragGesture() {
        long now = System.currentTimeMillis();
        if (releasedAt > 0 && now - releasedAt > GESTURE_WINDOW_MS) {
            maxDy = 0f;
            downY = 0f;
            releasedAt = 0L;
            return false;
        }
        return maxDy > DRAG_THRESHOLD_DP * 3f;   // 1080p@480dpi 下约 42px
    }

    /** 吃掉横幅卡片本身的点击，避免误触跳转；下拉手势不受影响。 */
    public static void muteClicks(View root) {
        if (root == null || !Config.blockClick()) {
            return;
        }
        try {
            root.setOnClickListener(v -> {
                CouiHeadModule.log("banner click swallowed");
            });
        } catch (Throwable ignored) {
        }
    }
}
