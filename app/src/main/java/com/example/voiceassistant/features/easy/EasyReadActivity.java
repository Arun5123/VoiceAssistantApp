package com.example.voiceassistant.features.easy;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.example.voiceassistant.features.vision.OcrText;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.TextMatcher;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Read this to me and explain it": one huge button over the camera view. Reads the words on the paper,
 * medicine strip, note, bus board or price tag aloud, then says in two or three short sentences what it
 * means and what to do. Everything stays on the phone (CameraX + ML Kit); the on-device reader only
 * knows English letters, and says so when it finds none.
 */
public class EasyReadActivity extends AppCompatActivity {
    private static final String TAG = "EasyReadActivity";
    private static final String EXTRA_HINT = "com.example.voiceassistant.features.easy.HINT";
    private static final String EXTRA_TAMIL = "com.example.voiceassistant.features.easy.TAMIL";
    private static final int REQ_CAMERA = 7411;
    private static final int READ_CHARS = 500;

    public static Intent intent(Context ctx, PaperExplainer.Hint hint, boolean tamil) {
        return new Intent(ctx, EasyReadActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_HINT, hint.name())
                .putExtra(EXTRA_TAMIL, tamil);
    }

    private PaperExplainer.Hint hint = PaperExplainer.Hint.ANY;
    private boolean tamil;
    private PreviewView previewView;
    private TextView status, result;
    private Button bigButton, again;
    private ImageCapture imageCapture;
    private TextRecognizer recognizer;
    /** MemoryGuard name while the recognizer is loaded (the language model waits meanwhile). */
    private static final String OCR_IN_USE = "ocr-easyread";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private boolean busy;
    private String lastSpoken = "";
    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech;

    private String t(String ta, String en) {
        return tamil ? ta : en;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        readExtras(getIntent());
        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        com.example.voiceassistant.features.perf.MemoryGuard.inUse(OCR_IN_USE);
        buildUi();
        if (hasCamera()) startCamera();
        else ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        readExtras(intent);
        reset();
    }

    private void readExtras(Intent i) {
        try {
            String h = i.getStringExtra(EXTRA_HINT);
            if (h != null) hint = PaperExplainer.Hint.valueOf(h);
        } catch (IllegalArgumentException e) {
            hint = PaperExplainer.Hint.ANY;
        }
        tamil = i.getBooleanExtra(EXTRA_TAMIL, false);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private Button button(String label, int color) {
        Button bt = new Button(this);
        bt.setText(label);
        bt.setAllCaps(false);
        bt.setTextSize(26);
        bt.setTypeface(Typeface.DEFAULT_BOLD);
        bt.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(24));
        bt.setBackground(g);
        bt.setMinHeight(dp(88));
        return bt;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, new FrameLayout.LayoutParams(-1, -1));

