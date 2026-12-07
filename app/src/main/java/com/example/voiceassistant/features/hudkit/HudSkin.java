package com.example.voiceassistant.features.hudkit;

import android.app.Activity;
import android.app.Application;
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.example.voiceassistant.R;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The HUD skin: gives every Jarvis screen the HUD look as it opens, without each screen knowing. A screen keeps its own layout and
 * logic; the skin swaps the window background for the HUD backdrop, buttons for glowing pills, cards for bracketed panels, text for
 * HUD colours (meaning kept: red stays red), and tints switches, ticks and progress bars cyan. Views added later (lists filling in,
 * a status changing colour) are skinned on the next layout pass. Screens that draw their own HUD are left alone.
 * Every step is in a try/catch: if skinning fails, the screen simply keeps its old look.
 */
public final class HudSkin {
    private static final String TAG = "HudSkin";

    /** Screens with their own hand-made HUD look, or see-through screens that must stay see-through. */
    private static final Set<String> OWN_LOOK = new HashSet<>(Arrays.asList(
            "com.example.voiceassistant.activities.MainActivity",
            "com.example.voiceassistant.activities.AssistActivity",
            "com.example.voiceassistant.features.dialer.DialerActivity",
            "com.example.voiceassistant.features.dialer.InCallActivity",
            "com.example.voiceassistant.features.dialer.DialerRoleActivity",
            "com.example.voiceassistant.features.lockscreen.UnlockActivity",
            "com.example.voiceassistant.features.docscan.DocScanActivity",
            "com.example.voiceassistant.features.musicui.MusicPlayerActivity"));

    private static final WeakHashMap<Activity, Boolean> DONE = new WeakHashMap<>();

    private HudSkin() {}

