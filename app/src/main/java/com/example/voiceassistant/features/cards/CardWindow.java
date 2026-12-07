package com.example.voiceassistant.features.cards;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The pop-up itself: a TYPE_APPLICATION_OVERLAY window anchored at the bottom, at most 75 percent of the
 * screen high, with a close button, tap-outside, swipe-down and screen-off dismissal. Programmatic views only.
 * All state is touched on the main thread.
 */
final class CardWindow {
    private static final long MAX_OPEN_MS = 10 * 60_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static Card last;
    private static volatile long lastAt;
    private static View current;
    private static WindowManager windowManager;
    private static BroadcastReceiver screenOff;
    private static Context appContext;
    /** True while the last card went out as a notification (no overlay possible), so later updates refresh it. */
    private static boolean noticeActive;
    private static final Runnable CLOSE = CardWindow::closeNow;

    private CardWindow() {}

    static long lastShownAt() {
        return lastAt;
    }

    static boolean isShowing() {
        return current != null;
    }

    static void display(Context app, Card card) {
        MAIN.post(() -> {
            try {
                displayNow(app, card, false);
            } catch (RuntimeException e) {
                closeNow();
                noticeActive = true;
                CardNotice.post(app, card, false);
            }
        });
    }

    /**
     * Replaces the content of the open pop-up (a card filling section by section). Never opens one: a pop-up the
     * user closed stays closed. When the card went out as a notification, the notification is refreshed quietly.
     */
    static void update(Context app, Card card) {
        MAIN.post(() -> {
            try {
                last = card;
                if (current instanceof Root) {
                    ((Root) current).fill(card);
                } else if (noticeActive) {
                    CardNotice.post(app, card, isLocked(app));
                }
            } catch (RuntimeException e) {
                closeNow();
            }
        });
    }

    private static void displayNow(Context app, Card card, boolean force) {
        last = card;
        lastAt = System.currentTimeMillis();
        noticeActive = false;
        if (!force && !CardPrefs.enabled(app)) return;
        boolean locked = isLocked(app);
        if (locked) {
            closeNow();
            noticeActive = true;
            CardNotice.post(app, card, true);
            return;
        }
        if (!Settings.canDrawOverlays(app)) {
            noticeActive = true;
            CardNotice.post(app, card, false);
            return;
        }
        if (current instanceof Root) {
            ((Root) current).fill(card);
            MAIN.removeCallbacks(CLOSE);
            scheduleClose(card);
            return;
        }
        appContext = app;
        windowManager = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        Root root = new Root(app);
        root.fill(card);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM;
        p.setTitle("Jarvis card");
        windowManager.addView(root, p);
        current = root;
        registerScreenOff(app);
        scheduleClose(card);
    }

    private static void scheduleClose(Card card) {
        long ms = card.autoCloseSeconds > 0 ? card.autoCloseSeconds * 1000L : MAX_OPEN_MS;
        MAIN.postDelayed(CLOSE, ms);
    }

    static boolean dismiss() {
        boolean was = current != null;
        MAIN.post(CardWindow::closeNow);
        return was;
    }

    static boolean again(Context app) {
        Card c = last;
        if (c == null) return false;
        MAIN.post(() -> {
            try {
                displayNow(app, c, true);
            } catch (RuntimeException e) {
                closeNow();
            }
        });
        return true;
    }

    private static void closeNow() {
        MAIN.removeCallbacks(CLOSE);
        View v = current;
        current = null;
        if (v != null && windowManager != null) {
            try {
                windowManager.removeView(v);
            } catch (RuntimeException ignored) {
            }
        }
        if (screenOff != null && appContext != null) {
            try {
                appContext.unregisterReceiver(screenOff);
            } catch (RuntimeException ignored) {
            }
            screenOff = null;
        }
    }

