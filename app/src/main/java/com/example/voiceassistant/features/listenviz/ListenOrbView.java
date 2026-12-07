package com.example.voiceassistant.features.listenviz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.PowerManager;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Orb that shows what Jarvis is doing. Each state has its own shape as well as colour:
 * LISTENING pulsing filled circle, THINKING spinning arc, SPEAKING three moving bars,
 * WAKE standby hollow ring with a dot, PAUSED grey circle with a slash, ERROR triangle with "!".
 * Animates only while attached, visible and the screen is on. Set a label TextView with {@link #setLabelView}.
 */
public class ListenOrbView extends View implements ListenState.Listener {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private S state = S.IDLE;
    private float level;
    private float shown;
    private boolean animating;
    private boolean screenOn = true;
    private boolean tamil;
    private String wakeWord = "Hey Jarvis";
    private android.widget.TextView labelView;

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            animating = false;
            shown = Pulse.smooth(shown, level);
            invalidate();
            scheduleFrame();
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            if (screenOn) scheduleFrame();
        }
    };

    public ListenOrbView(Context c) {
        this(c, null);
    }

    public ListenOrbView(Context c, AttributeSet a) {
        super(c, a);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setContentDescription(ListenLabels.label(S.IDLE, wakeWord, false));
    }

    public void setLabelView(android.widget.TextView t) {
        labelView = t;
        updateLabel();
    }

    public void setTamil(boolean on) {
        tamil = on;
        updateLabel();
    }

    public void setWakeWord(String w) {
        if (w != null && !w.trim().isEmpty()) wakeWord = w.trim();
        updateLabel();
    }

    @Override
    public void onListenState(S s, float lvl) {
        boolean changed = s != state;
        state = s;
        level = lvl;
        if (changed) updateLabel();
        scheduleFrame();
        if (!needsFrames()) invalidate();
    }

    private void updateLabel() {
        String text = ListenLabels.label(state, wakeWord, tamil, ListenState.errorText());
        setContentDescription(text);
        if (labelView != null) {
            labelView.setText(text);
            labelView.setTextColor(ListenLabels.color(state));
        }
    }

    private boolean needsFrames() {
        return state == S.LISTENING || state == S.THINKING || state == S.SPEAKING;
    }

    private void scheduleFrame() {
        if (animating || !needsFrames() || !screenOn || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimation(frame);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
            screenOn = pm == null || pm.isInteractive();
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            getContext().registerReceiver(screen, f);
        } catch (RuntimeException ignored) {
        }
        ListenState.addListener(this);
        state = ListenState.state();
        level = ListenState.level();
        updateLabel();
        scheduleFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        ListenState.removeListener(this);
        try {
            getContext().unregisterReceiver(screen);
        } catch (RuntimeException ignored) {
        }
        removeCallbacks(frame);
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE) scheduleFrame();
        else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int def = (int) (96 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(def, w), resolveSize(def, h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;
        float r = size / 2f * 0.9f;
        int color = ListenLabels.color(state);
        stroke.setStrokeWidth(Math.max(2f, size * 0.06f));
        stroke.setColor(color);
        fill.setColor(color);
        long t = android.os.SystemClock.uptimeMillis();
        switch (state) {
            case LISTENING: {
                float s = Pulse.scale(shown);
                fill.setAlpha(60);
                c.drawCircle(cx, cy, r, fill);
                fill.setColor(color);
                c.drawCircle(cx, cy, r * s * 0.8f, fill);
                stroke.setAlpha(160);
                c.drawCircle(cx, cy, r * (0.6f + 0.4f * shown), stroke);
                break;
            }
            case THINKING: {
                box.set(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f);
                c.drawArc(box, (t % 1000L) * 0.36f, 270f, false, stroke);
                break;
            }
            case SPEAKING: {
                float bw = r * 0.28f;
                for (int i = 0; i < 3; i++) {
                    double ph = (t % 700L) / 700.0 * 2 * Math.PI + i * 1.3;
                    float bh = r * (0.45f + 0.45f * (float) Math.abs(Math.sin(ph)));
                    float x = cx + (i - 1) * bw * 1.7f;
                    box.set(x - bw / 2, cy - bh / 2, x + bw / 2, cy + bh / 2);
                    c.drawRoundRect(box, bw / 2, bw / 2, fill);
                }
                break;
            }
            case WAKE_WORD_STANDBY: {
                stroke.setAlpha(255);
                c.drawCircle(cx, cy, r * 0.8f, stroke);
                c.drawCircle(cx, cy, r * 0.18f, fill);
                break;
            }
            case PAUSED: {
                stroke.setAlpha(255);
                c.drawCircle(cx, cy, r * 0.8f, stroke);
                // mic body and a slash across it
                box.set(cx - r * 0.15f, cy - r * 0.4f, cx + r * 0.15f, cy + r * 0.1f);
                c.drawRoundRect(box, r * 0.15f, r * 0.15f, fill);
                c.drawLine(cx - r * 0.5f, cy - r * 0.5f, cx + r * 0.5f, cy + r * 0.5f, stroke);
                break;
            }
            case ERROR: {
                path.reset();
                path.moveTo(cx, cy - r * 0.8f);
                path.lineTo(cx + r * 0.85f, cy + r * 0.65f);
                path.lineTo(cx - r * 0.85f, cy + r * 0.65f);
                path.close();
                stroke.setAlpha(255);
                stroke.setStrokeJoin(Paint.Join.ROUND);
                c.drawPath(path, stroke);
                c.drawLine(cx, cy - r * 0.3f, cx, cy + r * 0.15f, stroke);
                c.drawCircle(cx, cy + r * 0.4f, stroke.getStrokeWidth() / 2f, fill);
                break;
            }
            default: {
                fill.setAlpha(90);
                c.drawCircle(cx, cy, r * 0.45f, fill);
            }
        }
        fill.setAlpha(255);
        stroke.setAlpha(255);
    }
}
