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
 * A HUD frame for cards and buttons: a dark glass fill, a thin outline with a soft glow, and (for panels) bright corner brackets.
 * {@link Style#SOLID} fills with the accent (Call, End call, the chosen tab). Pressed frames light up.
 */
public final class HudFrame extends Drawable {
    public enum Shape { PANEL, PILL, CIRCLE }

    public enum Style { OUTLINE, SOLID }

    private final Shape shape;
    private final float density;
    private int accent;
    private Style style;
    private boolean pressed;
    private boolean lit;
    private int alpha = 255;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    public HudFrame(Shape shape, int accent, Style style, float density) {
        this.shape = shape;
        this.accent = accent;
        this.style = style;
        this.density = density <= 0 ? 1f : density;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.SQUARE);
    }

    public void set(int accent, Style style) {
        this.accent = accent;
        this.style = style;
        invalidateSelf();
    }

    /** A lit frame glows brighter (an "on" toggle that keeps the outline look). */
    public void setLit(boolean lit) {
        if (this.lit == lit) return;
        this.lit = lit;
        invalidateSelf();
    }

    public int accent() {
        return accent;
    }

    private float dp(float v) {
        return v * density;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        float glow = dp(3);
        r.set(b.left + glow, b.top + glow, b.right - glow, b.bottom - glow);
        float radius = shape == Shape.PANEL ? dp(6) : Math.min(r.width(), r.height()) / 2f;
        boolean bright = pressed || lit;

        int fillColor;
        if (style == Style.SOLID) fillColor = HudKit.withAlpha(accent, pressed ? 255 : 225);
        else if (bright) fillColor = HudKit.withAlpha(accent, 70);
        else fillColor = HudKit.PANEL;
        fill.setColor(scale(fillColor));
        shapePath(r, radius);
        canvas.drawPath(path, fill);

        // Glow: wide faint strokes under the crisp outline.
        int glowBase = style == Style.SOLID || bright ? 70 : 34;
        line.setStrokeWidth(dp(5));
        line.setColor(scale(HudKit.withAlpha(accent, glowBase / 2)));
        canvas.drawPath(path, line);
        line.setStrokeWidth(dp(2.5f));
        line.setColor(scale(HudKit.withAlpha(accent, glowBase)));
        canvas.drawPath(path, line);
        line.setStrokeWidth(dp(1.2f));
        line.setColor(scale(HudKit.withAlpha(accent, style == Style.SOLID || bright ? 255 : 150)));
        canvas.drawPath(path, line);

        if (shape == Shape.PANEL) brackets(canvas);
    }

    private void shapePath(RectF rect, float radius) {
        path.reset();
        if (shape == Shape.CIRCLE) {
            float cx = rect.centerX();
            float cy = rect.centerY();
            path.addCircle(cx, cy, Math.min(rect.width(), rect.height()) / 2f, Path.Direction.CW);
        } else {
            path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        }
    }

    private void brackets(Canvas canvas) {
        float len = HudKit.bracket(r.width(), r.height(), dp(8), dp(18));
        float o = dp(1);
        float lft = r.left - o;
        float top = r.top - o;
        float rgt = r.right + o;
        float bot = r.bottom + o;
        line.setStrokeWidth(dp(2));
        line.setColor(scale(HudKit.withAlpha(accent, 255)));
        path.reset();
        path.moveTo(lft, top + len);
        path.lineTo(lft, top);
        path.lineTo(lft + len, top);
        path.moveTo(rgt - len, top);
        path.lineTo(rgt, top);
        path.lineTo(rgt, top + len);
        path.moveTo(rgt, bot - len);
        path.lineTo(rgt, bot);
        path.lineTo(rgt - len, bot);
        path.moveTo(lft + len, bot);
        path.lineTo(lft, bot);
        path.lineTo(lft, bot - len);
        canvas.drawPath(path, line);
        // A short tick in the middle of the top edge, as on the reference panels.
        line.setStrokeWidth(dp(1.5f));
        line.setColor(scale(HudKit.withAlpha(accent, 120)));
        float mid = r.centerX();
        canvas.drawLine(mid - len, top, mid + len, top, line);
    }

    private int scale(int color) {
        if (alpha >= 255) return color;
        int a = (color >>> 24) * alpha / 255;
        return HudKit.withAlpha(color, a);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean p = false;
        for (int s : state) {
            if (s == android.R.attr.state_pressed) p = true;
        }
        if (p == pressed) return false;
        pressed = p;
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int a) {
        alpha = a;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        fill.setColorFilter(cf);
        line.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
