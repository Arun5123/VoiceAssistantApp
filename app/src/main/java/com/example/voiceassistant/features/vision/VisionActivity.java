package com.example.voiceassistant.features.vision;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.TextMatcher;
import com.google.android.gms.tasks.Tasks;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Camera screen built in code: live QR/barcode scanning, or freeze-a-frame text reading and
 * English-to-Tamil sign translation. Everything runs on the phone (CameraX + ML Kit).
 */
public class VisionActivity extends AppCompatActivity {
    private static final String TAG = "VisionActivity";
    private static final String EXTRA_MODE = "com.example.voiceassistant.features.vision.MODE";
    private static final String EXTRA_TAMIL = "com.example.voiceassistant.features.vision.TAMIL";
    private static final int REQ_CAMERA = 7301;

    private static final int BG = Color.parseColor("#E6121418");
    private static final int ACCENT = Color.parseColor("#4F8EF7");

    public static Intent intent(Context ctx, VisionCommand.Mode mode, boolean tamil) {
        return new Intent(ctx, VisionActivity.class)
                .putExtra(EXTRA_MODE, mode.name())
                .putExtra(EXTRA_TAMIL, tamil)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    private VisionCommand.Mode mode = VisionCommand.Mode.CODES;
    private boolean tamil;

    private PreviewView previewView;
    private ImageView frozen;
    private TextView hint;
    private TextView result;
    private ScrollView resultScroll;
    private LinearLayout actions;
    private Button captureButton;
    private final List<Button> modeButtons = new ArrayList<>();

    private ExecutorService worker;
    private BarcodeScanner scanner;
    private TextRecognizer recognizer;
    /** MemoryGuard name while the recognizer is loaded (the language model waits meanwhile). */
    private static final String OCR_IN_USE = "ocr-camera";
    private ImageCapture imageCapture;
    private boolean cameraStarted;
    /** Pauses live scanning while a result is on screen. */
    private volatile boolean paused;
    private boolean busy;
    private String lastSpoken = "";
    private String lastCopyable = "";

    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().hide();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        readExtras(getIntent());
        worker = Executors.newSingleThreadExecutor();
        buildUi();
        applyMode(mode, false);
        if (hasCamera()) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // A second voice command while the screen is open just switches mode.
        readExtras(intent);
        unfreeze();
        applyMode(mode, false);
    }

    private void readExtras(Intent intent) {
        try {
            String m = intent.getStringExtra(EXTRA_MODE);
            if (m != null) mode = VisionCommand.Mode.valueOf(m);
        } catch (IllegalArgumentException ignored) {
            mode = VisionCommand.Mode.CODES;
        }
        tamil = intent.getBooleanExtra(EXTRA_TAMIL, tamil);
    }

    // ---------------------------------------------------------------- UI

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        previewView = new PreviewView(this);
        // COMPATIBLE (TextureView) so getBitmap() can freeze the frame the user saw.
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(previewView, match());

        frozen = new ImageView(this);
        frozen.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frozen.setVisibility(View.GONE);
        root.addView(frozen, match());

