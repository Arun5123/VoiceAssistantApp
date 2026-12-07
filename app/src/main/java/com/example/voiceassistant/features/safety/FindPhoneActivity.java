package com.example.voiceassistant.features.safety;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.utils.ConfigManager;

/** Full-screen "phone found" page shown over the lock screen while the find-my-phone tone rings. */
public class FindPhoneActivity extends AppCompatActivity {
    private final Runnable closer = this::finish;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        boolean ta = ConfigManager.isTamilReplies(this);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#B71C1C"));
        int pad = (int) (24 * d);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(ta ? "நான் இங்கே இருக்கிறேன்!" : "Here I am!");
        title.setTextColor(Color.WHITE);
        title.setTextSize(34);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView body = new TextView(this);
        body.setText(ta ? "யாரோ SMS-ல் \"ஃபோனைக் கண்டுபிடி\" குறியீட்டை அனுப்பியதால் Jarvis ஒலிக்கிறது."
                : "Jarvis is ringing because someone sent the find-my-phone code by SMS.");
        body.setTextColor(Color.WHITE);
        body.setTextSize(17);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, (int) (16 * d), 0, (int) (32 * d));
        root.addView(body);

        Button stop = new Button(this);
        stop.setText(ta ? "கிடைத்துவிட்டது - ஒலியை நிறுத்து" : "Found it - stop ringing");
        stop.setTextSize(18);
        stop.setOnClickListener(v -> {
            PhoneRinger.stop();
            finish();
        });
        root.addView(stop, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                (int) (64 * d)));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!PhoneRinger.isRinging()) {
            finish();
            return;
        }
        PhoneRinger.setOnStopped(closer);
    }

    @Override
    protected void onDestroy() {
        PhoneRinger.clearOnStopped(closer);
        super.onDestroy();
    }
}
