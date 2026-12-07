package com.example.voiceassistant.features.particles;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

/** Loading indicator: small particles rotating in a ring with fading comet tails. Animates only while visible. */
public class ParticleSpinnerView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int color = 0xFF4FC3F7;
    private boolean animating;
    private boolean reduced;
    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            animating = false;
            invalidate();
            schedule();
        }
    };

    public ParticleSpinnerView(Context c) {
        this(c, null);
    }

    public ParticleSpinnerView(Context c, AttributeSet a) {
        super(c, a);
        paint.setStyle(Paint.Style.FILL);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setColor(int argb) {
        color = argb;
        invalidate();
    }

    private void schedule() {
        if (animating || reduced || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimation(frame);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            reduced = Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (RuntimeException ignored) {
        }
        schedule();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(frame);
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View v, int vis) {
        super.onVisibilityChanged(v, vis);
        if (vis == VISIBLE) schedule();
        else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int vis) {
        super.onWindowVisibilityChanged(vis);
        if (vis == VISIBLE) schedule();
        else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int d = (int) (36 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(d, w), resolveSize(d, h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float ring = size * 0.38f;
        float dot = size * 0.075f;
        float t = reduced ? 0f : (SystemClock.uptimeMillis() % 100000L) / 1000f;
        int rgb = color & 0x00FFFFFF;
        for (int comet = 0; comet < SpinnerMath.COMETS; comet++) {
            for (int k = 0; k < SpinnerMath.TAIL; k++) {
                float a = SpinnerMath.angle(comet, k, t);
                paint.setColor(rgb | (SpinnerMath.alpha(k) << 24));
                c.drawCircle(cx + (float) Math.cos(a) * ring, cy + (float) Math.sin(a) * ring,
                        dot * SpinnerMath.size(k), paint);
            }
        }
    }
}
