package com.example.voiceassistant.features.survival;

import android.app.ActivityManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.utils.BatteryHelper;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;

/**
 * "Keep Jarvis listening": a one-time checklist that opens the settings pages which stop Samsung from
 * putting Jarvis to sleep. A green tick is shown only for settings the app can read; the others say so.
 * Built in code (no layout file) so it adds nothing to the shared resources.
 */
public class SurvivalWizardActivity extends AppCompatActivity {
    private static final int GREEN = Color.rgb(46, 160, 67);
    private static final int GREY = Color.rgb(150, 150, 150);

    private final List<Row> rows = new ArrayList<>();

    /** One checklist line. {@code check} is null when the app can't read that setting. */
    private final class Row {
        final TextView mark;
        final Checker check;

        Row(TextView mark, Checker check) {
            this.mark = mark;
            this.check = check;
        }

        void refresh() {
            if (check == null) {
                mark.setText("?");
                mark.setTextColor(GREY);
            } else if (check.ok()) {
                mark.setText("✓");
                mark.setTextColor(GREEN);
            } else {
                mark.setText("✗");
                mark.setTextColor(Color.rgb(200, 60, 50));
            }
        }
    }

    private interface Checker {
        boolean ok();
    }

    private interface Opener {
        void open();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(tamil() ? "Jarvis-ஐ விழித்திருக்க வைக்கவும்" : "Keep Jarvis listening");
        Survival.dismissBanner(this);
        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        root.addView(text(tamil()
                ? "Samsung சில நேரம் Jarvis-ஐ நிறுத்திவிடுகிறது. இந்த அமைப்புகளைச் செய்தால் குறையும். ✓ என்றால் சரி, ? என்றால் ஆப்பால் சரிபார்க்க முடியாது; நீங்களே பார்த்துக்கொள்ளுங்கள்."
                : "Samsung sometimes stops Jarvis. These settings make it much less likely. A tick means the setting is right; ? means the app cannot read that setting, so check it yourself.", 15, false));

        addRow(root, tamil() ? "1. Battery: Unrestricted" : "1. Battery: Unrestricted (ignore optimisation)",
                tamil() ? "Android கேட்கும் ஒரு கேள்விக்கு Allow தட்டுங்கள்." : "Android asks one question: tap Allow.",
                () -> BatteryHelper.isUnrestricted(this),
                () -> {
                    if (!SettingsLinks.ignoreBatteryDialog(this)) SettingsLinks.batteryOptimisationList(this);
                });

        addRow(root, tamil() ? "2. Never sleeping apps (Samsung)" : "2. Never sleeping apps (Samsung)",
                tamil() ? "Settings > Battery > Background usage limits > Never sleeping apps > + > Jarvis. இங்கே Auto-optimise / Put unused apps to sleep-ஐயும் அணைக்கலாம். ஆப்பால் சரிபார்க்க முடியாது."
                        : "Settings > Battery > Background usage limits > Never sleeping apps > + > Jarvis. Also turn off \"Put unused apps to sleep\" and auto optimisation there. The app can't read this one.",
                null,
                () -> {
                    int opened = SettingsLinks.neverSleepingApps(this);
                    if (opened != 0) toast(tamil() ? "Samsung பக்கம் திறக்கவில்லை; மேலே உள்ள வழியில் செல்லுங்கள்."
                            : "Couldn't open Samsung's page directly; follow the path above.");
                });

        addRow(root, tamil() ? "3. App battery use: not restricted" : "3. App battery use: not restricted",
                tamil() ? "Jarvis App info > Battery > Unrestricted." : "Jarvis App info > Battery > Unrestricted.",
                () -> {
                    ActivityManager am = getSystemService(ActivityManager.class);
                    // isBackgroundRestricted() is API 28+; below that the restriction does not exist (min SDK 26).
                    boolean restricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && am != null && am.isBackgroundRestricted();
                    return am != null && !restricted && BatteryHelper.isUnrestricted(this);
                },
                () -> SettingsLinks.appInfo(this));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            addRow(root, tamil() ? "4. Pause app activity if unused: off" : "4. \"Pause app activity if unused\": off",
                    tamil() ? "Permissions பக்கத்தில் அந்த switch-ஐ அணையுங்கள்." : "On the Permissions page, turn that switch off.",
                    () -> getPackageManager().isAutoRevokeWhitelisted(),
                    () -> SettingsLinks.autoRevoke(this));
        }

        addRow(root, tamil() ? "5. அறிவிப்புகள்: ஆன்" : "5. Notifications: on",
                tamil() ? "அணைந்திருந்தால், நான் நின்றுவிட்டேன் என்ற எச்சரிக்கை உங்களுக்கு வராது. \"Jarvis stopped listening\" வகையையும் இயக்கி வையுங்கள்."
                        : "If they are off, you get no warning when I stop. Keep the \"Jarvis stopped listening\" category on too.",
                () -> Survival.alertsVisible(this),
                () -> SettingsLinks.appNotifications(this));

        Button done = new Button(this);
        done.setText(tamil() ? "முடிந்தது" : "Done");
        done.setOnClickListener(v -> {
            Survival.store(this).putLong(Survival.K_WIZARD, System.currentTimeMillis());
            finish();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        root.addView(done, lp);
        root.addView(text(tamil()
                ? "குறிப்பு: Force stop அல்லது Samsung-இன் \"Stop app\" செய்தால் Android அனைத்தையும் தடுக்கும். அப்போது ஆப்பைத் திறக்கும் வரை என்னால் எதுவும் செய்ய முடியாது."
                : "Note: after a Force stop or Samsung's \"Stop app\", Android blocks every restart until you open the app. Nothing can be done from inside the app then.", 13, false));
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Row r : rows) r.refresh();
    }

    private void addRow(LinearLayout root, String title, String how, Checker check, Opener opener) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(14), 0, 0);
        TextView mark = new TextView(this);
        mark.setTextSize(24);
        mark.setGravity(Gravity.CENTER);
        line.addView(mark, new LinearLayout.LayoutParams(dp(36), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 16, true));
        col.addView(text(how, 13, false));
        Button open = new Button(this);
        open.setText(tamil() ? "திற" : "Open");
        open.setOnClickListener((View v) -> {
            try {
                opener.open();
            } catch (RuntimeException e) {
                toast(tamil() ? "இந்தப் பக்கத்தைத் திறக்க முடியவில்லை." : "Couldn't open that page.");
            }
        });
        col.addView(open);
        line.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(line);
        Row row = new Row(mark, check);
        rows.add(row);
        row.refresh();
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private boolean tamil() {
        return ConfigManager.isTamilReplies(this);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
