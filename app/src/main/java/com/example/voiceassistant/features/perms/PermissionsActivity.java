package com.example.voiceassistant.features.perms;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Permissions centre: a dialog-style checklist of everything Jarvis can use, with why, live status and a tick for each.
 * "Allow selected" makes ONE batched Android permission request, switches on Jarvis's own accessibility service and notification
 * listener directly when WRITE_SECURE_SETTINGS is granted, then walks through the Settings-only items one at a time (Next skips,
 * and coming back from a Settings screen moves on by itself). Items that are already on are skipped. It never presses anything
 * inside Android's own screens; the owner always makes the final tap there.
 */
public class PermissionsActivity extends ComponentActivity {
    private static final String TAG = "PermissionsCentre";

    private boolean ta;
    private LinearLayout content;
    private LinearLayout buttons;
    private List<PermCatalog.Row> rows = new ArrayList<>();
    private final Set<String> ticks = new LinkedHashSet<>();
    private final Map<String, CheckBox> boxes = new HashMap<>();

    private PermPlan plan;
    private List<PermItem> guided;
    private int step;
    private boolean waiting;
    private boolean ticksInit;
    private String summary;

    private final ActivityResultLauncher<String[]> runtimeLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> afterRuntime());
    private final ActivityResultLauncher<Intent> stepLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (guided != null) {
                    waiting = false;
                    advanceIfGranted();
                }
            });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        ta = Jarvis.tamil(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#1E1E1E"));
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(8));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        buttons.setPadding(dp(12), dp(6), dp(12), dp(10));
        root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        try {
            getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(getResources().getDisplayMetrics().heightPixels * 0.92f));
        } catch (RuntimeException e) {
            Log.w(TAG, "window size");
        }
        PermsPrefs.markShown(this);
        showList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (guided != null && waiting) {
            waiting = false;
            advanceIfGranted();
        } else if (guided == null) {
            showList();
        }
    }

    // ------------------------------------------------------------------ the checklist

    private void showList() {
        rows = PermStatus.rows(this);
        if (!ticksInit) {
            ticks.addAll(PermCatalog.defaultTicks(rows));
            ticksInit = true;
        }
        content.removeAllViews();
        boxes.clear();
        content.addView(text(t("Permissions", "அனுமதிகள்"), 22, true, "#FFFFFF"));
        int off = PermCatalog.offCount(rows);
        String head = summary != null ? summary : off == 0 ? t("Everything is allowed.", "எல்லாம் அனுமதிக்கப்பட்டுள்ளது.")
                : t("Tick what you want Jarvis to be able to do, then tap Allow selected. Android may ask a few questions, one after another.",
                "ஜார்விஸ் செய்ய வேண்டியவற்றைத் தேர்ந்தெடுத்து, தேர்ந்தவற்றை அனுமதி என்பதைத் தட்டுங்கள்.");
        TextView sub = text(head, 14, false, "#AAAAAA");
        sub.setPadding(0, dp(4), 0, dp(8));
        content.addView(sub);
        if (!SecureGrant.hasWriteSecure(this)) {
            TextView n = text(t("Screen reading and notification access open Android's own pages, because the one-time computer step is not done.",
                    "திரை வாசிப்பு, அறிவிப்பு அணுகல் ஆண்ட்ராய்டு பக்கங்களில் திறக்கும்."), 12.5f, false, "#AAAAAA");
            n.setPadding(0, 0, 0, dp(6));
            content.addView(n);
        }
        String group = null;
        for (PermCatalog.Row r : rows) {
            if (!r.item.group.equals(group)) {
                group = r.item.group;
                TextView g = text(group, 13, true, "#00BCD4");
                g.setPadding(0, dp(14), 0, dp(2));
                content.addView(g);
            }
            content.addView(rowView(r));
        }
        showListButtons();
    }

    private LinearLayout rowView(PermCatalog.Row r) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(4), 0, dp(4));
        CheckBox box = new CheckBox(this);
        box.setChecked(ticks.contains(r.item.id) && !r.granted);
        box.setEnabled(!r.granted);
        box.setOnCheckedChangeListener((b, on) -> {
            if (on) ticks.add(r.item.id);
            else ticks.remove(r.item.id);
        });
        boxes.put(r.item.id, box);
        line.addView(box);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(r.item.title(ta), 15, true, "#FFFFFF"));
        texts.addView(text(r.item.why(ta), 12.5f, false, "#AAAAAA"));
        line.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = text(r.granted ? "✓ " + t("On", "ஆன்") : t("Off", "ஆஃப்"), 13, true, r.granted ? "#4CAF50" : "#FF9800");
        status.setPadding(dp(8), 0, 0, 0);
        line.addView(status);
        line.setOnClickListener(v -> {
            if (!r.granted) box.setChecked(!box.isChecked());
        });
        return line;
    }

    private void showListButtons() {
        buttons.removeAllViews();
        buttons.addView(button(t("Close", "மூடு"), v -> finish()));
        Button allow = button(t("Allow selected", "தேர்ந்தவற்றை அனுமதி"), v -> allowSelected());
        allow.setEnabled(PermCatalog.offCount(rows) > 0);
        buttons.addView(allow);
    }

    // ------------------------------------------------------------------ the sequence

    private void allowSelected() {
        try {
            Set<String> dontAsk = new HashSet<>();
            for (PermCatalog.Row r : rows) if (!r.granted && !ticks.contains(r.item.id)) dontAsk.add(r.item.id);
            PermsPrefs.saveChoice(this, ticks, dontAsk);
            plan = PermPlan.build(rows, ticks, PermStatus.grantedPerms(this, rows));
            summary = null;
            if (plan.isEmpty()) {
                Toast.makeText(this, t("Nothing selected", "எதுவும் தேர்ந்தெடுக்கவில்லை"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!plan.runtimePerms.isEmpty()) {
                runtimeLauncher.launch(plan.runtimePerms.toArray(new String[0]));
            } else {
                afterRuntime();
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "allow: " + e.getClass().getSimpleName());
        }
    }

    private void afterRuntime() {
        try {
            if (plan == null) return;
            List<PermItem> left = new ArrayList<>();
            for (PermItem i : plan.secure) {
                boolean ok = PermCatalog.ACCESSIBILITY.equals(i.id) ? SecureGrant.enableAccessibility(this) : SecureGrant.enableListener(this);
                if (!ok) left.add(i);
            }
            guided = plan.guided(left);
            step = 0;
            waiting = false;
            showStep();
        } catch (RuntimeException e) {
            Log.w(TAG, "afterRuntime: " + e.getClass().getSimpleName());
        }
    }

    private boolean isOn(PermItem i) {
        return new PermStatus(this).granted(i);
    }

    private void advanceIfGranted() {
        if (guided != null && step < guided.size() && isOn(guided.get(step))) step++;
        showStep();
    }

    private void showStep() {
        while (guided != null && step < guided.size() && isOn(guided.get(step))) step++;
        if (guided == null || step >= guided.size()) {
            finishSequence();
            return;
        }
        PermItem item = guided.get(step);
        content.removeAllViews();
        content.addView(text(t("Step ", "படி ") + (step + 1) + t(" of ", " / ") + guided.size(), 13, true, "#00BCD4"));
        TextView title = text(item.title(ta), 22, true, "#FFFFFF");
        title.setPadding(0, dp(6), 0, dp(6));
        content.addView(title);
        content.addView(text(item.why(ta), 15, false, "#DDDDDD"));
        TextView how = text(howText(item), 14, false, "#AAAAAA");
        how.setPadding(0, dp(12), 0, 0);
        content.addView(how);
        buttons.removeAllViews();
        buttons.addView(button(t("Stop", "நிறுத்து"), v -> finishSequence()));
        buttons.addView(button(t("Next", "அடுத்து"), v -> {
            step++;
            showStep();
        }));
        buttons.addView(button(t("Open", "திற"), v -> openStep(item)));
    }

    private String howText(PermItem item) {
        switch (item.id) {
            case PermCatalog.ACCESSIBILITY:
                return t("Tap Open, choose Jarvis in the list and switch it on. Then come back.", "திற என்பதைத் தட்டி, பட்டியலில் ஜார்விஸைத் தேர்ந்து ஆன் செய்யுங்கள்.");
            case PermCatalog.LISTENER:
                return t("Tap Open and switch Jarvis on. Then come back.", "திற என்பதைத் தட்டி ஜார்விஸை ஆன் செய்யுங்கள்.");
            case PermCatalog.DIALER:
            case PermCatalog.SCREENING:
                return t("Tap Open; Android asks you to confirm. Next skips it.", "திற; ஆண்ட்ராய்டு உறுதிப்படுத்தக் கேட்கும். அடுத்து தவிர்க்கும்.");
            case PermCatalog.BATTERY:
                return t("Tap Open, then Allow.", "திற, பிறகு அனுமதி.");
            default:
                return t("Tap Open, switch Jarvis on, then come back. Next skips it.", "திற, ஜார்விஸை ஆன் செய்து திரும்புங்கள். அடுத்து தவிர்க்கும்.");
        }
    }

    private void openStep(PermItem item) {
        Intent intent = PermStatus.intentFor(this, item);
        if (intent == null) {
            Toast.makeText(this, t("This phone does not offer that", "இந்த போனில் இது இல்லை"), Toast.LENGTH_SHORT).show();
            step++;
            showStep();
            return;
        }
        try {
            waiting = true;
            stepLauncher.launch(intent);
        } catch (RuntimeException e) {
            waiting = false;
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
                waiting = true;
            } catch (RuntimeException e2) {
                Toast.makeText(this, t("Could not open that screen", "திரையைத் திறக்க முடியவில்லை"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void finishSequence() {
        guided = null;
        plan = null;
        waiting = false;
        List<PermCatalog.Row> now = PermStatus.rows(this);
        List<String> still = new ArrayList<>();
        for (PermCatalog.Row r : now) if (r.item.recommended && !r.granted && ticks.contains(r.item.id)) still.add(r.item.title(ta));
        summary = still.isEmpty() ? t("All you chose is on.", "நீங்கள் தேர்ந்தவை எல்லாம் ஆன்.")
                : t("Still off: ", "இன்னும் ஆஃப்: ") + String.join(", ", still) + t(". You can run this again any time.", ". மீண்டும் முயலலாம்.");
        showList();
    }

    // ------------------------------------------------------------------ small helpers

    private String t(String en, String tamil) {
        return ta ? tamil : en;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float size, boolean bold, String color) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(size);
        tv.setTextColor(Color.parseColor(color));
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private Button button(String label, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        return b;
    }

    /** The intent that opens the centre. */
    public static Intent intent(Context c) {
        return new Intent(c, PermissionsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
