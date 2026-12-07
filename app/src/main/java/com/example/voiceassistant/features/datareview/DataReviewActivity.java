package com.example.voiceassistant.features.datareview;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.utils.ConfigManager;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Settings > "What Jarvis remembers": every store with what it keeps and a delete button per item and per store, plus
 * "Delete everything". Every delete asks first. Views built in code (no layout file).
 */
public class DataReviewActivity extends AppCompatActivity {
    private static final int MAX_ROWS = 40;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private LinearLayout list;

    private boolean ta() {
        try {
            return ConfigManager.isTamilReplies(this);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private String t(String tamil, String english) {
        return ta() ? tamil : english;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(t("Jarvis நினைவில் வைத்திருப்பவை", "What Jarvis remembers"));
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        list.setPadding(pad, pad, pad, pad);
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        reload();
    }

    @Override
    protected void onDestroy() {
        work.shutdownNow();
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void reload() {
        work.execute(() -> {
            Map<DataStore, List<DataItem>> all;
            try {
                all = DataReview.everything(getApplicationContext());
            } catch (RuntimeException e) {
                all = Collections.emptyMap();
            }
            final Map<DataStore, List<DataItem>> data = all;
            runOnUiThread(() -> {
                if (!isFinishing()) show(data);
            });
        });
    }

    private TextView text(String s, float sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        if (bold) v.setTypeface(v.getTypeface(), android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(6), 0, dp(6));
        return v;
    }

    private Button button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private void show(Map<DataStore, List<DataItem>> data) {
        list.removeAllViews();
        list.addView(text(t("அழிக்கும் முன் ஒவ்வொரு முறையும் கேட்பேன். குரலிலும் சொல்லலாம்: \"forget\" மற்றும் என்ன.",
                "Jarvis asks before every delete. You can also say \"forget\" and what, or \"what do you remember about me\"."), 15, false));
        if (data.isEmpty()) {
            list.addView(text(t("இப்போது எதுவும் வைக்கப்படவில்லை.", "Nothing is kept right now."), 17, true));
            return;
        }
        for (Map.Entry<DataStore, List<DataItem>> e : data.entrySet()) {
            DataStore store = e.getKey();
            List<DataItem> items = e.getValue();
            list.addView(text(store.title(ta()) + " (" + items.size() + ")", 18, true));
            for (int i = 0; i < items.size() && i < MAX_ROWS; i++) {
                DataItem item = items.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                TextView label = text(item.text, 15, false);
                row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(button(t("அழி", "Delete"), v -> ask(t("இதை அழிக்கட்டுமா?\n", "Delete this?\n") + item.text,
                        () -> store.forget(getApplicationContext(), Collections.singletonList(item)))));
                list.addView(row);
            }
            if (items.size() > MAX_ROWS) list.addView(text(t("இன்னும் " + (items.size() - MAX_ROWS), "and " + (items.size() - MAX_ROWS) + " more"), 14, false));
            list.addView(button(t(store.title(true) + " அனைத்தையும் அழி", "Delete all " + store.title(false)),
                    v -> ask(t(store.title(true) + " அனைத்தையும் (" + items.size() + ") அழிக்கட்டுமா?", "Delete all " + items.size() + " " + store.title(false) + "?"),
                            () -> store.forgetAll(getApplicationContext()))));
        }
        list.addView(button(t("எல்லாவற்றையும் அழி", "Delete everything Jarvis keeps about me"), v ->
                ask(t("எல்லாவற்றையும் அழிக்கட்டுமா? திரும்பப் பெற முடியாது.", "Delete everything Jarvis keeps about you? This can't be undone."),
                        () -> DataReview.forgetEverything(getApplicationContext()))));
    }

    private void ask(String question, Runnable delete) {
        new AlertDialog.Builder(this)
                .setMessage(question)
                .setPositiveButton(t("அழி", "Delete"), (d, w) -> work.execute(() -> {
                    try {
                        delete.run();
                    } catch (RuntimeException ignored) {
                        // the list shows what is really left
                    }
                    reload();
                }))
                .setNegativeButton(t("வேண்டாம்", "Cancel"), null)
                .show();
    }
}
