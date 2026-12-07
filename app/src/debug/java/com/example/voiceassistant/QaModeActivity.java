package com.example.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Debug builds only: the "QA mode" button (a second launcher icon, "Jarvis QA"). Keeps the screen on while charging for
 * 30 minutes, then switches itself off. It cannot unlock the phone.
 */
public class QaModeActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 96, 48, 48);
        TextView note = new TextView(this);
        note.setText("QA mode keeps the screen on while charging for 30 minutes, then stops by itself. It does not unlock the phone.");
        Button on = new Button(this);
        on.setText("QA mode ON (30 min)");
        Button off = new Button(this);
        off.setText("QA mode OFF");
        TextView state = new TextView(this);
        on.setOnClickListener(v -> {
            DebugQa.handle(this, new Intent().putExtra("qa", "on"));
            state.setText("Asked: see logcat tag JarvisDebug (refused if not charging).");
        });
        off.setOnClickListener(v -> {
            DebugQa.handle(this, new Intent().putExtra("qa", "off"));
            state.setText("QA mode off.");
        });
        box.addView(note);
        box.addView(on);
        box.addView(off);
        box.addView(state);
        setContentView(box);
    }
}
