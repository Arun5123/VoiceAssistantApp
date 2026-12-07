package com.example.voiceassistant.features.particles;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.HudPower;
import com.example.voiceassistant.features.listenviz.ListenLabels;
import com.example.voiceassistant.features.listenviz.ListenState;
import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Small vector version of the mascot for the floating bubble: round head, big eyes, smile, cheeks, ear-pods,
 * antenna and a state ring around it. Faded when idle, full strength while Jarvis is doing something.
 * Frames are drawn only while listening, thinking, speaking or blinking, at the shared {@link HudPower} rate; nothing runs (not even
 * the blink timer) when hidden, with the screen off, in battery saver or below 20% on battery. 15 fps on battery, 60 fps charging.
 */
public class MascotBubbleView extends View implements ListenState.Listener, HudPower.Listener {
    /** The mascot's own wish while active (60 fps); {@link HudKit#paceMs} caps it by the power policy. */
    private static final int ACTIVE_MS = 16;
    /** Clock shown in a still frame. */
    private static final long STILL_CLOCK_MS = 1200L;

    private static final int HEAD = 0xFF6FD8EC;
    private static final int INK = 0xFF0E3B4A;
    private static final int PINK = 0xFFFF9EB5;
    private static final int YELLOW = 0xFFFFD54F;
    private static final long BLINK_GAP_MS = 3600L;
    private static final long BLINK_MS = 180L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private S state = S.IDLE;
    private float level;
    private float shown;
    private long blinkStart;
    private boolean animating;
    private boolean blinkPosted;
    private int policy = HudKit.MS_BATTERY;
    private boolean tamil;
    private String wakeWord = "Hey Jarvis";

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            animating = false;
            shown += (level - shown) * 0.35f;
            invalidate();
            scheduleFrame();
        }
    };

    private final Runnable startBlink = new Runnable() {
        @Override
        public void run() {
            blinkPosted = false;
            if (!live()) return;
            blinkStart = SystemClock.uptimeMillis();
            scheduleFrame();
            postBlink();
        }
    };

    public MascotBubbleView(Context c) {
        this(c, null);
    }

    public MascotBubbleView(Context c, AttributeSet a) {
        super(c, a);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription(ListenLabels.label(S.IDLE, wakeWord, false));
    }

    public void setTamil(boolean on) {
        tamil = on;
        updateLabel();
    }

    public void setWakeWord(String w) {
        if (w != null && !w.trim().isEmpty()) wakeWord = w.trim();
        updateLabel();
    }

    /** Idle-ish states are see-through so the bubble does not hide what is under it. */
    static float restAlpha(S s) {
        if (s == S.LISTENING || s == S.THINKING || s == S.SPEAKING || s == S.ERROR) return 1f;
        return 0.72f;
    }

    @Override
    public void onListenState(S s, float lvl) {
        boolean changed = s != state;
        state = s;
        level = lvl;
        if (changed) {
            updateLabel();
            setAlpha(restAlpha(s));
        }
        scheduleFrame();
        invalidate();
    }

    private void updateLabel() {
        setContentDescription(ListenLabels.label(state, wakeWord, tamil, ListenState.errorText()));
    }

    private boolean blinking() {
        return SystemClock.uptimeMillis() - blinkStart < BLINK_MS;
    }

    private boolean needsFrames() {
        return state == S.LISTENING || state == S.THINKING || state == S.SPEAKING || blinking();
    }

    /** True when the power policy allows motion and the bubble can be seen. */
    private boolean live() {
        return policy > HudKit.STILL && isShown() && isAttachedToWindow();
    }

    private void scheduleFrame() {
        int ms = HudKit.paceMs(policy, needsFrames() ? ACTIVE_MS : HudKit.STILL);
        if (animating || ms <= 0 || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimationDelayed(frame, ms);
    }

    private void postBlink() {
        if (blinkPosted || !live()) return;
        blinkPosted = true;
        postDelayed(startBlink, BLINK_GAP_MS);
    }

    private void stopFrames() {
        removeCallbacks(frame);
        removeCallbacks(startBlink);
        animating = false;
        blinkPosted = false;
        blinkStart = 0;
    }

    @Override
    public void onHudPowerChanged(int ms) {
        policy = ms;
        if (live()) {
            scheduleFrame();
            postBlink();
        } else {
            stopFrames();
        }
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        HudPower.add(getContext(), this);
        policy = HudPower.frameMs(getContext());
        ListenState.addListener(this);
        state = ListenState.state();
        level = ListenState.level();
        setAlpha(restAlpha(state));
        updateLabel();
        postBlink();
        scheduleFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        ListenState.removeListener(this);
        HudPower.remove(this);
        stopFrames();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE) {
            HudPower.recheck(getContext());
            policy = HudPower.frameMs(getContext());
            scheduleFrame();
            postBlink();
        } else {
            stopFrames();
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int def = (int) (60 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(def, w), resolveSize(def, h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        boolean still = policy <= HudKit.STILL;
        long now = still ? STILL_CLOCK_MS : SystemClock.uptimeMillis();
        float t = now / 1000f;
        FaceBehaviour b = FaceBehaviour.of(state);
        int ring = b.color | 0xFF000000;

        // state ring
        stroke.setColor(ring);
        stroke.setStrokeWidth(s * 0.07f);
        float rr = s * 0.455f;
        box.set(cx - rr, cy - rr, cx + rr, cy + rr);
        if (state == S.THINKING) {
            stroke.setAlpha(90);
            c.drawCircle(cx, cy, rr, stroke);
            stroke.setColor(ring);
            c.drawArc(box, (now % 1100L) * 360f / 1100f, 100f, false, stroke);
        } else if (state == S.LISTENING) {
            stroke.setAlpha(255);
            float grow = 1f + 0.06f * shown;
            c.drawCircle(cx, cy, rr * grow, stroke);
        } else {
            stroke.setAlpha(state == S.PAUSED || state == S.IDLE ? 150 : 255);
            c.drawCircle(cx, cy, rr, stroke);
        }
        stroke.setAlpha(255);

        float bob = state == S.IDLE || state == S.WAKE_WORD_STANDBY ? 0.012f * s * (float) Math.sin(t * 1.3f) : 0f;
        float hy = cy + 0.03f * s + bob;
        float hr = 0.34f * s;

        // ear-pods and antenna
        float pulse = state == S.LISTENING ? 1f + 0.5f * shown : 1f;
        fill.setColor(YELLOW);
        for (int side = -1; side <= 1; side += 2) {
            float px = cx + side * (hr + 0.015f * s);
            box.set(px - 0.045f * s * pulse, hy - 0.08f * s * pulse, px + 0.045f * s * pulse, hy + 0.08f * s * pulse);
            c.drawOval(box, fill);
        }
        stroke.setColor(INK);
        stroke.setStrokeWidth(s * 0.028f);
        c.drawLine(cx, hy - hr + 0.01f * s, cx, hy - hr - 0.04f * s, stroke);
        c.drawCircle(cx, hy - hr - 0.06f * s, 0.045f * s * pulse, fill);

        // head
        fill.setColor(HEAD);
        c.drawCircle(cx, hy, hr, fill);

        // cheeks
        fill.setColor(PINK);
        fill.setAlpha(170);
        c.drawCircle(cx - 0.21f * s, hy + 0.11f * s, 0.05f * s, fill);
        c.drawCircle(cx + 0.21f * s, hy + 0.11f * s, 0.05f * s, fill);
        fill.setAlpha(255);

        // eyes
        float open = 1f;
        if (state == S.PAUSED) {
            open = 0f;
        } else if (blinking()) {
            open = Math.abs((now - blinkStart) / (BLINK_MS / 2f) - 1f);
        }
        float er = 0.085f * s * (state == S.LISTENING ? 1.12f + 0.1f * shown : state == S.ERROR ? 1.15f : 1f);
        float ey = hy - 0.04f * s;
        for (int side = -1; side <= 1; side += 2) {
            float ex = cx + side * 0.13f * s;
            if (open < 0.12f) {
                stroke.setColor(INK);
                stroke.setStrokeWidth(s * 0.03f);
                box.set(ex - er * 0.8f, ey - er * 0.5f, ex + er * 0.8f, ey + er * 0.5f);
                c.drawArc(box, 20f, 140f, false, stroke);
            } else {
                fill.setColor(0xFFFFFFFF);
                box.set(ex - er, ey - er * 1.25f * open, ex + er, ey + er * 1.25f * open);
                c.drawOval(box, fill);
                fill.setColor(INK);
                float py = ey + (state == S.THINKING ? -0.03f * s : 0.005f * s);
                c.drawCircle(ex, py, er * 0.55f * (state == S.ERROR ? 0.8f : 1f), fill);
                fill.setColor(0xFFFFFFFF);
                c.drawCircle(ex + er * 0.2f, py - er * 0.22f, er * 0.17f, fill);
            }
        }

        // mouth
        float my = hy + 0.13f * s;
        if (state == S.ERROR) {
            fill.setColor(INK);
            c.drawCircle(cx, my + 0.03f * s, 0.05f * s, fill);
        } else if (state == S.SPEAKING) {
            float o = FaceBehaviour.mouthOpen(t);
            fill.setColor(INK);
            box.set(cx - 0.1f * s, my - 0.05f * s, cx + 0.1f * s, my - 0.05f * s + (0.05f + 0.16f * o) * s);
            c.drawArc(box, 0f, 180f, true, fill);
        } else {
            stroke.setColor(INK);
            stroke.setStrokeWidth(s * 0.03f);
            path.reset();
            path.moveTo(cx - 0.1f * s, my);
            path.quadTo(cx, my + 0.12f * s, cx + 0.1f * s, my);
            c.drawPath(path, stroke);
        }

        // sleepy z
        if (state == S.PAUSED) {
            fill.setColor(0xFFFFFFFF);
            fill.setTextSize(s * 0.2f);
            fill.setFakeBoldText(true);
            c.drawText("z", cx + 0.2f * s, cy - 0.28f * s, fill);
            fill.setFakeBoldText(false);
        }
    }
}
