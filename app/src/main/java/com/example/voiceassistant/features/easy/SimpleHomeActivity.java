package com.example.voiceassistant.features.easy;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.features.survival.Survival;
import com.example.voiceassistant.features.survival.SurvivalLogic;
import com.example.voiceassistant.services.VoiceAssistantService;

/**
 * The "Simple home" screen: six huge picture buttons, built in code (no layout files). Talk, Read this,
 * Call family, Money, Help, Is it a cheat. Each button says its label in Tamil and English and speaks it
 * when pressed. "Call family" opens the dial pad with the chosen person's number: the person presses
 * the green call button themselves.
 */
public class SimpleHomeActivity extends AppCompatActivity {
    public static Intent intent(Context ctx) {
        return new Intent(ctx, SimpleHomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private ActivityResultLauncher<Intent> pickContact;
    /** Batch 12 (decision 1): Listening / Paused / Stopped, refreshed on resume and after a start. */
    private TextView status;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        pickContact = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
            Intent d = r.getData();
            if (d == null || d.getData() == null) return;
            // Opens the dial pad with the number filled in; calling needs the person's own press.
            try (android.database.Cursor c = getContentResolver().query(d.getData(), new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null)) {
                if (c != null && c.moveToFirst()) startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.getString(0), null)));
            } catch (RuntimeException e) {
                Toast.makeText(this, "டயல் பேடைத் திறக்க முடியவில்லை  •  Could not open the dial pad", Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#FFF8E1"));
        root.setPadding(dp(12), dp(16), dp(12), dp(12));

        TextView title = new TextView(this);
        title.setText("ஜார்விஸ்  •  Jarvis");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.parseColor("#3E2723"));
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setTextSize(20);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setTextColor(Color.WHITE);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        status.setClickable(true);
        status.setOnClickListener(v -> talk());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(8);
        sp.leftMargin = dp(6);
        sp.rightMargin = dp(6);
        root.addView(status, sp);
        showStatus();

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        addRow(grid, tile("🎤", "பேசு", "Talk", "#2E7D32", v -> talk()),
                tile("📷", "படி", "Read this", "#1565C0", v -> startActivity(EasyReadActivity.intent(this, PaperExplainer.Hint.ANY, true))));
        addRow(grid, tile("📞", "குடும்பத்தை அழை", "Call family", "#6A1B9A", v -> {
                    say("யாரை அழைக்க வேண்டும்? பெயரைத் தேர்ந்தெடுங்கள்.");
                    try {
                        pickContact.launch(new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, "தொடர்புகள் ஆப் இல்லை  •  No contacts app", Toast.LENGTH_SHORT).show();
                    }
                }),
                tile("💰", "பணம்", "Money", "#EF6C00", v -> command("how do i send money", "பணம் அனுப்புவது எப்படி என்று சொல்கிறேன்.")));
        addRow(grid, tile("🆘", "உதவி", "Help", "#C62828", v -> command("emergency numbers", "முக்கிய எண்களைச் சொல்கிறேன்.")),
                tile("🛡", "ஏமாற்றா?", "Is it a cheat?", "#00695C", v -> command("is this message a scam", "உங்கள் கடைசி மெசேஜைப் பார்க்கிறேன்.")));
        // Batch 18: the music player, and one big button that always stops the song.
        addRow(grid, tile("🎵", "பாட்டு", "Music", "#283593", v -> {
                    try {
                        startActivity(new Intent(this, com.example.voiceassistant.features.musicui.MusicPlayerActivity.class));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, "பாட்டு திறக்கவில்லை  •  Music did not open", Toast.LENGTH_SHORT).show();
                    }
                }),
                tile("⏹", "பாட்டை நிறுத்து", "Stop music", "#455A64", v -> {
                    com.example.voiceassistant.features.music.MusicApi.stop(this);
                    say("பாட்டை நிறுத்தினேன்.");
                }));
        ScrollView sv = new ScrollView(this);
        sv.addView(grid);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = dp(8);
        root.addView(sv, lp);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        showStatus();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** The Listening / Paused / On tap only / Stopped tile, in Tamil and English like every button here. Stopped: a tap starts Jarvis. */
    private void showStatus() {
        if (status == null) return;
        SurvivalLogic.Listen l = Survival.tile(this);
        String ta = SurvivalLogic.tileLabel(l, true);
        String en = SurvivalLogic.tileLabel(l, false);
        boolean stopped = l == SurvivalLogic.Listen.STOPPED;
        status.setText(stopped ? ta + "  •  " + en + "\nதொட்டுத் தொடங்குங்கள்  •  Tap to start" : ta + "  •  " + en);
        status.setContentDescription(stopped ? ta + ", " + en + ", தொட்டுத் தொடங்குங்கள், tap to start" : ta + ", " + en);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(l == SurvivalLogic.Listen.LISTENING ? "#2E7D32"
                : l == SurvivalLogic.Listen.PAUSED || l == SurvivalLogic.Listen.TAP_ONLY ? "#EF6C00" : "#C62828"));
        g.setCornerRadius(dp(18));
        status.setBackground(g);
    }

    private void addRow(LinearLayout grid, View a, View b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(200), 1f);
        p.setMargins(dp(6), dp(6), dp(6), dp(6));
        row.addView(a, p);
        row.addView(b, new LinearLayout.LayoutParams(p));
        grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private View tile(String icon, String ta, String en, String color, View.OnClickListener action) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(color));
        g.setCornerRadius(dp(28));
        t.setBackground(g);
        t.setClickable(true);
        t.setContentDescription(ta + ", " + en);
        TextView i = new TextView(this);
        i.setText(icon);
        i.setTextSize(52);
        i.setGravity(Gravity.CENTER);
        t.addView(i);
        TextView a = new TextView(this);
        a.setText(ta);
        a.setTextSize(24);
        a.setTypeface(Typeface.DEFAULT_BOLD);
        a.setTextColor(Color.WHITE);
        a.setGravity(Gravity.CENTER);
        t.addView(a);
        TextView e = new TextView(this);
        e.setText(en);
        e.setTextSize(18);
        e.setTextColor(Color.parseColor("#EEEEEE"));
        e.setGravity(Gravity.CENTER);
        t.addView(e);
        t.setOnClickListener(action);
        return t;
    }

    private void talk() {
        if (!VoiceAssistantService.isRunning()) {
            if (VoiceAssistantService.start(this, null)) say("நான் தயார். ஜார்விஸ் என்று சொல்லிப் பேசுங்கள்.");
            else Toast.makeText(this, "முதலில் ஜார்விஸுக்கு மைக் அனுமதி கொடுங்கள்.  •  Please allow the microphone for Jarvis first.", Toast.LENGTH_LONG).show();
            ui.postDelayed(this::showStatus, 1500);
            return;
        }
        say("நான் கேட்கிறேன். ஜார்விஸ் என்று சொல்லிப் பேசுங்கள்.");
    }

    /** Runs a command exactly as if it had been spoken (Jarvis must be running). */
    private void command(String text, String ack) {
        if (VoiceAssistantService.isRunning() && VoiceAssistantService.submitText(text)) return;
        if (!VoiceAssistantService.isRunning()) VoiceAssistantService.start(this, null);
        say("ஜார்விஸைத் தொடங்குகிறேன். கொஞ்சம் கழித்து மறுபடி அழுத்துங்கள்.");
    }

    private void say(String text) {
        if (VoiceAssistantService.isRunning()) VoiceAssistantService.announce(text);
        else Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
