package com.example.voiceassistant.features.hudkit;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** The screen background: deep navy, a faint blueprint grid, a soft cyan glow near the top and thin braces at the screen corners. Still. */
public final class HudBackdrop extends Drawable {
    private final float density;
    private final Paint base = new Paint();
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint brace = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HudBackdrop(float density) {
        this.density = density <= 0 ? 1f : density;
        grid.setColor(HudKit.withAlpha(HudKit.CYAN, 12));
        grid.setStrokeWidth(1);
        brace.setStyle(Paint.Style.STROKE);
        brace.setStrokeWidth(1.5f * this.density);
        brace.setColor(HudKit.withAlpha(HudKit.CYAN, 90));
    }

    @Override
    protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        if (b.height() <= 0 || b.width() <= 0) return;
        base.setShader(new LinearGradient(0, b.top, 0, b.bottom, HudKit.BG_TOP, HudKit.BG_BOTTOM, Shader.TileMode.CLAMP));
        glow.setShader(new RadialGradient(b.exactCenterX(), b.top + b.height() * 0.22f, b.width() * 0.75f,
                HudKit.withAlpha(HudKit.CYAN, 26), 0x00000000, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        if (b.width() <= 0 || b.height() <= 0) return;
        c.drawRect(b, base);
        float step = 28 * density;
        for (float x = b.left + step; x < b.right; x += step) c.drawLine(x, b.top, x, b.bottom, grid);
        for (float y = b.top + step; y < b.bottom; y += step) c.drawLine(b.left, y, b.right, y, grid);
        c.drawRect(b, glow);
        float m = 6 * density;
        float len = 22 * density;
        float l = b.left + m;
        float t = b.top + m;
        float r = b.right - m;
        float bo = b.bottom - m;
        c.drawLine(l, t, l + len, t, brace);
        c.drawLine(l, t, l, t + len, brace);
        c.drawLine(r, t, r - len, t, brace);
        c.drawLine(r, t, r, t + len, brace);
        c.drawLine(l, bo, l + len, bo, brace);
        c.drawLine(l, bo, l, bo - len, brace);
        c.drawLine(r, bo, r - len, bo, brace);
        c.drawLine(r, bo, r, bo - len, brace);
    }

    @Override
    public void setAlpha(int a) {
        base.setAlpha(a);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        base.setColorFilter(cf);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