    private static void registerScreenOff(Context app) {
        screenOff = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                closeNow();
            }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        try {
            // Both are system broadcasts; not exported, so no other app can close the card.
            androidx.core.content.ContextCompat.registerReceiver(app, screenOff, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (RuntimeException e) {
            screenOff = null;
        }
    }

    static boolean isLocked(Context c) {
        try {
            KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            boolean locked = km != null && km.isKeyguardLocked();
            boolean off = pm != null && !pm.isInteractive();
            return locked || off;
        } catch (RuntimeException e) {
            return true; // when unsure, treat as locked: never leak
        }
    }

    // ------------------------------------------------------------------ the view

    private static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /** Bottom sheet: header with close button, scrolling body, height capped at 75 percent of the screen. */
    private static final class Root extends FrameLayout {
        private final Context ctx;
        private final boolean dark;
        private final int bg, fg, muted, accent, divider;
        private final LinearLayout body;
        private final TextView title, subtitle, close;
        private final ScrollView scroll;
        private final LinearLayout sheet;
        private float downY;

        Root(Context c) {
            super(c);
            ctx = c;
            dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            bg = dark ? 0xFF1F2430 : 0xFFFFFFFF;
            fg = dark ? 0xFFF2F4F8 : 0xFF14181F;
            muted = dark ? 0xFFA9B1C1 : 0xFF566070;
            accent = dark ? 0xFF8FB8FF : 0xFF1D5FD1;
            divider = dark ? 0xFF343B4C : 0xFFE2E6EC;
            setPadding(dp(c, 8), 0, dp(c, 8), dp(c, 12));

            sheet = new LinearLayout(c);
            sheet.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(bg);
            shape.setCornerRadius(dp(c, 20));
            shape.setStroke(dp(c, 1), divider);
            sheet.setBackground(shape);
            sheet.setElevation(dp(c, 8));

            LinearLayout header = new LinearLayout(c);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(c, 18), dp(c, 10), dp(c, 6), dp(c, 4));
            LinearLayout titles = new LinearLayout(c);
            titles.setOrientation(LinearLayout.VERTICAL);
            title = new TextView(c);
            title.setTextColor(fg);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            subtitle = new TextView(c);
            subtitle.setTextColor(muted);
            subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            titles.addView(title);
            titles.addView(subtitle);
            header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            close = new TextView(c);
            close.setText("✕");
            close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
            close.setTextColor(fg);
            close.setGravity(Gravity.CENTER);
            close.setMinWidth(dp(c, 56));
            close.setMinHeight(dp(c, 56));
            close.setContentDescription("Close");
            close.setOnClickListener(v -> closeNow());
            header.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            sheet.addView(header);

            scroll = new ScrollView(c);
            body = new LinearLayout(c);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(c, 18), dp(c, 4), dp(c, 18), dp(c, 14));
            scroll.addView(body);
            sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            addView(sheet, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // swipe down on the header closes
            header.setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downY = e.getRawY();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE || e.getAction() == MotionEvent.ACTION_UP) {
                    if (e.getRawY() - downY > dp(ctx, 60)) {
                        closeNow();
                        return true;
                    }
                }
                return e.getAction() != MotionEvent.ACTION_UP && v.onTouchEvent(e);
            });
        }

        void fill(Card card) {
            title.setText(card.title);
            subtitle.setText(card.subtitle);
            subtitle.setVisibility(card.subtitle.isEmpty() ? GONE : VISIBLE);
            close.setContentDescription(card.tamil ? "மூடு" : "Close");
            body.removeAllViews();
            for (Card.Item i : card.items) {
                switch (i.kind) {
                    case SECTION: {
                        TextView h = new TextView(ctx);
                        h.setText(i.a);
                        h.setTextColor(accent);
                        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                        h.setTypeface(Typeface.DEFAULT_BOLD);
                        h.setPadding(0, dp(ctx, 14), 0, dp(ctx, 4));
                        body.addView(h);
                        View line = new View(ctx);
                        line.setBackgroundColor(divider);
                        body.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)));
                        break;
                    }
                    case ROW: {
                        LinearLayout r = new LinearLayout(ctx);
                        r.setOrientation(LinearLayout.HORIZONTAL);
                        r.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));
                        TextView l = new TextView(ctx);
                        l.setText(i.a);
                        l.setTextColor(muted);
                        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                        TextView v = new TextView(ctx);
                        v.setText(i.b);
                        v.setTextColor(fg);
                        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                        v.setGravity(Gravity.END);
                        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f));
                        r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f));
                        body.addView(r);
                        break;
                    }
                    default: {
                        TextView n = new TextView(ctx);
                        n.setText(i.a);
                        n.setTextColor(fg);
                        n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
                        n.setLineSpacing(0, 1.15f);
                        n.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));
                        body.addView(n);
                    }
                }
            }
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int screen = ctx.getResources().getDisplayMetrics().heightPixels;
            int cap = (int) (screen * 0.75f);
            int mode = MeasureSpec.getMode(heightSpec);
            int h = mode == MeasureSpec.UNSPECIFIED ? cap : Math.min(cap, MeasureSpec.getSize(heightSpec));
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            // WATCH_OUTSIDE_TOUCH: a tap outside the sheet closes it
            if (e.getAction() == MotionEvent.ACTION_OUTSIDE) closeNow();
            return super.onTouchEvent(e);
        }

        @Override
        public boolean dispatchKeyEvent(android.view.KeyEvent e) {
            if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == android.view.KeyEvent.ACTION_UP) closeNow();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
    }
}
