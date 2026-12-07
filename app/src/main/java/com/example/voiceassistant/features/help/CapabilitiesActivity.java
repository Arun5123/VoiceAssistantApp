package com.example.voiceassistant.features.help;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.features.FeatureExamples;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.List;

/** "What I can do": areas with example phrases built from FeatureExamples at runtime; tap a phrase to run it as if spoken. */
public class CapabilitiesActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;

    public static Intent intent(Context c) {
        return new Intent(c, CapabilitiesActivity.class);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean ta = ConfigManager.isTamilReplies(this);
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ContextCompat.getColor(this, R.color.surface_dark));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad * 2);
        scroll.addView(col);

        col.addView(text(ta ? "நான் என்ன செய்வேன்" : "What I can do", 24, R.color.text_primary_dark, true));
        col.addView(text(ta ? "ஒரு சொற்றொடரைத் தட்டினால் நீங்கள் சொன்னது போல் இயங்கும்."
                : "Tap any phrase and I will do it, as if you had said it.", 14, R.color.text_secondary_dark, false));

        List<HelpAreas.Group> groups = HelpAreas.build(FeatureExamples.owners(), FeatureExamples::examples, 6);
        for (HelpAreas.Group g : groups) {
            TextView head = text(g.area.icon + "  " + g.area.title(ta), 18, R.color.colorAccent, true);
            ((LinearLayout.LayoutParams) head.getLayoutParams()).topMargin = pad;
            col.addView(head);
            col.addView(text(g.area.desc(ta), 13, R.color.text_secondary_dark, false));
            for (String phrase : g.phrases) {
                TextView chip = text("“" + phrase + "”", 15, R.color.text_primary_dark, false);
                chip.setBackgroundResource(R.drawable.chip_bg);
                chip.setMinHeight(Math.round(48 * d));
                chip.setGravity(Gravity.CENTER_VERTICAL);
                ((LinearLayout.LayoutParams) chip.getLayoutParams()).topMargin = Math.round(6 * d);
                chip.setOnClickListener(v -> run(phrase));
                col.addView(chip);
            }
        }
        setContentView(scroll);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(ContextCompat.getColor(this, color));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(4 * getResources().getDisplayMetrics().density);
        t.setLayoutParams(lp);
        return t;
    }

    /** Same path as the quick tiles: send the text to the running assistant, or wake it and retry for a few seconds. */
    private void run(String command) {
        if (pending != null) handler.removeCallbacks(pending);
        pending = null;
        if (!VoiceAssistantService.submitText(command)) {
            VoiceAssistantService.start(this, null);
            Toast.makeText(this, R.string.quick_starting, Toast.LENGTH_SHORT).show();
            final int[] tries = {0};
            pending = new Runnable() {
                @Override
                public void run() {
                    if (VoiceAssistantService.submitText(command) || ++tries[0] >= 10) {
                        pending = null;
                        return;
                    }
                    handler.postDelayed(this, 500);
                }
            };
            handler.postDelayed(pending, 500);
        }
        // The answer shows in the chat on the main screen.
        Intent main = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(main);
        finish();
    }
}
