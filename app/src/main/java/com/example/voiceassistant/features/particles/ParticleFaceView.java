package com.example.voiceassistant.features.particles;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.listenviz.ListenLabels;
import com.example.voiceassistant.features.listenviz.ListenState;
import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Small dots forming a cute round robot buddy, driven by {@link ListenState}. Animates only while attached,
 * visible and the screen is on; allocates nothing per frame; drops dots when frames are slow; static when the
 * system animator scale is 0. Tap = {@link #setOnTalk}. Set a label TextView with {@link #setLabelView}.
 */
public class ParticleFaceView extends View implements ListenState.Listener {
    private static final int DOTS = 1600;
    private static final long MIN_FRAME_MS = 16L;

    private static MascotModel sharedModel;

    private final FaceSim sim;
    private final FrameBudget budget = new FrameBudget();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] sizes = {1.3f, 1.8f, 2.6f, 2.5f, 2.6f, 2.8f};
    private final int[] alphas = {110, 170, 240, 190, 245, 255};
    private static final int YELLOW = 0xFFE082;
    private static final int PINK = 0xFF9EB5;
    private static final int WHITE = 0xFFFFFF;
    private S state = S.IDLE;
    private float level;
    private float t;
    private long lastNanos;
    private boolean animating;
    private int settle;
    private boolean screenOn = true;
    private boolean reduced;
    private boolean tamil;
    private String wakeWord = "Hey Jarvis";
    private android.widget.TextView labelView;
    private OnTalk onTalk;
    private float density = 1f;

    /** Tap action, same as the mic button. */
    public interface OnTalk {
        void talk();
    }

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            animating = false;
            long t0 = SystemClock.elapsedRealtimeNanos();
            float dt = lastNanos == 0 ? 0.016f : (t0 - lastNanos) / 1e9f;
            lastNanos = t0;
            t += dt;
            sim.step(dt, t, state, level, budget.fraction());
            invalidate();
            // the draw itself happens after this; the update time is a good enough proxy on a slow phone
            budget.record((SystemClock.elapsedRealtimeNanos() - t0) / 1e6f + Math.max(0f, dt * 1000f - 17f) * 0.5f);
            if (FaceBehaviour.of(state).animated() || settle-- > 0) scheduleFrame();
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            screenOn = !Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            lastNanos = 0;
            if (screenOn) scheduleFrame();
        }
    };

    public ParticleFaceView(Context c) {
        this(c, null);
    }

    public ParticleFaceView(Context c, AttributeSet a) {
        super(c, a);
        synchronized (ParticleFaceView.class) {
            if (sharedModel == null) sharedModel = MascotModel.build(DOTS);
            sim = new FaceSim(sharedModel);
        }
        density = getResources().getDisplayMetrics().density;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        setContentDescription(ListenLabels.label(S.IDLE, wakeWord, false));
        setClickable(true);
        super.setOnClickListener(v -> {
            OnTalk o = onTalk;
            if (o != null) o.talk();
        });
    }

    public void setOnTalk(OnTalk o) {
        onTalk = o;
    }

    public void setLabelView(android.widget.TextView tv) {
        labelView = tv;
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
        if (changed) {
            updateLabel();
            settle = 120;
        }
        if (reduced) {
            invalidate();
            return;
        }
        scheduleFrame();
    }

    private void updateLabel() {
        String text = ListenLabels.label(state, wakeWord, tamil, ListenState.errorText());
        setContentDescription(text);
        if (labelView != null) {
            labelView.setText(text);
            labelView.setTextColor(FaceBehaviour.of(state).color);
        }
    }

    private void scheduleFrame() {
        if (animating || reduced || !screenOn || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimationDelayed(frame, FaceBehaviour.of(state).frameDelayMs);
    }

    private boolean systemReduced() {
        try {
            float s = Settings.Global.getFloat(getContext().getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            return s == 0f;
        } catch (RuntimeException e) {
            return false;
        }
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
        reduced = systemReduced();
        ListenState.addListener(this);
        state = ListenState.state();
        level = ListenState.level();
        lastNanos = 0;
        settle = 120;
        updateLabel();
        sim.snap();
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
        if (visibility == VISIBLE) {
            reduced = systemReduced();
            lastNanos = 0;
            scheduleFrame();
        } else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            lastNanos = 0;
            scheduleFrame();
        } else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int defW = (int) (220 * density);
        int width = resolveSize(defW, w);
        setMeasuredDimension(width, resolveSize(width, h));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float unit = Math.min(w, h) / 2.25f;
        sim.layout(w / 2f, h / 2f + 0.09f * unit, unit);
    }

    @Override
    protected void onDraw(Canvas c) {
        FaceBehaviour b = FaceBehaviour.of(state);
        int key = b.color & 0x00FFFFFF;
        float frac = reduced ? 1f : budget.fraction();
        float cheekGlow = 0.85f + 0.15f * (float) Math.sin(t * 2.2f);
        for (int k = 0; k < MascotModel.BUCKETS; k++) {
            int len = FaceSim.activeCount(sim.model.bucketLen[k], frac);
            if (len <= 0) continue;
            int rgb;
            float extra = 1f;
            switch (k) {
                case MascotModel.B_YELLOW: rgb = YELLOW; break;
                case MascotModel.B_PINK: rgb = PINK; extra = cheekGlow; break;
                case MascotModel.B_WHITE: rgb = WHITE; break;
                default: rgb = key;
            }
            paint.setColor(rgb | ((int) (alphas[k] * b.alpha * extra) << 24));
            paint.setStrokeWidth(sizes[k] * density * (frac < 0.7f ? 1.25f : 1f));
            c.drawPoints(sim.pos, sim.model.bucketStart[k] * 2, len * 2, paint);
        }
        if (sim.extraKind != 0) {
            paint.setStrokeWidth(2.6f * density);
            for (int g = 0; g < FaceSim.EXTRA_GROUPS; g++) {
                paint.setColor((sim.extraKind == 1 ? YELLOW : key) | ((int) (230 * b.alpha * sim.extraAlpha(g)) << 24));
                c.drawPoints(sim.extra, g * FaceSim.PER_GROUP * 2, FaceSim.PER_GROUP * 2, paint);
            }
        }
    }
}