    public static void install(Application app) {
        try {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity a, Bundle b) {}

                @Override
                public void onActivityStarted(Activity a) {
                    attach(a);
                }

                @Override
                public void onActivityResumed(Activity a) {}

                @Override
                public void onActivityPaused(Activity a) {}

                @Override
                public void onActivityStopped(Activity a) {}

                @Override
                public void onActivitySaveInstanceState(Activity a, Bundle b) {}

                @Override
                public void onActivityDestroyed(Activity a) {
                    DONE.remove(a);
                }
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "install: " + e.getClass().getSimpleName());
        }
    }

    static boolean wants(String activityClass) {
        return activityClass != null && activityClass.startsWith("com.example.voiceassistant.") && !OWN_LOOK.contains(activityClass);
    }

    private static void attach(Activity a) {
        try {
            if (DONE.containsKey(a) || !wants(a.getClass().getName())) return;
            DONE.put(a, Boolean.TRUE);
            Window w = a.getWindow();
            float d = a.getResources().getDisplayMetrics().density;
            boolean floating = w.isFloating();
            if (floating) {
                w.setBackgroundDrawable(new HudFrame(HudFrame.Shape.PANEL, HudKit.CYAN, HudFrame.Style.OUTLINE, d));
            } else {
                w.setBackgroundDrawable(new HudBackdrop(d));
                w.setStatusBarColor(HudKit.BG_TOP);
                w.setNavigationBarColor(HudKit.BG_BOTTOM);
                View decor = w.getDecorView();
                int flags = decor.getSystemUiVisibility();
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                decor.setSystemUiVisibility(flags);
            }
            final ViewGroup content = w.getDecorView().findViewById(android.R.id.content);
            if (content == null) return;
            final Skinner s = new Skinner(d);
            s.walk(content, 0);
            content.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    s.walk(content, 0);
                }
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "attach " + a.getClass().getSimpleName() + ": " + e.getClass().getSimpleName());
        }
    }

    /** What the skin last did to one view, so a later pass changes only what the screen's own code changed since. */
    private static final class State {
        Drawable bg;
        int text;
        boolean textSet;
        int onFill;
        boolean solid;
        boolean once;
    }

    private static final class Skinner {
        private final float d;

        Skinner(float density) {
            d = density;
        }

        private int dp(int v) {
            return Math.round(v * d);
        }

        void walk(View v, int depth) {
            try {
                if (v.getVisibility() == View.GONE && depth > 0) return;
                if (framework(v)) skin(v, depth);
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), depth + 1);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "walk: " + e.getClass().getSimpleName());
            }
        }

        /** Only plain Android widgets are skinned; Jarvis's own drawn views (HUD, mascot, rings) keep their look. */
        private static boolean framework(View v) {
            String n = v.getClass().getName();
            if (n.startsWith("android.webkit") || n.startsWith("android.view.Surface") || n.startsWith("android.view.Texture")) return false;
            return n.startsWith("android.widget.") || n.startsWith("android.view.") || n.startsWith("androidx.appcompat.widget.")
                    || n.startsWith("androidx.cardview.") || n.startsWith("androidx.core.widget.");
        }

        private static boolean page(View v, int depth) {
            if (depth <= 1) return true;
            ViewParent p = v.getParent();
            if (p instanceof ScrollView || p instanceof HorizontalScrollView) return true;
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            return lp != null && lp.width == ViewGroup.LayoutParams.MATCH_PARENT && lp.height == ViewGroup.LayoutParams.MATCH_PARENT;
        }

        private void skin(View v, int depth) {
            State st = (State) v.getTag(R.id.hud_skin);
            if (st == null) {
                st = new State();
                v.setTag(R.id.hud_skin, st);
            }
            boolean button = v instanceof Button && !(v instanceof CompoundButton);
            Drawable bg = v.getBackground();
            if (bg != st.bg) {
                background(v, depth, st, bg, button);
                st.bg = v.getBackground();
            }
            if (!st.once) {
                st.once = true;
                firstTime(v, button);
            }
            if (v instanceof TextView) text((TextView) v, st, button);
        }

        private void background(View v, int depth, State st, Drawable bg, boolean button) {
            st.solid = false;
            int color = 0;
            float radius = 0f;
            boolean has = false;
            if (bg instanceof ColorDrawable) {
                color = ((ColorDrawable) bg).getColor();
                has = true;
            } else if (bg instanceof GradientDrawable) {
                ColorStateList cs = ((GradientDrawable) bg).getColor();
                if (cs != null) {
                    color = cs.getDefaultColor();
                    has = true;
                }
                try {
                    radius = ((GradientDrawable) bg).getCornerRadius();
                } catch (RuntimeException e) {
                    radius = 0f;
                }
            }
            if (button) {
                int kind = HudSkinRules.buttonFill(has ? color : 0);
                boolean solid = kind == HudSkinRules.SOLID;
                int accent = solid ? HudSkinRules.accentFor(color) : HudKit.CYAN;
                v.setBackground(new HudFrame(HudFrame.Shape.PILL, accent, solid ? HudFrame.Style.SOLID : HudFrame.Style.OUTLINE, d));
                st.solid = solid;
                st.onFill = solid ? HudKit.onAccent(accent) : HudSkinRules.BUTTON_TEXT;
                st.textSet = false;
                return;
            }
            if (v instanceof EditText) {
                boolean multi = (((EditText) v).getInputType() & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
                v.setBackground(new HudFrame(multi ? HudFrame.Shape.PANEL : HudFrame.Shape.PILL, HudKit.CYAN_DIM, HudFrame.Style.OUTLINE, d));
                v.setPadding(dp(18), dp(12), dp(18), dp(12));
                return;
            }
            if (!has) return;
            int verdict = HudSkinRules.fill(color, page(v, depth));
            if (verdict == HudSkinRules.CLEAR) {
                v.setBackground(null);
            } else if (verdict == HudSkinRules.PANEL || verdict == HudSkinRules.SOLID) {
                // Solid fills only for single labels (chips, badges); a bright tile or card holding other views becomes tinted
                // glass in its colour, so the text inside stays readable.
                boolean solid = verdict == HudSkinRules.SOLID && v instanceof TextView;
                boolean tinted = verdict == HudSkinRules.SOLID && !solid;
                int accent = verdict == HudSkinRules.SOLID ? HudSkinRules.accentFor(color) : HudSkinRules.fillAccent(color);
                boolean pill = v instanceof TextView && radius >= dp(12);
                HudFrame f = new HudFrame(pill ? HudFrame.Shape.PILL : HudFrame.Shape.PANEL, accent, solid ? HudFrame.Style.SOLID : HudFrame.Style.OUTLINE, d);
                f.setLit(tinted);
                v.setBackground(f);
                if (solid) {
                    st.solid = true;
                    st.onFill = HudKit.onAccent(accent);
                    st.textSet = false;
                }
            }
        }

        private void firstTime(View v, boolean button) {
            ColorStateList cyan = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{HudKit.CYAN, HudKit.TEXT_DIM});
            if (button) {
                Button b = (Button) v;
                b.setStateListAnimator(null);
                b.setAllCaps(false);
                b.setLetterSpacing(0.03f);
                if (b.getMinHeight() < dp(44)) b.setMinHeight(dp(44));
            }
            if (v instanceof Switch) {
                Switch s = (Switch) v;
                s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{HudKit.CYAN, 0xFF9AA8B5}));
                s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                        new int[]{HudKit.withAlpha(HudKit.CYAN, 120), HudKit.withAlpha(0xFF9AA8B5, 70)}));
            } else if (v instanceof CompoundButton) {
                ((CompoundButton) v).setButtonTintList(cyan);
            }
            if (v instanceof SeekBar) {
                ((SeekBar) v).setThumbTintList(ColorStateList.valueOf(HudKit.CYAN));
            }
            if (v instanceof ProgressBar) {
                ProgressBar p = (ProgressBar) v;
                p.setIndeterminateTintList(ColorStateList.valueOf(HudKit.CYAN));
                p.setProgressTintList(ColorStateList.valueOf(HudKit.CYAN));
                p.setProgressBackgroundTintList(ColorStateList.valueOf(HudKit.withAlpha(HudKit.CYAN, 50)));
            }
            if (v instanceof ListView) {
                ListView l = (ListView) v;
                if (l.getDivider() instanceof ColorDrawable) {
                    int h = l.getDividerHeight();
                    l.setDivider(new ColorDrawable(HudKit.withAlpha(HudKit.CYAN, 40)));
                    l.setDividerHeight(Math.max(1, h));
                }
            }
            if (v instanceof AbsListView) ((AbsListView) v).setCacheColorHint(0);
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                t.setHintTextColor(HudKit.TEXT_DIM);
                t.setLinkTextColor(HudKit.CYAN);
                t.setHighlightColor(HudKit.withAlpha(HudKit.CYAN, 90));
            }
        }

        private void text(TextView t, State st, boolean button) {
            int cur = t.getCurrentTextColor();
            if (st.textSet && cur == st.text) return;
            int mapped = st.solid || button ? st.onFill : HudSkinRules.text(cur);
            if (mapped == 0) mapped = HudSkinRules.text(cur);
            if (mapped != cur) t.setTextColor(mapped);
            st.text = mapped;
            st.textSet = true;
        }
    }
}
