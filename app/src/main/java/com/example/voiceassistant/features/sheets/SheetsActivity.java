package com.example.voiceassistant.features.sheets;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.lockscreen.LockGate;

import java.time.ZoneId;

/**
 * The money sheet and the app-usage sheet on screen: two tabs, a period picker, a table with a totals row, "Save as Excel" and
 * "Share". Plain views. Money is not shown while the phone is locked.
 */
public class SheetsActivity extends AppCompatActivity {
    static final String EXTRA_TAB = "tab", EXTRA_PERIOD = "period";

    public static Intent intent(Context ctx, int tab, SheetPeriod period) {
        return new Intent(ctx, SheetsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_TAB, tab).putExtra(EXTRA_PERIOD, period.name());
    }

    private static final SheetPeriod[] PERIODS = {SheetPeriod.THIS_WEEK, SheetPeriod.THIS_MONTH, SheetPeriod.LAST_MONTH, SheetPeriod.ALL};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ta, night;
    private int bg, fg, sub, accent, chipOff, headBg;
    private int tab;
    private SheetPeriod period = SheetPeriod.THIS_MONTH;
    private LinearLayout tabBar, periodBar, content;
    private TextView status;
    private com.example.voiceassistant.features.particles.ParticleSpinnerView loader;
    private int loadId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ta = Jarvis.tamil(this);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? Color.parseColor("#121212") : Color.parseColor("#F6F6F4");
        fg = night ? Color.parseColor("#F2F2F2") : Color.parseColor("#1B1B1B");
        sub = night ? Color.parseColor("#B8B8B8") : Color.parseColor("#5A5A5A");
        accent = night ? Color.parseColor("#8AB4F8") : Color.parseColor("#1A56B0");
        chipOff = night ? Color.parseColor("#2A2A2A") : Color.parseColor("#E4E4E0");
        headBg = night ? Color.parseColor("#26324A") : Color.parseColor("#D9E1F2");
        applyIntent(getIntent());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(16), dp(36), dp(16), dp(8));
        root.addView(text(ta ? "அட்டவணைகள்" : "My sheets", 26, fg, true));
        status = text("", 13, sub, false);
        root.addView(status);
        loader = new com.example.voiceassistant.features.particles.ParticleSpinnerView(this);
        loader.setVisibility(android.view.View.GONE);
        root.addView(loader);
        tabBar = row();
        root.addView(tabBar);
        periodBar = row();
        root.addView(periodBar);

        LinearLayout actions = row();
        actions.addView(button(ta ? "Excel ஆகச் சேமி" : "Save as Excel", v -> save(false)));
        actions.addView(button(ta ? "பகிர்" : "Share", v -> save(true)));
        root.addView(actions);

        ScrollView vertical = new ScrollView(this);
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        horizontal.addView(content);
        vertical.addView(horizontal);
        root.addView(vertical, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        drawBars();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntent(intent);
        drawBars();
        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void applyIntent(Intent i) {
        if (i == null) return;
        tab = i.getIntExtra(EXTRA_TAB, tab) == 1 ? 1 : 0;
        try {
            String p = i.getStringExtra(EXTRA_PERIOD);
            if (p != null) period = SheetPeriod.valueOf(p);
        } catch (IllegalArgumentException e) {
            period = SheetPeriod.THIS_MONTH;
        }
    }

    private void drawBars() {
        tabBar.removeAllViews();
        String[] names = {ta ? "பணம்" : "Money", ta ? "செயலி நேரம்" : "App usage"};
        for (int i = 0; i < 2; i++) {
            final int t = i;
            tabBar.addView(chip(names[i], tab == i, v -> {
                tab = t;
                drawBars();
                load();
            }));
        }
        periodBar.removeAllViews();
        for (SheetPeriod p : PERIODS) {
            periodBar.addView(chip(p.label, period == p, v -> {
                period = p;
                drawBars();
                load();
            }));
        }
    }

    private void load() {
        final int id = ++loadId;
        content.removeAllViews();
        if (tab == 0 && LockGate.isLocked(this)) {
            status.setText(SheetsText.locked(ta));
            return;
        }
        if (tab == 1 && !UsageReader.hasAccess(this)) {
            status.setText(SheetsText.noUsageAccess(ta));
            content.addView(button(ta ? "பயன்பாட்டு அணுகலைத் திற" : "Open Usage access settings", v -> {
                try {
                    startActivity(UsageReader.settingsIntent());
                } catch (RuntimeException e) {
                    status.setText("I couldn't open the settings page.");
                }
            }));
            return;
        }
        status.setText(ta ? "ஏற்றுகிறேன்..." : "Loading...");
        loader.setVisibility(android.view.View.VISIBLE);
        final int tabNow = tab;
        final SheetPeriod periodNow = period;
        final Context app = getApplicationContext();
        SheetsData.WORK.execute(() -> {
            SheetTable table;
            try {
                long now = System.currentTimeMillis();
                ZoneId zone = ZoneId.systemDefault();
                table = tabNow == 0 ? SheetTables.money(SheetsData.money(app), periodNow, now, zone)
                        : SheetTables.usage(UsageReader.refresh(app), periodNow, now, zone);
            } catch (RuntimeException e) {
                table = new SheetTable();
                table.empty = "I couldn't load this sheet.";
            }
            final SheetTable shown = table;
            ui.post(() -> {
                if (id != loadId || isFinishing()) return;
                draw(shown);
            });
        });
    }

    private void draw(SheetTable t) {
        content.removeAllViews();
        loader.setVisibility(android.view.View.GONE);
        status.setText(t.summary.isEmpty() ? t.empty : t.summary);
        if (t.rows.isEmpty()) return;
        TableLayout table = new TableLayout(this);
        table.setColumnShrinkable(1, true);
        table.addView(tableRow(t.headers, t.right, true, headBg));
        if (t.totals != null) table.addView(tableRow(t.totals, t.right, true, headBg));
        for (String[] r : t.rows) table.addView(tableRow(r, t.right, false, 0));
        content.addView(table);
    }

    private TableRow tableRow(String[] cells, boolean[] right, boolean bold, int background) {
        TableRow row = new TableRow(this);
        if (background != 0) row.setBackgroundColor(background);
        for (int i = 0; i < cells.length; i++) {
            TextView tv = text(cells[i], 13, fg, bold);
            tv.setPadding(dp(8), dp(6), dp(8), dp(6));
            tv.setMaxWidth(dp(i == 1 ? 190 : 150));
            if (i < right.length && right[i]) tv.setGravity(Gravity.END);
            row.addView(tv);
        }
        return row;
    }

    private void save(boolean share) {
        if (tab == 0 && LockGate.isLocked(this)) {
            status.setText(SheetsText.locked(ta));
            return;
        }
        final boolean usage = tab == 1;
        status.setText(ta ? "சேமிக்கிறேன்..." : "Saving...");
        final Context app = getApplicationContext();
        SheetsData.WORK.execute(() -> {
            SheetsFiles.Saved s;
            try {
                s = usage ? SheetsData.saveUsage(app) : SheetsData.saveMoney(app);
            } catch (RuntimeException e) {
                s = null;
            }
            final SheetsFiles.Saved saved = s;
            ui.post(() -> {
                if (isFinishing()) return;
                if (saved == null || !saved.ok) {
                    status.setText(ta ? "கோப்பைச் சேமிக்க முடியவில்லை." : "I couldn't save the file.");
                    return;
                }
                status.setText((ta ? "சேமித்தது: " : "Saved to ") + saved.where);
                if (share) {
                    Intent chooser = SheetsFiles.shareIntent(saved, usage ? "App usage sheet" : "Money sheet");
                    if (chooser != null) startActivity(chooser);
                }
            });
        });
    }

    // ------------------------------------------------------------------ views

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, dp(6), 0, dp(2));
        return r;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView chip(String label, boolean on, View.OnClickListener click) {
        TextView t = text(label, 13, on ? Color.WHITE : fg, on);
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(16));
        d.setColor(on ? accent : chipOff);
        t.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, 0, dp(6), 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(click);
        return t;
    }

    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(click);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
