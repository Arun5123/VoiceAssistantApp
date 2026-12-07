package com.example.voiceassistant.features.tts;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.example.voiceassistant.utils.AudioFocusHelper;
import com.example.voiceassistant.features.voicetone.VoiceTones;

/**
 * Manages offline Sherpa-ONNX high-quality TTS voice packs (Tamil, English, Hindi, Kannada, Gujarati, Punjabi).
 */
public class TtsVoicesActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout listLayout;
    private TextView statusBanner;
    private final Runnable refreshTick = new Runnable() {
        @Override
        public void run() {
            renderVoices();
            if (TtsModelStore.isDownloading()) {
                main.postDelayed(this, 1000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Neural TTS voices");

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView intro = new TextView(this);
        intro.setText("Download high-quality offline voices for Tamil, English, and Indian languages. "
                + "Once downloaded, Jarvis uses them offline automatically and falls back to the phone TTS for other languages.");
        intro.setPadding(0, 0, 0, dp(12));
        root.addView(intro);

        CheckBox enabled = new CheckBox(this);
        enabled.setText("Use downloaded neural voices when available");
        enabled.setChecked(TtsModelStore.isEnabled(this));
        enabled.setOnCheckedChangeListener((btn, checked) -> TtsModelStore.setEnabled(this, checked));
        root.addView(enabled);

        statusBanner = new TextView(this);
        statusBanner.setPadding(0, dp(8), 0, dp(4));
        root.addView(statusBanner);

        listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);
        listLayout.setPadding(0, dp(12), 0, 0);
        root.addView(listLayout);

        setContentView(scroll);
        renderVoices();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderVoices();
        if (TtsModelStore.isDownloading()) main.postDelayed(refreshTick, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(refreshTick);
    }

    private void renderVoices() {
        listLayout.removeAllViews();
        String downloadingId = TtsModelStore.downloadingId();
        String err = TtsModelStore.lastError();
        if (downloadingId != null) {
            TtsVoice dv = TtsVoiceCatalog.byId(downloadingId);
            statusBanner.setText("Downloading " + (dv == null ? downloadingId : dv.label) + ": " + TtsDownload.percent() + "%");
        } else if (err != null && !err.isEmpty()) {
            statusBanner.setText("Last download error: " + err);
        } else {
            int n = TtsModelStore.installedVoices(this).size();
            statusBanner.setText(n == 0
                    ? "No neural voice downloaded yet. Tap Download on Tamil or English below."
                    : n + " neural voice(s) installed and ready.");
        }
        for (TtsVoice v : TtsVoiceCatalog.ALL) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, dp(10), 0, dp(10));

            boolean ready = TtsModelStore.isVoiceReady(this, v);
            boolean active = ready && v.id.equals(TtsModelStore.selectedVoiceId(this, v.lang));
            boolean downloadingThis = v.id.equals(downloadingId);

            TextView title = new TextView(this);
            title.setText(v.label + " (~" + v.approxMb() + " MB)");
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            card.addView(title);

            TextView status = new TextView(this);
            if (downloadingThis) {
                status.setText("Downloading... " + TtsDownload.percent() + "%");
            } else if (active) {
                status.setText("Installed and active for " + v.langName);
            } else if (ready) {
                status.setText("Installed");
            } else {
                status.setText("Not downloaded");
            }
            card.addView(status);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            if (!ready && !downloadingThis) {
                Button dl = new Button(this);
                dl.setText("Download");
                dl.setEnabled(downloadingId == null);
                dl.setOnClickListener(view -> {
                    TtsDownload.start(this, v);
                    main.postDelayed(refreshTick, 500);
                    renderVoices();
                });
                row.addView(dl);
            } else if (ready) {
                if (!active) {
                    Button use = new Button(this);
                    use.setText("Use");
                    use.setOnClickListener(view -> {
                        TtsModelStore.setEnabled(this, true);
                        TtsModelStore.setSelectedVoiceId(this, v.lang, v.id);
                        renderVoices();
                    });
                    row.addView(use);
                }
                Button test = new Button(this);
                test.setText("Test");
                test.setOnClickListener(view -> testVoice(v));
                row.addView(test);

                Button del = new Button(this);
                del.setText("Remove");
                del.setOnClickListener(view -> {
                    TtsModelStore.deleteVoice(this, v);
                    renderVoices();
                });
                row.addView(del);
            }
            if (row.getChildCount() > 0) card.addView(row);
            listLayout.addView(card);
        }
    }

    private void testVoice(TtsVoice v) {
        TtsModelStore.setEnabled(this, true);
        TtsModelStore.setSelectedVoiceId(this, v.lang, v.id);
        String sample;
        switch (v.lang) {
            case "ta": sample = "வணக்கம், நான் ஜார்விஸ். உங்கள் தமிழ் குரல் தயார்."; break;
            case "hi": sample = "नमस्ते, मैं जार्विस हूँ। आपकी आवाज़ तैयार है।"; break;
            case "kn": sample = "ನಮಸ್ಕಾರ, ನಾನು ಜಾರ್ವಿಸ್."; break;
            case "gu": sample = "નમસ્તે, હું જાર્વિસ છું."; break;
            case "pa": sample = "ਸਤ ਸ੍ਰੀ ਅਕਾਲ, ਮੈਂ ਜਾਰਵਿਸ ਹਾਂ।"; break;
            default: sample = "Hello, I am Jarvis. Your offline neural voice is ready."; break;
        }
        android.widget.Toast.makeText(this, "Playing sample: " + v.label, android.widget.Toast.LENGTH_SHORT).show();
        NeuralTtsEngine.speak(this, sample, v.lang, VoiceTones.rate(this), 1.0f,
                AudioFocusHelper.speechAttributes(false), new NeuralTtsEngine.Callback() {
                    @Override public void onStart() {}
                    @Override public void onDone() {}
                    @Override public void onError() {
                        statusBanner.setText("Playback failed for " + v.label + ".");
                    }
                });
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
