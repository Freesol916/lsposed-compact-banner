package io.github.freesol916.bannerlite;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * COUI 风格开关（ColorOS 设计语言：44x26dp 胶囊轨道 + 白色圆形拇指 + 弹性过渡）。
 * 自绘以避免依赖 ColorOS 私有控件库，任何 ROM 上都能保持一致的 COUI 观感。
 */
public class CouiSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(CouiSwitch view, boolean checked);
    }

    // COUI 17 真实 token（coui_color_blue #0080FF，暗色 #1A8CFF；未选中轨道 couiColorDragHandle）
    private static final int TRACK_ON_LIGHT = 0xFF0080FF;
    private static final int TRACK_ON_DARK = 0xFF1A8CFF;
    private static final int TRACK_OFF = 0x29000000;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();

    private boolean checked;
    private float fraction;
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;
    private boolean touchActivated;

    public CouiSwitch(Context context) {
        this(context, null);
    }

    public CouiSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        thumbPaint.setColor(Color.WHITE);
        thumbPaint.setShadowLayer(dp(1.5f), 0f, dp(1f), 0x33000000);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        setFocusable(true);
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        setChecked(value, true);
    }

    public void setChecked(boolean value, boolean animate) {
        if (checked == value) {
            return;
        }
        checked = value;
        if (animate) {
            if (animator != null) {
                animator.cancel();
            }
            animator = ValueAnimator.ofFloat(fraction, value ? 1f : 0f);
            animator.setDuration(220);
            animator.setInterpolator(new PathInterpolator(0.33f, 0f, 0.15f, 1f));
            animator.addUpdateListener(a -> {
                fraction = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            fraction = value ? 1f : 0f;
            invalidate();
        }
        if (listener != null) {
            listener.onCheckedChanged(this, checked);
        }
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        listener = l;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // COUISwitch: bar_width 44dp, bar_height 24dp
        setMeasuredDimension(resolveSize((int) dp(44), widthMeasureSpec), resolveSize((int) dp(24), heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float radius = h / 2f;
        trackRect.set(0f, 0f, w, h);

        int off = TRACK_OFF;
        int on = isDark() ? TRACK_ON_DARK : TRACK_ON_LIGHT;
        int color = blend(off, on, fraction);
        trackPaint.setColor(color);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        // COUISwitch: outer_circle_width 18dp, circle_padding 3dp
        float margin = dp(3f);
        float thumbR = dp(9f);
        float cx = margin + thumbR + (w - 2f * (margin + thumbR)) * fraction;
        canvas.drawCircle(cx, radius, thumbR, thumbPaint);
    }

    @Override
    public boolean performClick() {
        boolean handled = super.performClick();
        setChecked(!checked);
        return handled;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        switch (event.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                touchActivated = true;
                setAlpha(0.85f);
                return true;
            case android.view.MotionEvent.ACTION_CANCEL:
            case android.view.MotionEvent.ACTION_UP:
                setAlpha(1f);
                if (touchActivated && isInside(event)) {
                    performClick();
                }
                touchActivated = false;
                return true;
            default:
                return true;
        }
    }

    private boolean isInside(android.view.MotionEvent e) {
        return e.getX() >= 0 && e.getX() <= getWidth() && e.getY() >= 0 && e.getY() <= getHeight();
    }

    private static int blend(int from, int to, float f) {
        int a = (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f);
        int r = (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * f);
        int g = (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * f);
        int b = (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f);
        return Color.argb(a, r, g, b);
    }

    private boolean isDark() {
        int mode = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
