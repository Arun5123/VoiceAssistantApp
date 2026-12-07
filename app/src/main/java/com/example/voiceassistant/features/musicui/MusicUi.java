package com.example.voiceassistant.features.musicui;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.example.voiceassistant.features.hudkit.HudFrame;
import com.example.voiceassistant.features.hudkit.HudKit;

/** Small view builders shared by the music player screen (all views are made in code, in the HUD look). */
final class MusicUi {
    private MusicUi() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static HudFrame frame(Context c, HudFrame.Shape shape, int accent, HudFrame.Style style) {
        return new HudFrame(shape, accent, style, c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** A pill button; {@code lit} fills it with the accent. */
    static TextView button(Context c, String label, boolean lit) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(15);
        t.setAllCaps(false);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinHeight(dp(c, 44));
        t.setMinimumHeight(dp(c, 44));
        t.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
        setLit(t, lit);
        return t;
    }

    static void setLit(TextView t, boolean lit) {
        Context c = t.getContext();
        Drawable d = t.getBackground();
        HudFrame f = d instanceof HudFrame ? (HudFrame) d : frame(c, HudFrame.Shape.PILL, HudKit.CYAN, HudFrame.Style.OUTLINE);
        f.set(HudKit.CYAN, lit ? HudFrame.Style.SOLID : HudFrame.Style.OUTLINE);
        t.setBackground(f);
        t.setTextColor(lit ? HudKit.onAccent(HudKit.CYAN) : HudKit.TEXT);
    }

    static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    static LinearLayout column(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.VERTICAL);
        return r;
    }

    static SeekBar seek(Context c, int max) {
        SeekBar s = new SeekBar(c);
        s.setMax(max);
        try {
            s.getProgressDrawable().setTint(HudKit.CYAN);
            s.getThumb().setTint(HudKit.CYAN);
        } catch (RuntimeException ignored) {
            // tint is only decoration
        }
        return s;
    }

    /** Keeps a full-screen root clear of the status bar, cutout and navigation bar. */
    static void insets(View root) {
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l;
            int t;
            int r;
            int b;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = i.left;
                t = i.top;
                r = i.right;
                b = i.bottom;
            } else {
                l = in.getSystemWindowInsetLeft();
                t = in.getSystemWindowInsetTop();
                r = in.getSystemWindowInsetRight();
                b = in.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return in;
        });
    }
}