        // Top bar: mode chips + close.
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(BG);
        top.setPadding(dp(8), dp(8), dp(8), dp(8));
        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chipsScroll.addView(chips);
        addModeChip(chips, "Codes", VisionCommand.Mode.CODES);
        addModeChip(chips, "Read text", VisionCommand.Mode.TEXT);
        addModeChip(chips, "Translate", VisionCommand.Mode.TRANSLATE);
        top.addView(chipsScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = button("Close", false);
        close.setOnClickListener(v -> finish());
        top.addView(close);
        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(top, topLp);

        // Bottom panel: hint, result, action buttons, capture button.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(BG);
        bottom.setPadding(dp(16), dp(12), dp(16), dp(16));

        hint = text(15, Color.parseColor("#C8CDD6"));
        bottom.addView(hint);

        resultScroll = new ScrollView(this);
        result = text(17, Color.WHITE);
        result.setTextIsSelectable(true);
        resultScroll.addView(result);
        resultScroll.setVisibility(View.GONE);
        bottom.addView(resultScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170)));

        HorizontalScrollView actionsScroll = new HorizontalScrollView(this);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actionsScroll.addView(actions);
        bottom.addView(actionsScroll);

        captureButton = button("Read", true);
        captureButton.setTextSize(18);
        captureButton.setOnClickListener(v -> capture());
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        capLp.topMargin = dp(8);
        bottom.addView(captureButton, capLp);

        root.addView(bottom, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // targetSdk 35 draws edge-to-edge: keep the bars clear of the status and navigation bars.
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            top.setPadding(dp(8) + bars.left, dp(8) + bars.top, dp(8) + bars.right, dp(8));
            bottom.setPadding(dp(16) + bars.left, dp(12), dp(16) + bars.right, dp(16) + bars.bottom);
            return insets;
        });
        setContentView(root);
    }

    private void addModeChip(LinearLayout chips, String label, VisionCommand.Mode m) {
        Button b = button(label, false);
        b.setTag(m);
        b.setOnClickListener(v -> {
            if (busy) return;
            unfreeze();
            applyMode(m, true);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        chips.addView(b, lp);
        modeButtons.add(b);
    }

    private void applyMode(VisionCommand.Mode m, boolean announce) {
        mode = m;
        for (Button b : modeButtons) {
            VisionCommand.Mode bm = (VisionCommand.Mode) b.getTag();
            boolean on = bm == m || (bm == VisionCommand.Mode.TEXT && m == VisionCommand.Mode.DOCUMENT);
            style(b, on);
        }
        clearResult();
        paused = false;
        String h;
        switch (m) {
            case CODES:
                h = t("QR குறியீடு அல்லது பார்கோடை சட்டத்துக்குள் காட்டுங்கள்.", "Point the camera at a QR code or barcode.");
                captureButton.setVisibility(View.GONE);
                break;
            case TRANSLATE:
                h = t("ஆங்கில பலகையை நோக்கி காட்டி Translate அழுத்துங்கள்.", "Point at the English sign and tap Translate.");
                captureButton.setText("Translate");
                captureButton.setVisibility(View.VISIBLE);
                break;
            case DOCUMENT:
                h = t("பக்கம் முழுவதும் தெரியும்படி நிலையாகப் பிடித்து Read அழுத்துங்கள்.", "Fit the whole page in view, hold steady and tap Read.");
                captureButton.setText("Read");
                captureButton.setVisibility(View.VISIBLE);
                break;
            default:
                h = t("எழுத்துகளை நோக்கி காட்டி Read அழுத்துங்கள்.", "Point at the text and tap Read.");
                captureButton.setText("Read");
                captureButton.setVisibility(View.VISIBLE);
                break;
        }
        hint.setText(h);
        if (announce) speak(h);
    }

    private void clearResult() {
        result.setText("");
        resultScroll.setVisibility(View.GONE);
        actions.removeAllViews();
        lastCopyable = "";
    }

    private void showResult(String text) {
        result.setText(text);
        resultScroll.setVisibility(View.VISIBLE);
        resultScroll.scrollTo(0, 0);
    }

    private void addAction(String label, View.OnClickListener l) {
        Button b = button(label, true);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        lp.topMargin = dp(8);
        actions.addView(b, lp);
    }

    // ---------------------------------------------------------------- camera

    private boolean hasCamera() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_CAMERA) return;
        if (hasCamera()) {
            startCamera();
            return;
        }
        String msg = t("கேமரா அனுமதி இல்லாமல் என்னால் பார்க்க முடியாது. Allow camera அழுத்தி அனுமதியுங்கள்.",
                "I need camera permission to see. Tap Allow camera, then choose Allow.");
        hint.setText(msg);
        captureButton.setVisibility(View.GONE);
        clearResult();
        addAction("Allow camera", v -> {
            if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            } else {
                // "Don't ask again" was chosen: only the app's settings page can grant it now.
                safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            }
        });
        speak(msg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Back from the app-settings page with the permission granted.
        if (!cameraStarted && hasCamera()) {
            applyMode(mode, false);
            startCamera();
        }
    }

    private void startCamera() {
        if (cameraStarted) return;
        cameraStarted = true;
        if (scanner == null) scanner = BarcodeScanning.getClient();
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            com.example.voiceassistant.features.perf.MemoryGuard.inUse(OCR_IN_USE);
        }

        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (isFinishing() || isDestroyed()) return;
            try {
                bind(future.get());
            } catch (Exception e) {
                Log.e(TAG, "Camera unavailable", e);
                cameraStarted = false;
                fail(t("மன்னிக்கவும், கேமராவைத் திறக்க முடியவில்லை. வேறு ஆப் பயன்படுத்துகிறதா என்று பாருங்கள்.",
                        "Sorry, I couldn't open the camera. Another app may be using it."));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bind(ProcessCameraProvider provider) {
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setResolutionSelector(resolution(1280, 720))
                .build();
        analysis.setAnalyzer(worker, this::analyze);

        ImageCapture capture = new ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setResolutionSelector(resolution(1920, 1080))
                .build();

        provider.unbindAll();
        try {
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture);
            imageCapture = capture;
        } catch (IllegalArgumentException e) {
            // Some budget cameras can't run three streams; text capture then uses the preview frame.
            Log.w(TAG, "Preview+analysis+capture not supported, dropping capture", e);
            provider.unbindAll();
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
            imageCapture = null;
        }
    }

    private static ResolutionSelector resolution(int w, int h) {
        return new ResolutionSelector.Builder()
                .setResolutionStrategy(new ResolutionStrategy(new Size(w, h),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build();
    }

    /** Live analysis (worker thread): only scans for codes; text waits for the user's tap. */
    private void analyze(ImageProxy proxy) {
        if (mode != VisionCommand.Mode.CODES || paused || scanner == null) {
            proxy.close();
            return;
        }
        Bitmap bitmap;
        int rotation;
        try {
            bitmap = proxy.toBitmap();
            rotation = proxy.getImageInfo().getRotationDegrees();
        } catch (RuntimeException e) {
            proxy.close();
            return;
        }
        // Closing before ML Kit runs lets CameraX reuse the buffer straight away.
        proxy.close();
        try {
            // Blocking here is fine: KEEP_ONLY_LATEST drops frames that arrive meanwhile.
            List<Barcode> codes = Tasks.await(scanner.process(InputImage.fromBitmap(bitmap, rotation)));
            if (codes == null || codes.isEmpty() || paused || mode != VisionCommand.Mode.CODES) return;
            String raw = null;
            for (Barcode b : codes) {
                if (b.getRawValue() != null && !b.getRawValue().trim().isEmpty()) {
                    raw = b.getRawValue();
                    break;
                }
            }
            if (raw == null) return;
            paused = true;
            String found = raw;
            runOnUiThread(() -> onCode(found));
        } catch (Exception e) {
            Log.w(TAG, "Barcode scan failed", e);
        }
    }

    // ---------------------------------------------------------------- codes

    private void onCode(String raw) {
        if (isFinishing() || mode != VisionCommand.Mode.CODES) return;
        ScannedCode code = ScannedCode.parse(raw);
        clearResult();
        showResult(code.display());
        hint.setText(t("குறியீடு கிடைத்தது.", "Code found."));
        lastCopyable = code.kind == ScannedCode.Kind.WIFI ? code.get("password") : code.raw;

        switch (code.kind) {
            case URL:
                addAction("Open", v -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(code.get("url")))));
                break;
            case UPI:
                // Hands the payment link to the user's UPI app, where they review and approve it themselves.
                addAction("Pay with UPI app", v -> safeStart(Intent.createChooser(
                        new Intent(Intent.ACTION_VIEW, Uri.parse(code.raw)), "Pay with")));
                break;
            case WIFI:
                if (!code.get("password").isEmpty()) addAction("Copy password", v -> copy(code.get("password")));
                addAction("Wi-Fi settings", v -> safeStart(new Intent(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS)));
                break;
            case CONTACT:
                addAction("Save contact", v -> saveContact(code));
                break;
            case PHONE:
                // ACTION_DIAL only fills in the dialer; the user presses call.
                addAction("Open in dialer", v -> safeStart(new Intent(Intent.ACTION_DIAL,
                        Uri.parse("tel:" + code.get("number").replaceAll("[^0-9+]", "")))));
                break;
            case EMAIL:
                addAction("Write email", v -> safeStart(new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("mailto:" + code.get("email")))));
                break;
            case SMS:
                addAction("Open in messages", v -> safeStart(new Intent(Intent.ACTION_SENDTO,
                        Uri.parse("smsto:" + code.get("number"))).putExtra("sms_body", code.get("body"))));
                break;
            case GEO:
                addAction("Open", v -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse(code.raw))));
                break;
            case PRODUCT:
                addAction("Search the web", v -> safeStart(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=" + Uri.encode(code.get("number"))))));
                break;
            default:
                if (code.raw.matches("(?i)^[a-z0-9-]+(\\.[a-z0-9-]+)+(/\\S*)?$")) {
                    addAction("Open", v -> safeStart(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + code.raw))));
                }
                break;
        }
        addAction("Copy", v -> copy(lastCopyable.isEmpty() ? code.raw : lastCopyable));
        addAction("Scan again", v -> applyMode(VisionCommand.Mode.CODES, false));
        speak(code.speech(tamil));
    }

    private void saveContact(ScannedCode code) {
        Intent i = new Intent(ContactsContract.Intents.Insert.ACTION)
                .setType(ContactsContract.RawContacts.CONTENT_TYPE);
        if (!code.get("name").isEmpty()) i.putExtra(ContactsContract.Intents.Insert.NAME, code.get("name"));
        if (!code.get("phone").isEmpty()) i.putExtra(ContactsContract.Intents.Insert.PHONE, code.get("phone"));
        if (!code.get("email").isEmpty()) i.putExtra(ContactsContract.Intents.Insert.EMAIL, code.get("email"));
        if (!code.get("org").isEmpty()) i.putExtra(ContactsContract.Intents.Insert.COMPANY, code.get("org"));
        safeStart(i);
    }

    // ---------------------------------------------------------------- text

    private void capture() {
        if (busy || !cameraStarted || mode == VisionCommand.Mode.CODES) return;
        busy = true;
        paused = true;
        Bitmap still = previewView.getBitmap();
        if (still != null) {
            frozen.setImageBitmap(still);
            frozen.setVisibility(View.VISIBLE);
        }
        clearResult();
        captureButton.setEnabled(false);
        hint.setText(t("படிக்கிறேன்…", "Reading…"));

        if (imageCapture == null) {
            recognize(still == null ? null : InputImage.fromBitmap(still, 0));
            return;
        }
        imageCapture.takePicture(worker, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                InputImage input = null;
                try {
                    input = InputImage.fromBitmap(image.toBitmap(), image.getImageInfo().getRotationDegrees());
                } catch (RuntimeException | OutOfMemoryError e) {
                    Log.w(TAG, "Couldn't convert the photo, using the preview frame", e);
                } finally {
                    image.close();
                }
                InputImage chosen = input != null ? input : (still == null ? null : InputImage.fromBitmap(still, 0));
                runOnUiThread(() -> recognize(chosen));
            }

            @Override
            public void onError(@NonNull ImageCaptureException e) {
                Log.w(TAG, "Photo failed, using the preview frame", e);
                runOnUiThread(() -> recognize(still == null ? null : InputImage.fromBitmap(still, 0)));
            }
        });
    }

    private void recognize(InputImage image) {
        // !busy: the user switched mode (or a new voice command came in) while the photo was taken.
        if (isFinishing() || isDestroyed() || !busy) return;
        if (image == null || recognizer == null) {
            noText();
            return;
        }
        recognizer.process(image)
                .addOnSuccessListener(text -> {
                    if (busy) onText(text);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Text recognition failed", e);
                    if (busy && !isFinishing() && !isDestroyed()) noText();
                });
    }

    private void onText(Text text) {
        if (isFinishing() || isDestroyed()) return;
        List<List<String>> blocks = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            List<String> lines = new ArrayList<>();
            for (Text.Line line : block.getLines()) lines.add(line.getText());
            blocks.add(lines);
        }
        String cleaned = OcrText.clean(blocks);
        if (!OcrText.hasText(cleaned)) {
            noText();
            return;
        }
        lastCopyable = cleaned;
        if (mode == VisionCommand.Mode.TRANSLATE) {
            translate(cleaned);
            return;
        }
        done(cleaned);
        boolean cut = OcrText.isTruncated(cleaned, OcrText.MAX_SPOKEN);
        speak(OcrText.speakable(cleaned, OcrText.MAX_SPOKEN)
                + (cut ? t(" மீதி திரையில் உள்ளது.", " The rest is on the screen.") : ""));
    }

    private void translate(String english) {
        hint.setText(t("தமிழில் மொழிபெயர்க்கிறேன்…", "Translating to Tamil…"));
        String input = english.length() > OcrText.MAX_TRANSLATE
                ? OcrText.speakable(english, OcrText.MAX_TRANSLATE) : english;
        LanguageTools.translate(input, true, (tamilText, ok) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || !busy || mode != VisionCommand.Mode.TRANSLATE) return;
            if (ok && TextMatcher.isMostlyTamil(tamilText)) {
                lastCopyable = tamilText;
                done(tamilText + "\n\n— English —\n" + english);
                speak(OcrText.speakable(OcrText.clean(tamilText), OcrText.MAX_SPOKEN));
            } else {
                done(english);
                // The Tamil pack downloads on first use; until then read the English rather than nothing.
                speak(t("மன்னிக்கவும், இப்போது மொழிபெயர்க்க முடியவில்லை. தமிழ் மொழித் தொகுப்பு இன்னும் பதிவிறங்கிக்கொண்டிருக்கலாம். ஆங்கிலத்தில் இருப்பது: ",
                        "Sorry, I couldn't translate it right now; the Tamil language pack may still be downloading. In English it says: ")
                        + OcrText.speakable(english, OcrText.MAX_SPOKEN));
            }
        }));
    }

    private void done(String shown) {
        busy = false;
        captureButton.setEnabled(true);
        hint.setText(t("இதோ கிடைத்தது.", "Here's what I found."));
        showResult(shown);
        actions.removeAllViews();
        addAction("Read again", v -> speak(lastSpoken));
        addAction("Copy", v -> copy(lastCopyable));
        addAction(mode == VisionCommand.Mode.TRANSLATE ? "Translate another" : "Read another", v -> {
            unfreeze();
            applyMode(mode, false);
        });
    }

    private void noText() {
        busy = false;
        captureButton.setEnabled(true);
        unfreeze();
        String msg = t("எந்த ஆங்கில எழுத்தும் தெரியவில்லை. அருகில் கொண்டு வந்து, நிலையாகப் பிடித்து மீண்டும் முயற்சிக்கவும். தமிழ் எழுத்துகளை என்னால் இன்னும் படிக்க முடியாது.",
                "I couldn't find any English text. Move a little closer, hold steady and try again. I can't read Tamil script yet.");
        hint.setText(msg);
        speak(msg);
    }

    private void unfreeze() {
        busy = false;
        frozen.setImageDrawable(null);
        frozen.setVisibility(View.GONE);
        if (captureButton != null) captureButton.setEnabled(true);
        paused = false;
    }

    private void fail(String msg) {
        hint.setText(msg);
        captureButton.setVisibility(View.GONE);
        speak(msg);
    }

    // ---------------------------------------------------------------- speech & helpers

    /** Speaks through Jarvis when it's running (one voice, and it won't hear itself); otherwise with our own TTS. */
    private void speak(String text) {
        if (text == null || text.isEmpty()) return;
        lastSpoken = text;
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.announce(text);
            return;
        }
        if (tts == null) {
            pendingSpeech = text;
            tts = new TextToSpeech(getApplicationContext(), status -> {
                ttsReady = status == TextToSpeech.SUCCESS;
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
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "vision");
    }

    private void copy(String text) {
        if (text == null || text.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Jarvis", text));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void safeStart(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, t("இதைத் திறக்க ஆப் எதுவும் இல்லை.", "No app can open this."), Toast.LENGTH_SHORT).show();
        }
    }

    private String t(String ta, String en) {
        return tamil ? ta : en;
    }

    private TextView text(int sp, int color) {
        TextView tv = new TextView(this);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setLineSpacing(0, 1.15f);
        return tv;
    }

    private Button button(String label, boolean filled) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(14), 0, dp(14), 0);
        style(b, filled);
        return b;
    }

    private void style(Button b, boolean filled) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        if (filled) {
            bg.setColor(ACCENT);
            b.setTextColor(Color.WHITE);
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(dp(1), Color.parseColor("#80FFFFFF"));
            b.setTextColor(Color.WHITE);
        }
        b.setBackground(bg);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (worker != null) worker.shutdown();
        if (scanner != null) scanner.close();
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
