package com.example.voiceassistant.features.hud;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.listenviz.ListenLabels;
import com.example.voiceassistant.features.listenviz.ListenState;
import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Circular mic button with a glowing ring (a sweep arc while listening or thinking) flanked by a live waveform. It draws from the
 * hero's {@link HudAnim} and is invalidated by {@link HudView}'s frame loop, so it adds no loop of its own.
 */
public class HudMicView extends View {
    private static final int HIST = 24;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path wave = new Path();
    private final float d;
    private HudView hero;
    private boolean tamil;
    private String wakeWord = "Hey Jarvis";

    public HudMicView(Context c) {
        this(c, null);
    }

    public HudMicView(Context c, AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setClickable(true);
        setContentDescription(ListenLabels.label(S.IDLE, wakeWord, false));
    }

    public void bind(HudView h, boolean tamil, String wakeWord) {
        hero = h;
        this.tamil = tamil;
        if (wakeWord != null && !wakeWord.isEmpty()) this.wakeWord = wakeWord;
        if (h != null) h.setCompanion(this);
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(resolveSize((int) (320 * d), w), (int) (96 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        HudAnim a = hero == null ? null : hero.anim();
        S s = hero == null ? S.IDLE : hero.state();
        setContentDescription(ListenLabels.label(s, wakeWord, tamil));
        float w = getWidth();
        float cx = w / 2f;
        float cy = getHeight() / 2f;
        float br = 30f * d;
        boolean paused = s == S.PAUSED;
        int cyan = paused ? 0xFF7A8696 : HudGeometry.CYAN;
        int purple = paused ? 0xFF5A6270 : HudGeometry.PURPLE;
        if (s == S.ERROR) {
            cyan = 0xFFFF4D6A;
            purple = 0xFFFF4D6A;
        }
        if (a != null) {
            drawSide(c, a, 10f * d, cx - br - 12f * d, cy, true, cyan, s);
            drawSide(c, a, cx + br + 12f * d, w - 10f * d, cy, false, cyan, s);
        }
        // button
        fill.setColor(0xFF0A1226);
        c.drawCircle(cx, cy, br, fill);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStrokeWidth(8f * d);
        stroke.setColor(HudGeometry.withAlpha(purple, 45));
        c.drawCircle(cx, cy, br, stroke);
        stroke.setStrokeWidth(2.5f * d);
        stroke.setColor(HudGeometry.withAlpha(purple, 230));
        c.drawCircle(cx, cy, br, stroke);
        box.set(cx - br, cy - br, cx + br, cy + br);
        float t = a == null ? 0f : a.time;
        float sweep;
        float start;
        switch (s) {
            case LISTENING:
                sweep = 90f + 200f * (a == null ? 0f : a.level);
                start = t * 240f;
                break;
            case THINKING:
                sweep = 110f;
                start = t * 360f;
                break;
            case SPEAKING:
                sweep = 360f;
                start = 0f;
                break;
            case PAUSED:
                sweep = 0f;
                start = 0f;
                break;
            default:
                sweep = 70f;
                start = t * 60f;
        }
        if (sweep > 0f) {
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(8f * d);
            stroke.setColor(HudGeometry.withAlpha(cyan, 50));
            c.drawArc(box, start - 90f, sweep, false, stroke);
            stroke.setStrokeWidth(3f * d);
            stroke.setColor(cyan);
            c.drawArc(box, start - 90f, sweep, false, stroke);
        }
        drawMic(c, cx, cy, paused ? 0xFF9FB0C0 : 0xFFBFF8FF, paused);
    }

    private void drawMic(Canvas c, float cx, float cy, int color, boolean slash) {
        stroke.setColor(color);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(2f * d);
        fill.setColor(color);
        box.set(cx - 5f * d, cy - 15f * d, cx + 5f * d, cy + 2f * d);
        c.drawRoundRect(box, 5f * d, 5f * d, fill);
        box.set(cx - 9f * d, cy - 9f * d, cx + 9f * d, cy + 8f * d);
        c.drawArc(box, 0f, 180f, false, stroke);
        c.drawLine(cx, cy + 8f * d, cx, cy + 13f * d, stroke);
        c.drawLine(cx - 5f * d, cy + 13f * d, cx + 5f * d, cy + 13f * d, stroke);
        if (slash) {
            stroke.setColor(0xFFFF8FA3);
            c.drawLine(cx - 11f * d, cy - 13f * d, cx + 11f * d, cy + 15f * d, stroke);
        }
    }

    /** One flank: newest samples sit next to the button, older ones fade out toward the screen edge. */
    private void drawSide(Canvas c, HudAnim a, float x0, float x1, float cy, boolean left, int color, S s) {
        WaveBuffer wb = a.wave;
        int n = 40;
        float amp = 30f * d * (left ? 1f : 0.55f);
        float shimmer = a.params.shimmer;
        wave.reset();
        for (int j = 0; j < n; j++) {
            float f = (float) j / (n - 1); // 0 at the button, 1 at the edge
            float x = left ? x1 - (x1 - x0) * f : x0 + (x1 - x0) * f;
            int idx = wb.size() - 1 - Math.min(HIST - 1, (int) (f * (HIST - 1))) - (left ? 0 : 3);
            float v = wb.get(Math.max(0, idx));
            float carrier = (float) Math.sin(j * 1.7f - a.time * 16f);
            float jitter = (float) Math.sin(j * 3.1f + a.time * 6f) * shimmer;
            float edge = 1f - f * f;
            float y = cy - (v * carrier + jitter) * edge * amp;
            if (j == 0) wave.moveTo(x, y);
            else wave.lineTo(x, y);
        }
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeWidth(5f * d);
        stroke.setColor(HudGeometry.withAlpha(color, 45));
        c.drawPath(wave, stroke);
        stroke.setStrokeWidth(1.4f * d);
        stroke.setColor(HudGeometry.withAlpha(color, 255));
        c.drawPath(wave, stroke);
    }
}
