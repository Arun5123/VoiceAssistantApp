package com.example.voiceassistant.features.hud;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.HudPower;
import com.example.voiceassistant.features.listenviz.ListenLabels;
import com.example.voiceassistant.features.listenviz.ListenState;
import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Mini HUD for the floating bubble: a glowing core and two rotating arc rings. Frames only while listening, thinking or speaking, at
 * the shared {@link HudPower} rate (still with the screen off, in battery saver or below 20% on battery; 15 fps on battery; 50 fps
 * charging). A still bubble draws one fixed frame per state change.
 */
public class HudBubbleView extends View implements ListenState.Listener, HudPower.Listener {
    /** The bubble's own wish while active (50 fps); {@link HudKit#paceMs} caps it by the power policy. */
    private static final int ACTIVE_MS = 20;
    /** Clock shown in a still frame, so the rings sit at a fixed, readable angle. */
    private static final long STILL_CLOCK_MS = 1200L;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private Shader core;
    private S state = S.IDLE;
    private float level;
    private float shown;
    private boolean animating;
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

    public HudBubbleView(Context c) {
        this(c, null);
    }

    public HudBubbleView(Context c, AttributeSet a) {
        super(c, a);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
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

    @Override
    public void onListenState(S s, float lvl) {
        boolean changed = s != state;
        state = s;
        level = lvl;
        if (changed) {
            updateLabel();
            setAlpha(s == S.LISTENING || s == S.THINKING || s == S.SPEAKING || s == S.ERROR ? 1f : 0.78f);
        }
        scheduleFrame();
        invalidate();
    }

    private void updateLabel() {
        setContentDescription(ListenLabels.label(state, wakeWord, tamil, ListenState.errorText()));
    }

    private boolean needsFrames() {
        return state == S.LISTENING || state == S.THINKING || state == S.SPEAKING;
    }

    private int pace() {
        return HudKit.paceMs(policy, needsFrames() ? ACTIVE_MS : HudKit.STILL);
    }

    private void scheduleFrame() {
        int ms = pace();
        if (animating || ms <= 0 || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimationDelayed(frame, ms);
    }

    private void stopFrames() {
        removeCallbacks(frame);
        animating = false;
    }

    @Override
    public void onHudPowerChanged(int ms) {
        policy = ms;
        if (pace() > 0) scheduleFrame();
        else stopFrames();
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
        setAlpha(needsFrames() ? 1f : 0.78f);
        updateLabel();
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
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        core = new RadialGradient(0f, 0f, 1f, new int[]{0xFFFFFFFF, 0xFFB8F6FF, HudGeometry.withAlpha(HudGeometry.CYAN, 220),
                HudGeometry.withAlpha(HudGeometry.PURPLE, 160), 0x00000000}, new float[]{0f, 0.25f, 0.55f, 0.85f, 1f}, Shader.TileMode.CLAMP);
        fill.setShader(core);
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        long now = pace() > 0 ? SystemClock.uptimeMillis() : STILL_CLOCK_MS;
        float boost = state == S.LISTENING ? 2.2f : state == S.THINKING ? 1.6f : state == S.SPEAKING ? 1.3f : 0.5f;
        boolean paused = state == S.PAUSED;
        int cyan = paused ? 0xFF7A8696 : state == S.ERROR ? 0xFFFF4D6A : HudGeometry.CYAN;
        int purple = paused ? 0xFF5A6270 : state == S.ERROR ? 0xFFFF4D6A : HudGeometry.PURPLE;
        stroke.setStyle(Paint.Style.FILL);
        stroke.setColor(0xE6050A16);
        c.drawCircle(cx, cy, s / 2f, stroke);
        stroke.setStyle(Paint.Style.STROKE);
        float ang = paused ? 0f : (now % 6000L) / 6000f * 360f * boost;
        stroke.setStrokeCap(Paint.Cap.BUTT);
        float r1 = s * 0.44f;
        stroke.setStrokeWidth(s * 0.06f);
        stroke.setColor(cyan);
        box.set(cx - r1, cy - r1, cx + r1, cy + r1);
        c.drawArc(box, ang - 90f, 110f, false, stroke);
        c.drawArc(box, ang + 120f - 90f, 70f, false, stroke);
        float r2 = s * 0.33f;
        stroke.setStrokeWidth(s * 0.045f);
        stroke.setColor(purple);
        box.set(cx - r2, cy - r2, cx + r2, cy + r2);
        c.drawArc(box, -ang * 1.4f - 90f, 120f, false, stroke);
        c.drawArc(box, -ang * 1.4f + 160f - 90f, 60f, false, stroke);
        float pulse = 1f + (state == S.LISTENING ? 0.25f * shown : state == S.SPEAKING ? 0.2f * HudParams.beatAt(now / 1000f) : 0f);
        float cr = s * 0.2f * pulse;
        c.save();
        c.translate(cx, cy);
        c.scale(cr, cr);
        fill.setAlpha(paused ? 120 : 255);
        c.drawCircle(0f, 0f, 1f, fill);
        c.restore();
    }
}
