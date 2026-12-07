package com.example.voiceassistant.features.voicetone;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.voiceassistant.features.talklevel.TalkLevel;
import com.example.voiceassistant.features.talklevel.TalkLevels;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Settings "Talk level and voice". Batch 17: leads with the talk level (quiet, normal, chatty: how much Jarvis says, see
 * features/talklevel); below it the older tone presets, male/female per language, Preview, Reset. Offline voices only.
 */
public class VoiceToneActivity extends Activity {
    private static final String TAG = "VoiceToneActivity";
    private VoiceTone tone;
    private VoicePick.Gender english;
    private VoicePick.Gender tamil;
    private TextView note;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Talk level and voice");
        tone = VoiceTones.tone(this);
        english = VoiceTones.gender(this, "en");
        tamil = VoiceTones.gender(this, "ta");
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        root.addView(heading("Talk level"));
        root.addView(talkLevelGroup());
        TextView talkNote = new TextView(this);
        talkNote.setText("Quiet: short answers, no extra questions, a softer voice. Normal: as usual. Chatty: fuller answers "
                + "and a friendly follow-up. By voice: \"talk less\", \"talk normally\", \"be more chatty\".");
        root.addView(talkNote);

        root.addView(heading("Tone"));
        RadioGroup toneGroup = new RadioGroup(this);
        for (VoiceTone t : VoiceTone.values()) {
            RadioButton b = new RadioButton(this);
            b.setText(t.english);
            b.setId(View.generateViewId());
            b.setTag(t);
            b.setChecked(t == tone);
            toneGroup.addView(b);
        }
        toneGroup.setOnCheckedChangeListener((g, id) -> {
            View v = g.findViewById(id);
            if (v != null && v.getTag() instanceof VoiceTone) {
                tone = (VoiceTone) v.getTag();
                VoiceTones.setTone(this, tone);
            }
        });
        root.addView(toneGroup);

        root.addView(heading("English voice"));
        root.addView(genderGroup(true));
        root.addView(heading("Tamil voice"));
        root.addView(genderGroup(false));

        note = new TextView(this);
        note.setText("Only voices installed on the phone are used. If a voice is not labelled male or female, the pitch is "
                + "shifted instead. Speed and pitch you set by voice still apply on top of the tone.");
        note.setPadding(0, dp(12), 0, dp(12));
        root.addView(note);

        Button preview = new Button(this);
        preview.setText("Preview");
        preview.setOnClickListener(v -> preview());
        root.addView(preview);
        Button neural = new Button(this);
        neural.setText("Neural TTS voices (Tamil, English, Indian)");
        neural.setOnClickListener(v -> startActivity(new android.content.Intent(
                this, com.example.voiceassistant.features.tts.TtsVoicesActivity.class)));
        root.addView(neural);
        Button reset = new Button(this);
        reset.setText("Reset to normal");
        reset.setOnClickListener(v -> {
            VoiceTones.reset(this);
            ConfigManager.setTtsVoice(this, "");
            recreate();
        });
        root.addView(reset);
        setContentView(scroll);
    }

    private RadioGroup talkLevelGroup() {
        RadioGroup g = new RadioGroup(this);
        TalkLevel cur = TalkLevels.get(this);
        for (TalkLevel l : TalkLevel.values()) {
            RadioButton b = new RadioButton(this);
            b.setText(l.english);
            b.setId(View.generateViewId());
            b.setTag(l);
            b.setChecked(l == cur);
            g.addView(b);
        }
        g.setOnCheckedChangeListener((grp, id) -> {
            View v = grp.findViewById(id);
            if (v != null && v.getTag() instanceof TalkLevel) TalkLevels.set(this, (TalkLevel) v.getTag());
        });
        return g;
    }

    private RadioGroup genderGroup(boolean isEnglish) {
        RadioGroup g = new RadioGroup(this);
        VoicePick.Gender cur = isEnglish ? english : tamil;
        String[] labels = {"Automatic", "Male", "Female"};
        VoicePick.Gender[] vals = {VoicePick.Gender.UNKNOWN, VoicePick.Gender.MALE, VoicePick.Gender.FEMALE};
        for (int i = 0; i < 3; i++) {
            RadioButton b = new RadioButton(this);
            b.setText(labels[i]);
            b.setId(View.generateViewId());
            b.setTag(vals[i]);
            b.setChecked(vals[i] == cur);
            g.addView(b);
        }
        g.setOnCheckedChangeListener((grp, id) -> {
            View v = grp.findViewById(id);
            if (v == null || !(v.getTag() instanceof VoicePick.Gender)) return;
            VoicePick.Gender sel = (VoicePick.Gender) v.getTag();
            if (isEnglish) english = sel;
            else tamil = sel;
            VoiceTones.setGender(this, isEnglish ? "en" : "ta", sel);
            VoiceTones.setChosenVoice(this, isEnglish ? "en" : "ta", "");
            ConfigManager.setTtsVoice(this, "");
        });
        return g;
    }

    private void preview() {
        try {
            VoiceTones.setTone(this, tone);
            List<VoicePreview.Item> items = new ArrayList<>();
            items.add(new VoicePreview.Item(VoicePreview.sentence(tone.english.toLowerCase(Locale.ROOT), false),
                    new Locale("en", "IN"), null, tone, english));
            items.add(new VoicePreview.Item(VoicePreview.sentence(tone.tamil, true),
                    new Locale("ta", "IN"), null, tone, tamil));
            VoicePreview.run(this, items, null);
        } catch (RuntimeException e) {
            Log.w(TAG, "preview failed: " + e.getMessage());
        }
    }

    private TextView heading(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setPadding(0, dp(16), 0, dp(4));
        return t;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
