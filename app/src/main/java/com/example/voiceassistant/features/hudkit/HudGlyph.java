package com.example.voiceassistant.features.hudkit;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Thin line icons drawn in code (no image files), on a 24-unit grid. As a "badge" the icon sits in a glowing circle,
 * which fills with the accent when the badge is active (for example Mute while muted).
 */
public final class HudGlyph extends Drawable {
    public enum Kind { MIC, MIC_OFF, DIALPAD, SPEAKER, PAUSE, SWAP, STAR, BACKSPACE, CALL_IN, CALL_OUT, MISSED, CHEVRON, PLUS }

    private Kind kind;
    private final int sizePx;
    private final boolean badge;
    private final float density;
    private int accent;
    private boolean active;
    private int alpha = 255;

    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p = new Path();
    private final RectF o = new RectF();

    public HudGlyph(Kind kind, int accent, int sizeDp, boolean badge, float density) {
        this.kind = kind;
        this.accent = accent;
        this.badge = badge;
        this.density = density <= 0 ? 1f : density;
        this.sizePx = Math.round(sizeDp * this.density);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
    }

    public void setKind(Kind k) {
        if (k == kind) return;
        kind = k;
        invalidateSelf();
    }

    public void setActive(boolean on) {
        if (on == active) return;
        active = on;
        invalidateSelf();
    }

    public void setAccent(int color) {
        accent = color;
        invalidateSelf();
    }

    @Override
    public int getIntrinsicWidth() {
        return sizePx;
    }

    @Override
    public int getIntrinsicHeight() {
        return sizePx;
    }

    private int a(int color) {
        return alpha >= 255 ? color : HudKit.withAlpha(color, (color >>> 24) * alpha / 255);
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float size = Math.min(b.width(), b.height());
        if (size <= 0) return;
        float cx = b.exactCenterX();
        float cy = b.exactCenterY();
        int ink = accent;
        if (badge) {
            float rad = size / 2f - 3 * density;
            fill.setColor(a(active ? HudKit.withAlpha(accent, 230) : HudKit.PANEL));
            c.drawCircle(cx, cy, rad, fill);
            stroke.setStrokeWidth(5 * density);
            stroke.setColor(a(HudKit.withAlpha(accent, active ? 70 : 30)));
            c.drawCircle(cx, cy, rad, stroke);
            stroke.setStrokeWidth(1.3f * density);
            stroke.setColor(a(HudKit.withAlpha(accent, active ? 255 : 170)));
            c.drawCircle(cx, cy, rad, stroke);
            if (active) ink = HudKit.onAccent(accent);
            size = size * 0.5f;
        }
        float u = size / 24f;
        float x0 = cx - 12 * u;
        float y0 = cy - 12 * u;
        stroke.setStrokeWidth(Math.max(1.2f * density, 1.8f * u));
        stroke.setColor(a(ink));
        fill.setColor(a(ink));
        c.save();
        c.translate(x0, y0);
        c.scale(u, u);
        stroke.setStrokeWidth(stroke.getStrokeWidth() / u);
        icon(c);
        c.restore();
    }

    private void icon(Canvas c) {
        p.reset();
        switch (kind) {
            case MIC:
            case MIC_OFF:
                o.set(9, 3, 15, 14);
                c.drawRoundRect(o, 3, 3, stroke);
                p.moveTo(6, 11);
                p.cubicTo(6, 19, 18, 19, 18, 11);
                p.moveTo(12, 17);
                p.lineTo(12, 21);
                p.moveTo(9, 21);
                p.lineTo(15, 21);
                c.drawPath(p, stroke);
                if (kind == Kind.MIC_OFF) c.drawLine(4, 4, 20, 20, stroke);
                break;
            case DIALPAD:
                for (int row = 0; row < 4; row++) {
                    for (int col = 0; col < 3; col++) {
                        if (row == 3 && col != 1) continue;
                        c.drawCircle(6 + col * 6, 3.5f + row * 5.5f, 1.6f, fill);
                    }
                }
                break;
            case SPEAKER:
                p.moveTo(3, 9);
                p.lineTo(7, 9);
                p.lineTo(12, 4.5f);
                p.lineTo(12, 19.5f);
                p.lineTo(7, 15);
                p.lineTo(3, 15);
                p.close();
                c.drawPath(p, stroke);
                o.set(10, 8, 17, 16);
                c.drawArc(o, -55, 110, false, stroke);
                o.set(9, 4.5f, 21, 19.5f);
                c.drawArc(o, -55, 110, false, stroke);
                break;
            case PAUSE:
                c.drawLine(9, 5, 9, 19, stroke);
                c.drawLine(15, 5, 15, 19, stroke);
                break;
            case SWAP:
                p.moveTo(4, 8);
                p.lineTo(19, 8);
                p.moveTo(15, 4);
                p.lineTo(19, 8);
                p.lineTo(15, 12);
                p.moveTo(20, 16);
                p.lineTo(5, 16);
                p.moveTo(9, 12);
                p.lineTo(5, 16);
                p.lineTo(9, 20);
                c.drawPath(p, stroke);
                break;
            case STAR:
                for (int i = 0; i < 10; i++) {
                    double ang = Math.toRadians(-90 + i * 36);
                    float rad = i % 2 == 0 ? 9.5f : 4f;
                    float x = 12 + (float) (Math.cos(ang) * rad);
                    float y = 12.5f + (float) (Math.sin(ang) * rad);
                    if (i == 0) p.moveTo(x, y);
                    else p.lineTo(x, y);
                }
                p.close();
                c.drawPath(p, stroke);
                break;
            case BACKSPACE:
                p.moveTo(8, 5);
                p.lineTo(21, 5);
                p.lineTo(21, 19);
                p.lineTo(8, 19);
                p.lineTo(2.5f, 12);
                p.close();
                p.moveTo(11, 9);
                p.lineTo(17, 15);
                p.moveTo(17, 9);
                p.lineTo(11, 15);
                c.drawPath(p, stroke);
                break;
            case CALL_IN:
                p.moveTo(18, 6);
                p.lineTo(6, 18);
                p.moveTo(6, 9);
                p.lineTo(6, 18);
                p.lineTo(15, 18);
                c.drawPath(p, stroke);
                break;
            case CALL_OUT:
                p.moveTo(6, 18);
                p.lineTo(18, 6);
                p.moveTo(9, 6);
                p.lineTo(18, 6);
                p.lineTo(18, 15);
                c.drawPath(p, stroke);
                break;
            case MISSED:
                c.drawLine(6, 6, 18, 18, stroke);
                c.drawLine(18, 6, 6, 18, stroke);
                break;
            case CHEVRON:
                p.moveTo(9, 5);
                p.lineTo(16, 12);
                p.lineTo(9, 19);
                c.drawPath(p, stroke);
                break;
            case PLUS:
            default:
                c.drawLine(12, 5, 12, 19, stroke);
                c.drawLine(5, 12, 19, 12, stroke);
                break;
        }
    }

    @Override
    public void setAlpha(int a) {
        alpha = a;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        stroke.setColorFilter(cf);
        fill.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
