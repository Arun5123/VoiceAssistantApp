package com.example.voiceassistant.features.dialer;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.hudkit.HudFrame;
import com.example.voiceassistant.features.hudkit.HudGlyph;
import com.example.voiceassistant.features.hudkit.HudKit;

/** Small view helpers for the phone screens (all built in code, so labels follow the Tamil / English setting). */
final class DialerUi {
    private DialerUi() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int color(Context c, int res) {
        return c.getResources().getColor(res, null);
    }

    /** A HUD pill button with centred text ({@code round}: a circle when the view is square). {@code bgColor} picks the look:
     *  the plain key colour gives a glowing outline, any other colour (call green, end red, chosen cyan) a solid glowing fill. */
    static TextView button(Context c, String text, int bgColor, int sizeDp, boolean round) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(round ? 15 : 17);
        t.setGravity(Gravity.CENTER);
        t.setAllCaps(false);
        t.setClickable(true);
        t.setFocusable(true);
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
        recolor(c, t, bgColor, round);
        if (round) t.setMinWidth(dp(c, sizeDp));
        t.setMinHeight(dp(c, sizeDp));
        t.setMinimumHeight(dp(c, sizeDp));
        return t;
    }

    static void recolor(Context c, TextView t, int bgColor, boolean round) {
        boolean plain = bgColor == color(c, R.color.dialer_key);
        HudFrame.Style style = plain ? HudFrame.Style.OUTLINE : HudFrame.Style.SOLID;
        int accent = plain ? HudKit.CYAN : bgColor;
        if (t.getBackground() instanceof HudFrame) {
            ((HudFrame) t.getBackground()).set(accent, style);
        } else {
            t.setBackground(new HudFrame(HudFrame.Shape.PILL, accent, style, c.getResources().getDisplayMetrics().density));
        }
        t.setTextColor(plain ? color(c, R.color.dialer_text) : HudKit.onAccent(bgColor));
    }

    /** A card with HUD corner brackets. */
    static HudFrame panel(Context c, int accent) {
        return new HudFrame(HudFrame.Shape.PANEL, accent, HudFrame.Style.OUTLINE, c.getResources().getDisplayMetrics().density);
    }

    /** A round icon button with its label underneath (the in-call controls). */
    static TextView glyphButton(Context c, HudGlyph.Kind kind, String label) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(color(c, R.color.dialer_text_dim));
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setFocusable(true);
        t.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), dp(c, 6));
        HudGlyph g = new HudGlyph(kind, HudKit.CYAN, 62, true, c.getResources().getDisplayMetrics().density);
        t.setCompoundDrawablesWithIntrinsicBounds(null, g, null, null);
        t.setCompoundDrawablePadding(dp(c, 6));
        return t;
    }

    static HudGlyph glyphOf(TextView t) {
        android.graphics.drawable.Drawable d = t.getCompoundDrawables()[1];
        return d instanceof HudGlyph ? (HudGlyph) d : null;
    }

    private static final String[] LETTERS = {"+", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"};

    /** A keypad key: the digit large, its letters small and dim underneath. */
    static CharSequence keyLabel(String digit) {
        String sub = "";
        if (digit.length() == 1 && Character.isDigit(digit.charAt(0))) sub = LETTERS[digit.charAt(0) - '0'];
        if (sub.isEmpty()) return digit;
        android.text.SpannableString s = new android.text.SpannableString(digit + "\n" + sub);
        int from = digit.length() + 1;
        s.setSpan(new android.text.style.RelativeSizeSpan(0.38f), from, s.length(), 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(HudKit.TEXT_DIM), from, s.length(), 0);
        return s;
    }

    static LinearLayout.LayoutParams weight(Context c, int marginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMargins(dp(c, marginDp), dp(c, marginDp), dp(c, marginDp), dp(c, marginDp));
        return p;
    }

    static TextView text(Context c, String s, int sp, int colorRes, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color(c, colorRes));
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    static void circle(View v) {
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
    }

    /** Keeps the content clear of the status bar, the navigation bar and the camera cut-out (the app targets 35, so it draws edge to edge). */
    @SuppressWarnings("deprecation")
    static void insets(View root) {
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l;
            int t;
            int r;
            int b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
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

    static int initialColor(String seed) {
        int h = seed == null ? 0 : Math.abs(seed.hashCode());
        float[] hsv = {h % 360, 0.45f, 0.62f};
        return Color.HSVToColor(hsv);
    }

    static String initial(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty() || !Character.isLetter(n.codePointAt(0))) return "#";
        return new String(Character.toChars(Character.toUpperCase(n.codePointAt(0))));
    }
}
