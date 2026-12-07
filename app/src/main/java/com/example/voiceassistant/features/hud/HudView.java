package com.example.voiceassistant.features.hud;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.example.voiceassistant.features.listenviz.ListenLabels;
import com.example.voiceassistant.features.listenviz.ListenState;
import com.example.voiceassistant.features.listenviz.ListenState.S;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.HudPower;
import com.example.voiceassistant.features.particles.FrameBudget;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.Random;

/**
 * The technical HUD hero: glowing particle core, rotating dashed and segmented rings with ticks and glyph labels, a live waveform
 * through the centre, a monospace header with real values and the real stage line. Geometry is {@link HudGeometry}; the
 * animation clock is {@link HudAnim}. No allocation per frame: paints, paths, shaders and point arrays are built once.
 * Frames run only while attached and visible. The rate follows the shared {@link HudPower} policy ({@link HudKit#paceMs}): a still
 * picture (no frame loop at all) with the screen off, in battery saver, below 20% on battery, with the system animator scale at 0 or
 * with the mic paused; at most 15 fps on battery; the state's own 30 to 60 fps while charging.
 */
public class HudView extends View implements ListenState.Listener, HudPower.Listener {
    private static final int CORE_N = 360;
    private static final int HAZE_N = 240;
    private static final int GREY = 0xFF7A8696;
    private static final int RED = 0xFFFF4D6A;
    private static final int TEXT = 0xFF8FB4C4;

    private final HudAnim anim = new HudAnim();
    private final FrameBudget budget = new FrameBudget();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bloom = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vignette = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final RectF[] ringBox = new RectF[HudGeometry.ringCount()];
    private final Path wavePath = new Path();
    private final float[] coreUnit = new float[CORE_N * 3];
    private final float[] hazeUnit = new float[HAZE_N * 2];
    private final float[] front = new float[CORE_N * 2];
    private final float[] back = new float[CORE_N * 2];
    private final float[] hazePts = new float[HAZE_N * 2];
    private float[] minorTicks = new float[0];
    private float[] majorTicks = new float[0];
    private DashPathEffect dashLong;
    private DashPathEffect dashDots;
    private Shader bloomShader;
    private Shader orbShader;

    private S state = S.IDLE;
    private float rawLevel;
    private boolean animating;
    private int policy = HudKit.MS_BATTERY;
    private boolean tamil;
    private String wakeWord = "Hey Jarvis";
    private String version = "";
    private boolean online;
    private long onlineCheckedAt = -100000L;
    private long lastFrame;
    private View companion;
    private float cx;
    private float cy;
    private float radius;
    private float d;