        status = new TextView(this);
        status.setTextSize(24);
        status.setTextColor(Color.WHITE);
        status.setBackgroundColor(Color.parseColor("#B3000000"));
        status.setPadding(dp(16), dp(24), dp(16), dp(16));
        status.setText(t("பேப்பரை நேராகப் பிடியுங்கள். பிறகு பெரிய பொத்தானை அழுத்துங்கள்.", "Hold the paper steady. Then press the big button."));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(status, sp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(24));
        result = new TextView(this);
        result.setTextSize(22);
        result.setTextColor(Color.WHITE);
        result.setBackgroundColor(Color.parseColor("#CC000000"));
        result.setPadding(dp(16), dp(12), dp(16), dp(12));
        result.setVisibility(View.GONE);
        bottom.addView(result, new LinearLayout.LayoutParams(-1, -2));
        bigButton = button(t("படித்துச் சொல்", "Read it to me"), Color.parseColor("#2E7D32"));
        bigButton.setOnClickListener(v -> capture());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(110));
        bp.topMargin = dp(8);
        bottom.addView(bigButton, bp);
        again = button(t("மறுபடி சொல்", "Say it again"), Color.parseColor("#1565C0"));
        again.setOnClickListener(v -> speak(lastSpoken));
        again.setVisibility(View.GONE);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, dp(88));
        ap.topMargin = dp(8);
        bottom.addView(again, ap);
        Button close = button(t("மூடு", "Close"), Color.parseColor("#616161"));
        close.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, dp(72));
        cp.topMargin = dp(8);
        bottom.addView(close, cp);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
    }

    private boolean hasCamera() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, @NonNull String[] perms, @NonNull int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_CAMERA) return;
        if (hasCamera()) {
            startCamera();
            return;
        }
        String msg = t("கேமரா அனுமதி இல்லாமல் என்னால் பார்க்க முடியாது. அமைப்புகளில் கேமராவுக்கு அனுமதி கொடுங்கள்.", "I need the camera permission to see. Please allow the camera in the phone settings.");
        status.setText(msg);
        bigButton.setVisibility(View.GONE);
        speak(msg);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageCapture capture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setResolutionSelector(new ResolutionSelector.Builder().setResolutionStrategy(
                                new ResolutionStrategy(new Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                        .build();
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture);
                imageCapture = capture;
                String hello = t("தயார். பேப்பரை நேராகப் பிடித்து, பெரிய பச்சை பொத்தானை அழுத்துங்கள்.", "Ready. Hold the paper steady and press the big green button.");
                speak(hello);
            } catch (Exception e) {
                Log.w(TAG, "Camera failed", e);
                String msg = t("கேமராவைத் திறக்க முடியவில்லை.", "I could not open the camera.");
                status.setText(msg);
                speak(msg);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void reset() {
        busy = false;
        result.setVisibility(View.GONE);
        again.setVisibility(View.GONE);
        bigButton.setEnabled(true);
        status.setText(t("பேப்பரை நேராகப் பிடியுங்கள். பிறகு பெரிய பொத்தானை அழுத்துங்கள்.", "Hold the paper steady. Then press the big button."));
    }

    private void capture() {
        if (busy || imageCapture == null) return;
        busy = true;
        bigButton.setEnabled(false);
        status.setText(t("படிக்கிறேன்... கொஞ்சம் பொறுங்கள்.", "Reading... please wait."));
        imageCapture.takePicture(worker, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                InputImage input = null;
                try {
                    input = InputImage.fromBitmap(image.toBitmap(), image.getImageInfo().getRotationDegrees());
                } catch (RuntimeException | OutOfMemoryError e) {
                    Log.w(TAG, "Couldn't convert the photo", e);
                } finally {
                    image.close();
                }
                InputImage chosen = input;
                runOnUiThread(() -> recognize(chosen));
            }

            @Override
            public void onError(@NonNull ImageCaptureException e) {
                Log.w(TAG, "Photo failed", e);
                runOnUiThread(() -> noText());
            }
        });
    }

    private void recognize(InputImage image) {
        if (isFinishing() || isDestroyed()) return;
        if (image == null) {
            noText();
            return;
        }
        recognizer.process(image)
                .addOnSuccessListener(this::onText)
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Text recognition failed", e);
                    if (!isFinishing() && !isDestroyed()) noText();
                });
    }

    private void onText(Text text) {
        if (isFinishing() || isDestroyed()) return;
        List<List<String>> blocks = new ArrayList<>();
        float confSum = 0f;
        int confLines = 0;
        for (Text.TextBlock block : text.getTextBlocks()) {
            List<String> lines = new ArrayList<>();
            for (Text.Line line : block.getLines()) {
                lines.add(line.getText());
                float c = line.getConfidence();
                if (c > 0f) {
                    confSum += c;
                    confLines++;
                }
            }
            blocks.add(lines);
        }
        String cleaned = OcrText.clean(blocks);
        // Batch 12 (decision 19): empty, mostly non-Latin (Tamil), garbled or low-confidence readings are never explained or guessed at.
        OcrText.Reading reading = OcrText.assess(cleaned, confLines == 0 ? -1f : confSum / confLines);
        String honest = OcrText.unreadable(reading, tamil, hint == PaperExplainer.Hint.MEDICINE);
        if (honest != null) {
            cannotRead(honest);
            return;
        }
        String explained = EasyFeature.explainText(cleaned, hint, LocalDate.now(), tamil);
        String note = OcrText.partialNote(reading, tamil);
        if (!note.isEmpty()) explained = explained + " " + note;
        String said = OcrText.speakable(cleaned, READ_CHARS);
        String spoken = t("இதில் இருப்பது: ", "It says: ") + said + " ... " + explained;
        busy = false;
        bigButton.setEnabled(true);
        bigButton.setText(t("வேறொன்றைப் படி", "Read another"));
        status.setText(t("இதோ சொல்கிறேன்.", "Here is what it means."));
        result.setText(explained);
        result.setVisibility(View.VISIBLE);
        again.setVisibility(View.VISIBLE);
        speak(spoken);
    }

    private void noText() {
        cannotRead(OcrText.unreadable(OcrText.Reading.EMPTY, tamil, hint == PaperExplainer.Hint.MEDICINE));
    }

    /** The honest answer, shown and spoken: nothing is read out and nothing is guessed. */
    private void cannotRead(String msg) {
        busy = false;
        bigButton.setEnabled(true);
        status.setText(msg);
        speak(msg);
    }

    // ---------------------------------------------------------------- speech

    private void speak(String text) {
        if (text == null || text.isEmpty()) return;
        lastSpoken = text;
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.announce(text);
            return;
        }
        if (tts == null) {
            pendingSpeech = text;
            tts = new TextToSpeech(getApplicationContext(), s -> {
                ttsReady = s == TextToSpeech.SUCCESS;
                if (ttsReady && pendingSpeech != null) {
                    String p = pendingSpeech;
                    pendingSpeech = null;
                    speakOwn(p);
                }
            });
            return;
        }
        if (ttsReady) speakOwn(text);
        else pendingSpeech = text;
    }

    private void speakOwn(String text) {
        Locale locale = TextMatcher.isMostlyTamil(text) ? new Locale("ta", "IN") : new Locale("en", "IN");
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.ENGLISH);
        // Batch 14 voicetone: the owner's tone and voice, with this screen's slower base speed.
        com.example.voiceassistant.features.voicetone.VoiceTones.apply(getApplicationContext(), tts, locale);
        tts.setSpeechRate(com.example.voiceassistant.features.voicetone.VoiceTone.effectiveRate(0.85f,
                com.example.voiceassistant.features.voicetone.VoiceTones.tone(getApplicationContext())));
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "easy");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
        if (recognizer != null) {
            recognizer.close();
            com.example.voiceassistant.features.perf.MemoryGuard.doneWith(OCR_IN_USE);
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}
