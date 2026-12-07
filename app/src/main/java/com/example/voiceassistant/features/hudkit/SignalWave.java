package com.example.voiceassistant.features.hudkit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * Mirrored bars like an audio meter. Decoration only: Android gives an app no level for the call audio, so the bars just show
 * "connected" (moving) or "quiet" (a low line: muted, on hold, dialing).
 */
public class SignalWave extends View {
    private final HudTicker ticker = new HudTicker(this);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private boolean live;
    private int accent = HudKit.CYAN;

    public SignalWave(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        bar.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setLive(boolean on) {
        if (live == on) return;
        live = on;
        invalidate();
    }

    public void setAccent(int color) {
        accent = color;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ticker.attached();
    }

    @Override
    protected void onDetachedFromWindow() {
        ticker.detached();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        ticker.visibilityChanged();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float step = 5 * density;
        int n = Math.max(8, (int) (w / step));
        float gap = w / n;
        bar.setStrokeWidth(Math.max(1.5f, gap * 0.45f));
        float mid = h / 2f;
        float t = ticker.seconds();
        for (int i = 0; i < n; i++) {
            float x = (i + 0.5f) / n;
            float v = Math.abs(HudKit.wave(x, t, live));
            float half = Math.max(1.5f * density, v * (h / 2f - 2 * density));
            int alpha = live ? 120 + (int) (135 * v) : 90;
            bar.setColor(HudKit.withAlpha(i % 7 == 3 && live ? HudKit.AMBER : accent, alpha));
            float px = (i + 0.5f) * gap;
            c.drawLine(px, mid - half, px, mid + half, bar);
        }
    }
}