    // cached text so nothing is built per frame
    private String[] headerLines = new String[]{"", "", ""};
    private S hState;
    private boolean hOnline;
    private long hLat = -2L;
    private boolean hVad;
    private S sState;
    private HudStage.Hint sHint;
    private boolean sTamil;
    private boolean statusDirty = true;
    private String statusA = "";
    private String statusB = "";
    private float statusXa;
    private float statusXb;

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            animating = false;
            long now = SystemClock.uptimeMillis();
            float dt = lastFrame == 0 ? 0.016f : (now - lastFrame) / 1000f;
            lastFrame = now;
            step(dt);
            invalidate();
            if (companion != null) companion.invalidate();
            scheduleFrame();
        }
    };

    public HudView(Context c) {
        this(c, null);
    }

    public HudView(Context c, AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < ringBox.length; i++) ringBox[i] = new RectF();
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        dots.setStyle(Paint.Style.STROKE);
        dots.setStrokeCap(Paint.Cap.ROUND);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextSize(10.5f * getResources().getDisplayMetrics().scaledDensity);
        bloom.setStyle(Paint.Style.FILL);
        orb.setStyle(Paint.Style.FILL);
        vignette.setStyle(Paint.Style.FILL);
        buildParticles();
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            version = "";
        }
        try {
            tamil = ConfigManager.isTamilReplies(c);
            java.util.List<String> ww = ConfigManager.getWakeWords(c);
            if (!ww.isEmpty()) wakeWord = ww.get(0);
        } catch (RuntimeException ignored) {
        }
        setClickable(true);
        setContentDescription(ListenLabels.label(S.IDLE, wakeWord, tamil));
    }

    public HudAnim anim() {
        return anim;
    }

    public S state() {
        return state;
    }

    /** A view redrawn together with this one (the mic button shares the animation clock). */
    public void setCompanion(View v) {
        companion = v;
    }

    public void setOnTalk(Runnable r) {
        setOnClickListener(v -> {
            if (r != null) r.run();
        });
    }

    private void buildParticles() {
        Random rnd = new Random(7);
        for (int i = 0; i < CORE_N; i++) {
            float r = HudGeometry.SHELL_MIN + (HudGeometry.SHELL_MAX - HudGeometry.SHELL_MIN) * rnd.nextFloat();
            double th = Math.acos(2 * rnd.nextDouble() - 1);
            double ph = 2 * Math.PI * rnd.nextDouble();
            coreUnit[i * 3] = (float) (r * Math.sin(th) * Math.cos(ph));
            coreUnit[i * 3 + 1] = (float) (r * Math.cos(th));
            coreUnit[i * 3 + 2] = (float) (r * Math.sin(th) * Math.sin(ph));
        }
        for (int i = 0; i < HAZE_N; i++) {
            float r = HudGeometry.HAZE_MIN + (HudGeometry.HAZE_MAX - HudGeometry.HAZE_MIN) * rnd.nextFloat() * rnd.nextFloat();
            double a = 2 * Math.PI * rnd.nextDouble();
            hazeUnit[i * 2] = (float) (r * Math.cos(a));
            hazeUnit[i * 2 + 1] = (float) (r * Math.sin(a));
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        if (width <= 0) width = (int) (320 * d);
        setMeasuredDimension(width, (int) (width * 1.04f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h * 0.48f;
        radius = Math.min(w * 0.40f, h * 0.38f);
        for (int i = 0; i < ringBox.length; i++) {
            float rr = radius * HudGeometry.ring(i).radius;
            ringBox[i].set(cx - rr, cy - rr, cx + rr, cy + rr);
        }
        dashLong = new DashPathEffect(new float[]{7f * d, 5f * d}, 0f);
        dashDots = new DashPathEffect(new float[]{0.5f, 5f * d}, 0f);
        bloomShader = new RadialGradient(0f, 0f, 1f, new int[]{0xFFFFFFFF, HudGeometry.withAlpha(HudGeometry.CYAN, 150),
                HudGeometry.withAlpha(HudGeometry.PURPLE, 50), 0x00000000}, new float[]{0f, 0.3f, 0.65f, 1f}, Shader.TileMode.CLAMP);
        orbShader = new RadialGradient(0f, 0f, 1f, new int[]{0xFFFFFFFF, 0xFFB8F6FF, HudGeometry.withAlpha(HudGeometry.CYAN, 230),
                HudGeometry.withAlpha(HudGeometry.PURPLE, 200), 0x00000000}, new float[]{0f, 0.25f, 0.55f, 0.85f, 1f}, Shader.TileMode.CLAMP);
        bloom.setShader(bloomShader);
        orb.setShader(orbShader);
        vignette.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.75f, new int[]{0x00000000, 0x00000000, 0xB0000000},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        // tick marks
        minorTicks = new float[HudGeometry.MINOR_TICKS * 4];
        for (int i = 0; i < HudGeometry.MINOR_TICKS; i++) {
            float deg = i * 360f / HudGeometry.MINOR_TICKS;
            minorTicks[i * 4] = HudGeometry.px(cx, radius * 0.93f, deg);
            minorTicks[i * 4 + 1] = HudGeometry.py(cy, radius * 0.93f, deg);
            minorTicks[i * 4 + 2] = HudGeometry.px(cx, radius * 0.955f, deg);
            minorTicks[i * 4 + 3] = HudGeometry.py(cy, radius * 0.955f, deg);
        }
        majorTicks = new float[HudGeometry.COMPASS.length * 4];
        for (int i = 0; i < HudGeometry.COMPASS.length; i++) {
            float deg = HudGeometry.COMPASS[i];
            majorTicks[i * 4] = HudGeometry.px(cx, radius * 0.80f, deg);
            majorTicks[i * 4 + 1] = HudGeometry.py(cy, radius * 0.80f, deg);
            majorTicks[i * 4 + 2] = HudGeometry.px(cx, radius * 0.97f, deg);
            majorTicks[i * 4 + 3] = HudGeometry.py(cy, radius * 0.97f, deg);
        }
        hLat = -2L;
        statusDirty = true;
    }

    // ------------------------------------------------------------------ state

    @Override
    public void onListenState(S s, float lvl) {
        boolean changed = s != state;
        state = s;
        rawLevel = lvl;
        if (changed) {
            setContentDescription(ListenLabels.label(state, wakeWord, tamil, ListenState.errorText()));
            if (!loopWanted()) {
                for (int i = 0; i < 4; i++) anim.update(0.1f, state, rawLevel);
            }
        }
        if (loopWanted()) scheduleFrame();
        else invalidate();
        if (companion != null && !loopWanted()) companion.invalidate();
    }

    /** Frame interval for the current state under the power policy; 0 = still. */
    private int pace() {
        return HudKit.paceMs(policy, HudParams.of(state).frameMs);
    }

    private boolean loopWanted() {
        return pace() > 0;
    }

    @Override
    public void onHudPowerChanged(int ms) {
        policy = ms;
        lastFrame = 0;
        if (loopWanted()) {
            scheduleFrame();
            return;
        }
        removeCallbacks(frame);
        animating = false;
        invalidate();
        if (companion != null) companion.invalidate();
    }

    private void step(float dt) {
        anim.update(dt, state, rawLevel);
    }

    private void scheduleFrame() {
        if (animating || !loopWanted() || !isShown() || !isAttachedToWindow()) return;
        animating = true;
        postOnAnimationDelayed(frame, pace());
    }

    private void checkOnline() {
        long now = SystemClock.uptimeMillis();
        if (now - onlineCheckedAt < 5000L) return;
        onlineCheckedAt = now;
        try {
            ConnectivityManager cm = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            online = nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (RuntimeException e) {
            online = false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        HudPower.add(getContext(), this);
        policy = HudPower.frameMs(getContext());
        ListenState.addListener(this);
        state = ListenState.state();
        rawLevel = ListenState.level();
        lastFrame = 0;
        for (int i = 0; i < 4; i++) anim.update(0.1f, state, rawLevel);
        scheduleFrame();
    }

    @Override
    protected void onDetachedFromWindow() {
        ListenState.removeListener(this);
        HudPower.remove(this);
        removeCallbacks(frame);
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE) {
            lastFrame = 0;
            HudPower.recheck(getContext());
            policy = HudPower.frameMs(getContext());
            scheduleFrame();
        } else {
            removeCallbacks(frame);
            animating = false;
        }
    }

    // ------------------------------------------------------------------ drawing

    private int tint(int color) {
        int c = HudGeometry.lerp(GREY, color, anim.sat);
        return anim.flash > 0f ? HudGeometry.lerp(c, RED, 0.75f * anim.flash) : c;
    }

    @Override
    protected void onDraw(Canvas c) {
        long t0 = System.nanoTime();
        float w = getWidth();
        float h = getHeight();
        float cr = 22f * d;
        // background and vignette
        box.set(0, 0, w, h);
        fill.setColor(HudGeometry.NAVY);
        c.drawRoundRect(box, cr, cr, fill);
        c.drawRoundRect(box, cr, cr, vignette);
        float frac = budget.fraction();
        drawHaze(c, frac);
        drawRings(c);
        drawTicks(c);
        drawCore(c, frac);
        drawWave(c, w);
        drawTexts(c, w, h);
        budget.record((System.nanoTime() - t0) / 1_000_000f);
    }

    private void drawHaze(Canvas c, float frac) {
        int n = (int) (HAZE_N * frac);
        float ang = (float) Math.toRadians(anim.phase * 3f);
        float cs = (float) Math.cos(ang);
        float sn = (float) Math.sin(ang);
        for (int i = 0; i < n; i++) {
            float x = hazeUnit[i * 2];
            float y = hazeUnit[i * 2 + 1];
            hazePts[i * 2] = cx + radius * (x * cs - y * sn);
            hazePts[i * 2 + 1] = cy + radius * (x * sn + y * cs);
        }
        dots.setStrokeWidth(1.3f * d);
        dots.setPathEffect(null);
        dots.setColor(HudGeometry.withAlpha(tint(HudGeometry.CYAN), 150));
        c.drawPoints(hazePts, 0, n * 2, dots);
    }

    private void drawRings(Canvas c) {
        for (int i = 0; i < HudGeometry.ringCount(); i++) {
            HudGeometry.Ring r = HudGeometry.ring(i);
            float a = HudGeometry.angle(r, anim.phase);
            c.save();
            c.rotate(a, cx, cy);
            stroke.setStrokeWidth(r.widthDp * d);
            if (r.kind == HudGeometry.DASH) {
                stroke.setStrokeCap(Paint.Cap.BUTT);
                stroke.setPathEffect(dashLong);
                stroke.setColor(HudGeometry.withAlpha(tint(HudGeometry.WHITE), 215));
                c.drawCircle(cx, cy, radius * r.radius, stroke);
                stroke.setPathEffect(null);
            } else if (r.kind == HudGeometry.DOT) {
                dots.setPathEffect(dashDots);
                dots.setStrokeWidth(r.widthDp * d);
                dots.setColor(HudGeometry.withAlpha(tint(HudGeometry.CYAN), 200));
                c.drawCircle(cx, cy, radius * r.radius, dots);
                dots.setPathEffect(null);
            } else {
                int col = tint(r.kind == HudGeometry.ARC_CYAN ? HudGeometry.CYAN : HudGeometry.PURPLE);
                stroke.setStrokeCap(Paint.Cap.BUTT);
                for (int k = 0; k < r.arcs.length; k += 2) {
                    stroke.setStrokeWidth(r.widthDp * d * 2.6f);
                    stroke.setColor(HudGeometry.withAlpha(col, 40));
                    c.drawArc(ringBox[i], r.arcs[k] - 90f, r.arcs[k + 1], false, stroke);
                    stroke.setStrokeWidth(r.widthDp * d);
                    stroke.setColor(col);
                    c.drawArc(ringBox[i], r.arcs[k] - 90f, r.arcs[k + 1], false, stroke);
                }
            }
            c.restore();
        }
        if (anim.params.scan) {
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(3f * d);
            stroke.setColor(HudGeometry.withAlpha(HudGeometry.WHITE, 235));
            c.drawArc(ringBox[1], anim.scanDeg - 90f, 38f, false, stroke);
            c.drawArc(ringBox[2], -anim.scanDeg * 0.8f - 90f, 28f, false, stroke);
            stroke.setStrokeCap(Paint.Cap.BUTT);
        }
    }

    private void drawTicks(Canvas c) {
        stroke.setPathEffect(null);
        stroke.setStrokeCap(Paint.Cap.BUTT);
        stroke.setStrokeWidth(1f * d);
        stroke.setColor(HudGeometry.withAlpha(tint(HudGeometry.CYAN), 110));
        c.drawLines(minorTicks, stroke);
        stroke.setStrokeWidth(2f * d);
        stroke.setColor(HudGeometry.withAlpha(tint(HudGeometry.WHITE), 235));
        c.drawLines(majorTicks, stroke);
        // glyph labels ride the dotted ring
        text.setTextSize(9f * d);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(HudGeometry.withAlpha(tint(HudGeometry.CYAN), 230));
        float ring3 = HudGeometry.angle(HudGeometry.ring(3), anim.phase);
        float off = -(text.ascent() + text.descent()) / 2f;
        for (int i = 0; i < HudGeometry.GLYPHS.length; i++) {
            float deg = 45f + i * 90f + ring3;
            c.drawText(HudGeometry.GLYPHS[i], HudGeometry.px(cx, radius * HudGeometry.GLYPH_RADIUS, deg),
                    HudGeometry.py(cy, radius * HudGeometry.GLYPH_RADIUS, deg) + off, text);
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawCore(Canvas c, float frac) {
        float pulse = 1f + 0.10f * anim.level + 0.06f * anim.beat;
        float glow = anim.glow;
        // bloom
        c.save();
        c.translate(cx, cy);
        float bs = radius * HudGeometry.CORE * (2.8f + 0.9f * glow) * pulse;
        c.scale(bs, bs);
        bloom.setAlpha((int) (255 * Math.min(1f, glow) * (0.35f + 0.65f * anim.sat)));
        c.drawCircle(0f, 0f, 1f, bloom);
        c.restore();
        // particle shell, spinning about the vertical axis
        float a = (float) Math.toRadians(anim.spinDeg);
        float cs = (float) Math.cos(a);
        float sn = (float) Math.sin(a);
        int n = (int) (CORE_N * frac);
        int nf = 0;
        int nb = 0;
        float sc = radius * pulse;
        for (int i = 0; i < n; i++) {
            float x = coreUnit[i * 3];
            float y = coreUnit[i * 3 + 1];
            float z = coreUnit[i * 3 + 2];
            float xr = x * cs + z * sn;
            float zr = -x * sn + z * cs;
            if (zr >= 0) {
                front[nf++] = cx + xr * sc;
                front[nf++] = cy + y * sc;
            } else {
                back[nb++] = cx + xr * sc;
                back[nb++] = cy + y * sc;
            }
        }
        dots.setPathEffect(null);
        dots.setStrokeWidth(1.6f * d);
        dots.setColor(HudGeometry.withAlpha(tint(HudGeometry.PURPLE), 120));
        c.drawPoints(back, 0, nb, dots);
        dots.setStrokeWidth(1.9f * d);
        dots.setColor(HudGeometry.withAlpha(tint(HudGeometry.WHITE), 235));
        c.drawPoints(front, 0, nf, dots);
        // the orb
        c.save();
        c.translate(cx, cy);
        float os = radius * HudGeometry.CORE * (0.85f + 0.3f * glow) * pulse;
        c.scale(os, os);
        orb.setAlpha((int) (255 * (0.55f + 0.45f * Math.min(1f, glow))));
        c.drawCircle(0f, 0f, 1f, orb);
        c.restore();
    }

    private void drawWave(Canvas c, float w) {
        WaveBuffer wb = anim.wave;
        int n = wb.size();
        float left = 6f * d;
        float span = w - 12f * d;
        float amp = radius * 0.55f;
        wavePath.reset();
        for (int i = 0; i < n; i++) {
            float x = left + span * i / (n - 1);
            float y = cy - wb.height(i, anim.time, anim.params.shimmer) * amp;
            if (i == 0) wavePath.moveTo(x, y);
            else wavePath.lineTo(x, y);
        }
        stroke.setPathEffect(null);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setStrokeWidth(6f * d);
        stroke.setColor(HudGeometry.withAlpha(tint(HudGeometry.CYAN), 55));
        c.drawPath(wavePath, stroke);
        stroke.setStrokeWidth(1.6f * d);
        stroke.setColor(HudGeometry.withAlpha(tint(0xFFBFF8FF), 255));
        c.drawPath(wavePath, stroke);
        stroke.setStrokeCap(Paint.Cap.BUTT);
    }

    private void drawTexts(Canvas c, float w, float h) {
        checkOnline();
        long lat = HudLatency.GLOBAL.lastMs();
        float level = state == S.LISTENING ? rawLevel : 0f;
        boolean vad = HudStage.vadActive(state, level);
        if (state != hState || online != hOnline || lat != hLat || vad != hVad) {
            hState = state;
            hOnline = online;
            hLat = lat;
            hVad = vad;
            String[] parts = HudStage.header(version, online, lat, state, level).split("\n");
            for (int i = 0; i < 3 && i < parts.length; i++) headerLines[i] = parts[i];
        }
        text.setTextSize(10.5f * d);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(HudGeometry.withAlpha(tint(TEXT), 230));
        float y = 20f * d;
        for (int i = 0; i < 3; i++) {
            c.drawText(headerLines[i], 14f * d + i * 3f * d, y, text);
            y += 14f * d;
        }
        // status line
        HudStage.Hint hint = HudStage.currentHint();
        text.setTextSize(11.5f * d);
        if (state != sState || hint != sHint || tamil != sTamil || statusDirty) {
            sState = state;
            sHint = hint;
            sTamil = tamil;
            statusDirty = false;
            String[] s = HudStage.lines(state, hint, wakeWord, tamil);
            statusA = s[0];
            statusB = " | " + s[1];
            text.setFakeBoldText(true);
            float wa = text.measureText(statusA);
            text.setFakeBoldText(false);
            float wb = text.measureText(statusB);
            float total = wa + wb;
            float x0 = Math.max(8f * d, (getWidth() - total) / 2f);
            statusXa = x0;
            statusXb = x0 + wa;
        }
        float sy = h - 14f * d;
        text.setFakeBoldText(true);
        text.setColor(HudGeometry.withAlpha(tint(HudGeometry.WHITE), 255));
        c.drawText(statusA, statusXa, sy, text);
        text.setFakeBoldText(false);
        text.setColor(HudGeometry.withAlpha(tint(TEXT), 220));
        c.drawText(statusB, statusXb, sy, text);
    }
}
