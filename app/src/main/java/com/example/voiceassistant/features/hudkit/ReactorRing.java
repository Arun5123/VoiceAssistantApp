package com.example.voiceassistant.features.hudkit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.FrameLayout;

/**
 * Turning HUD rings drawn behind whatever this frame holds (an avatar, a star, nothing): a glow, a tick ring, two arc rings turning
 * opposite ways and an inner dotted ring. {@link #setBusy} speeds the rings up (a call ringing or connected).
 */
public class ReactorRing extends FrameLayout {
    private final HudTicker ticker = new HudTicker(this);
    private final float density;
    private int accent = HudKit.CYAN;
    private boolean busy;
    private boolean core;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private int haloFor = -1;

    public ReactorRing(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setAccent(int color) {
        accent = color;
        haloFor = -1;
        invalidate();
    }

    public void setBusy(boolean b) {
        busy = b;
    }

    /** Draws a small bright core in the middle (for the empty ring used as Jarvis's mark). */
    public void setCore(boolean on) {
        core = on;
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
    protected void onVisibilityChanged(android.view.View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        ticker.visibilityChanged();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float R = Math.min(w, h) / 2f - 2 * density;
        if (R <= 0) return;
        float t = ticker.seconds();
        float speed = busy ? 2.2f : 1f;

        int size = Math.round(R);
        if (haloFor != size) {
            haloFor = size;
            halo.setShader(new RadialGradient(cx, cy, R, new int[]{HudKit.withAlpha(accent, 70), HudKit.withAlpha(accent, 18), 0x00000000},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        }
        c.drawCircle(cx, cy, R, halo);

        // Tick ring.
        p.setStrokeWidth(Math.max(1f, density));
        p.setColor(HudKit.withAlpha(accent, 110));
        float tick0 = R * 0.93f;
        int ticks = R > 40 * density ? 60 : 32;
        float rot = HudKit.ringAngle(6f * speed, t);
        for (int i = 0; i < ticks; i++) {
            double a = Math.toRadians(rot + i * 360.0 / ticks);
            float len = i % 5 == 0 ? R * 0.07f : R * 0.035f;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            c.drawLine(cx + cos * tick0, cy + sin * tick0, cx + cos * (tick0 - len), cy + sin * (tick0 - len), p);
        }

        // Outer arc ring: three bright segments.
        float r1 = R * 0.80f;
        oval.set(cx - r1, cy - r1, cx + r1, cy + r1);
        p.setStrokeWidth(Math.max(2f, R * 0.05f));
        p.setColor(HudKit.withAlpha(accent, 230));
        float a1 = HudKit.ringAngle(24f * speed, t);
        for (int i = 0; i < 3; i++) c.drawArc(oval, a1 + i * 120f, 70f, false, p);
        p.setStrokeWidth(Math.max(1f, R * 0.012f));
        p.setColor(HudKit.withAlpha(accent, 70));
        c.drawCircle(cx, cy, r1, p);

        // Middle arcs: purple, turning the other way.
        float r2 = R * 0.68f;
        oval.set(cx - r2, cy - r2, cx + r2, cy + r2);
        p.setStrokeWidth(Math.max(1.5f, R * 0.025f));
        p.setColor(HudKit.withAlpha(HudKit.PURPLE, 200));
        float a2 = HudKit.ringAngle(-40f * speed, t);
        c.drawArc(oval, a2, 50f, false, p);
        c.drawArc(oval, a2 + 180f, 50f, false, p);

        // Inner dotted ring.
        float r3 = R * 0.58f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(HudKit.withAlpha(accent, 150));
        float a3 = HudKit.ringAngle(12f * speed, t);
        float dot = Math.max(1f, R * 0.012f);
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(a3 + i * 15.0);
            c.drawCircle(cx + (float) Math.cos(a) * r3, cy + (float) Math.sin(a) * r3, dot, p);
        }
        if (core) {
            float pulse = 0.85f + 0.15f * (float) Math.sin(t * 3.0);
            p.setColor(HudKit.withAlpha(accent, 255));
            c.drawCircle(cx, cy, R * 0.22f * pulse, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, R * 0.12f * pulse, p);
        }
        p.setStyle(Paint.Style.STROKE);
    }
}
