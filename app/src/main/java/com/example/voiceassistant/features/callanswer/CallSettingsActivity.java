package com.example.voiceassistant.features.callanswer;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.example.voiceassistant.features.dialer.DialerActivity;
import com.example.voiceassistant.features.dialer.DialerRole;
import com.example.voiceassistant.features.dialer.DialerRoleActivity;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * Settings > Calls: call answering (on/off, who, delay, voice or text) and the Jarvis phone app (open the dialer,
 * make Jarvis the phone app, switch back to Samsung Phone). Every control saves at once through {@link AnswerPrefs}.
 */
public class CallSettingsActivity extends Activity {
    private boolean tamil;
    private TextView delayLabel;
    private TextView roleLabel;
    private TextView lastLabel;
    private TextView detailsToggle;
    private TextView detailsLabel;
    private boolean detailsShown;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            tamil = ConfigManager.isTamilReplies(this);
            setTitle(t("அழைப்புகள்", "Calls"));
            setContentView(build());
        } catch (RuntimeException e) {
            android.util.Log.w("CallSettings", "build failed: " + e.getClass().getSimpleName());
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshRole();
        refreshLast();
    }

    private View build() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        col.setPadding(pad, pad, pad, pad);

        AnswerConfig cfg = AnswerPrefs.config(this);

        col.addView(heading(t("அழைப்புக்கு பதில்", "Call answering")));
        col.addView(note(t("நீங்கள் எடுக்காவிட்டால், Jarvis பதில் சொல்லி, ஸ்பீக்கரில் வாழ்த்தி, அழைத்தவர் சொன்னதைக் குறித்துக்கொள்ளும்.",
                "If you don't pick up, Jarvis answers, greets the caller on speaker for " + owner() + " and notes what they say.")));

        Switch on = new Switch(this);
        on.setText(t("அழைப்புக்கு பதில் இயக்கு", "Turn on call answering"));
        on.setTextSize(17);
        on.setChecked(cfg.enabled);
        on.setOnCheckedChangeListener((CompoundButton v, boolean checked) -> save(AnswerPrefs.config(this).withEnabled(checked)));
        col.addView(on, wrap());

        col.addView(sub(t("யாருக்கு பதில்", "Answer calls from")));
        RadioGroup who = new RadioGroup(this);
        for (AnswerWho w : AnswerWho.values()) {
            RadioButton r = new RadioButton(this);
            r.setId(View.generateViewId());
            r.setText(capital(whoLabel(w)));
            r.setTag(w);
            who.addView(r);
            if (w == cfg.who) r.setChecked(true);
        }
        who.setOnCheckedChangeListener((g, id) -> {
            View v = g.findViewById(id);
            if (v != null && v.getTag() instanceof AnswerWho) save(AnswerPrefs.config(this).withWho((AnswerWho) v.getTag()));
        });
        col.addView(who, wrap());

        delayLabel = sub("");
        col.addView(delayLabel);
        SeekBar delay = new SeekBar(this);
        delay.setMax(AnswerConfig.MAX_DELAY - AnswerConfig.MIN_DELAY);
        delay.setProgress(cfg.delaySec - AnswerConfig.MIN_DELAY);
        showDelay(cfg.delaySec);
        delay.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { showDelay(p + AnswerConfig.MIN_DELAY); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                save(AnswerPrefs.config(CallSettingsActivity.this).withDelay(s.getProgress() + AnswerConfig.MIN_DELAY));
            }
        });
        col.addView(delay, wrap());

        col.addView(sub(t("எப்படி பதில்", "How to answer")));
        RadioGroup mode = new RadioGroup(this);
        // Batch 15 (D1): voice answering for unknown numbers is held until it is phone-tested; "held" is the default choice.
        RadioButton held = radio(t("தெரியாத எண்களுக்கு SMS, தொடர்புகளுக்கு தானாக (குரல் பதில் சோதிக்கப்படும் வரை; இயல்பு)",
                "SMS for numbers not in contacts until voice answering is phone-tested (default); smart for contacts"), "held");
        RadioButton smart = radio(t("தானாக: அமைதியான இடத்தில் குரல், சத்தம் / சைலண்ட் / அருகில் இருந்தால் SMS",
                "Smart for everyone: voice when it's quiet, SMS when silent, noisy, Do Not Disturb or you're near the phone"), AnswerMode.SMART);
        RadioButton text = radio(t("எப்போதும் SMS மட்டும் (பேசாது)", "Always send an SMS instead (never speak)"), AnswerMode.ALWAYS_TEXT);
        mode.addView(held);
        mode.addView(smart);
        mode.addView(text);
        (cfg.mode == AnswerMode.ALWAYS_TEXT ? text : cfg.voiceOk ? smart : held).setChecked(true);
        mode.setOnCheckedChangeListener((g, id) -> {
            View v = g.findViewById(id);
            if (v == null) return;
            AnswerConfig now = AnswerPrefs.config(this);
            if ("held".equals(v.getTag())) save(now.withMode(AnswerMode.SMART).withVoiceOk(false));
            else if (v.getTag() == AnswerMode.SMART) save(now.withMode(AnswerMode.SMART).withVoiceOk(true));
            else if (v.getTag() == AnswerMode.ALWAYS_TEXT) save(now.withMode(AnswerMode.ALWAYS_TEXT));
        });
        col.addView(mode, wrap());

        lastLabel = note("");
        col.addView(lastLabel);
        // The developer line ("answered=ok speakerOn=ok ...") stays hidden until the owner taps "Show details".
        detailsToggle = note("");
        detailsToggle.setPaintFlags(detailsToggle.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        detailsToggle.setOnClickListener(v -> {
            detailsShown = !detailsShown;
            refreshLast();
        });
        col.addView(detailsToggle);
        detailsLabel = note("");
        detailsLabel.setTextSize(12);
        col.addView(detailsLabel);

        col.addView(heading(t("Jarvis போன் ஆப் (டயலர்)", "Jarvis phone app (dialer)")));
        roleLabel = note("");
        col.addView(roleLabel);
        col.addView(button(t("டயலரைத் திற", "Open the Jarvis dialer"), v -> open(new Intent(this, DialerActivity.class))));
        col.addView(button(t("Jarvis-ஐ என் போன் ஆப்பாக்கு", "Make Jarvis my phone app"), v -> open(DialerRoleActivity.intent(this))));
        col.addView(button(t("Samsung போனுக்கு திரும்பு", "Switch back to Samsung Phone"), v -> open(DialerRole.switchBack())));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        return scroll;
    }

    private void save(AnswerConfig cfg) {
        try {
            AnswerPrefs.save(this, cfg);
        } catch (RuntimeException e) {
            android.util.Log.w("CallSettings", "save failed: " + e.getClass().getSimpleName());
        }
    }

    private void refreshRole() {
        if (roleLabel == null) return;
        boolean held = DialerRole.held(this);
        roleLabel.setText(held
                ? t("Jarvis இப்போது உங்கள் போன் ஆப்.", "Jarvis is your phone app now: incoming calls show Jarvis's call screen.")
                : t("இப்போது Samsung Phone உங்கள் போன் ஆப். Jarvis-ஐ அமைக்க கீழே தட்டவும்; Android உங்களிடம் உறுதிப்படுத்தும்.",
                "Samsung Phone is your phone app now. Tap below to make Jarvis the phone app; Android asks you to confirm."));
    }

    private void refreshLast() {
        if (lastLabel == null) return;
        try {
            String diag = AnswerPrefs.lastDiag(this);
            lastLabel.setText(LastCallText.summary(AnswerPrefs.lastWho(this), AnswerPrefs.lastAt(this),
                    System.currentTimeMillis(), AnswerPrefs.lastHeard(this), AnswerPrefs.lastSaid(this), diag, tamil));
            boolean has = LastCallText.hasDetails(diag);
            if (detailsToggle != null) {
                detailsToggle.setVisibility(has ? View.VISIBLE : View.GONE);
                detailsToggle.setText(detailsShown ? t("விவரங்களை மறை", "Hide details") : t("விவரங்களைக் காட்டு", "Show details"));
            }
            if (detailsLabel != null) {
                detailsLabel.setText(has ? diag : "");
                detailsLabel.setVisibility(has && detailsShown ? View.VISIBLE : View.GONE);
            }
        } catch (RuntimeException e) {
            lastLabel.setText("");
        }
    }

    private void showDelay(int sec) {
        if (delayLabel != null) delayLabel.setText(t(sec + " விநாடிகளுக்குப் பிறகு பதில்", "Answer after " + sec + " seconds"));
    }

    private void open(Intent i) {
        try {
            if (i != null) startActivity(i);
        } catch (RuntimeException e) {
            android.widget.Toast.makeText(this, t("திறக்க முடியவில்லை", "Couldn't open that screen"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private String whoLabel(AnswerWho w) {
        switch (w) {
            case EVERYONE: return t("அனைவரும் (தொடர்புகள் உட்பட)", "Everyone (contacts too)");
            case EXCEPT_FAVOURITES: return t("பிடித்த தொடர்புகளைத் தவிர அனைவரும்", "Everyone except favourites");
            default: return t("தொடர்புகளில் இல்லாத எண்கள் மட்டும்", "Only numbers not in my contacts");
        }
    }

    private String owner() {
        try {
            String n = ConfigManager.getOwnerName(this);
            return n == null || n.trim().isEmpty() ? "you" : n.trim();
        } catch (RuntimeException e) {
            return "you";
        }
    }

    private RadioButton radio(String label, Object tag) {
        RadioButton r = new RadioButton(this);
        r.setId(View.generateViewId());
        r.setText(label);
        r.setTag(tag);
        return r;
    }

    private TextView heading(String s) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(20);
        v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(18), 0, dp(6));
        return v;
    }

    private TextView sub(String s) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(16);
        v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(14), 0, dp(4));
        return v;
    }

    private TextView note(String s) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(14);
        v.setTextColor(Color.GRAY);
        v.setPadding(0, dp(4), 0, dp(8));
        return v;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private String t(String ta, String en) {
        return tamil ? ta : en;
    }
}
