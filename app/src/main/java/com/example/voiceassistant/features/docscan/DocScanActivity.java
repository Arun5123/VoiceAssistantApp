package com.example.voiceassistant.features.docscan;

import android.app.Activity;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;

import com.example.voiceassistant.features.vault.DocType;
import com.example.voiceassistant.features.vault.VaultIntake;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Runs Google's document scanner (Play services, on the phone: edges, crop, several pages) and
 * saves the result as a PDF in Downloads. No screen of its own.
 *
 * <p>Vault mode ({@link #EXTRA_VAULT}): scans up to 3 pages as images instead, reads them with the
 * on-phone text recognizer, deletes the images and hands the text to the document vault
 * ({@link VaultIntake}); no PDF is written and nothing leaves the phone.
 */
public class DocScanActivity extends ComponentActivity {
    private static final String TAG = "DocScan";
    /** Boolean: scan a document for the vault instead of making a PDF. */
    public static final String EXTRA_VAULT = "vault";
    /** The {@link DocType} name the user asked to save (optional). */
    public static final String EXTRA_VAULT_TYPE = "vault_type";
    /** "car", "fridge"... said with the request (optional). */
    public static final String EXTRA_VAULT_QUALIFIER = "vault_qualifier";

    private boolean vault;

    private final ActivityResultLauncher<IntentSenderRequest> scanner = registerForActivityResult(
            new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                GmsDocumentScanningResult scan = GmsDocumentScanningResult.fromActivityResultIntent(result.getData());
                if (vault) {
                    onVaultScan(result.getResultCode() == Activity.RESULT_OK ? scan : null);
                    return;
                }
                if (result.getResultCode() == Activity.RESULT_OK && scan != null && scan.getPdf() != null) {
                    int pages = scan.getPdf().getPageCount();
                    Uri pdf = scan.getPdf().getUri();
                    new Thread(() -> {
                        String saved = save(pdf);
                        runOnUiThread(() -> done(saved, pages));
                    }, "save-scan").start();
                } else {
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        vault = getIntent().getBooleanExtra(EXTRA_VAULT, false);
        GmsDocumentScannerOptions options = new GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(vault ? 3 : 20)
                .setResultFormats(vault ? GmsDocumentScannerOptions.RESULT_FORMAT_JPEG : GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build();
        GmsDocumentScanning.getClient(options).getStartScanIntent(this)
                .addOnSuccessListener(sender -> scanner.launch(new IntentSenderRequest.Builder(sender).build()))
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Scanner unavailable", e);
                    Toast.makeText(this, "The document scanner isn't available (it needs Google Play services).", Toast.LENGTH_LONG).show();
                    finish();
                });
    }

    /** Vault mode: OCR each page on the phone, delete the images, give the text to the vault. */
    private void onVaultScan(GmsDocumentScanningResult scan) {
        List<Uri> pages = new ArrayList<>();
        if (scan != null && scan.getPages() != null) {
            for (GmsDocumentScanningResult.Page p : scan.getPages()) pages.add(p.getImageUri());
        }
        if (pages.isEmpty()) {
            finish();
            return;
        }
        String typeName = getIntent().getStringExtra(EXTRA_VAULT_TYPE);
        DocType type = null;
        try {
            type = typeName == null ? null : DocType.valueOf(typeName);
        } catch (IllegalArgumentException ignored) {
            // unknown: let the vault work out the document
        }
        String qualifier = getIntent().getStringExtra(EXTRA_VAULT_QUALIFIER);
        android.content.Context app = getApplicationContext();
        DocType hint = type;
        Toast.makeText(this, hint == null ? "Reading it on the phone…" : "Reading your " + hint.english + " on the phone…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String text = readPages(app, pages);
            try {
                VaultIntake.onScanned(app, hint, qualifier, text);
            } catch (RuntimeException e) {
                Log.e(TAG, "Vault intake failed", e);
            }
        }, "vault-ocr").start();
        finish();
    }

    /** On-device text recognition of the scanned pages (background thread); the images are deleted after. */
    static String readPages(android.content.Context app, List<Uri> pages) {
        StringBuilder b = new StringBuilder();
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        com.example.voiceassistant.features.perf.MemoryGuard.inUse("ocr-docscan");
        try {
            for (Uri uri : pages) {
                try {
                    Text text = Tasks.await(recognizer.process(InputImage.fromFilePath(app, uri)));
                    for (Text.TextBlock block : text.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) b.append(line.getText()).append('\n');
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Couldn't read a page", e);
                } finally {
                    deleteQuietly(uri);
                }
            }
        } finally {
            recognizer.close();
            com.example.voiceassistant.features.perf.MemoryGuard.doneWith("ocr-docscan");
        }
        return b.toString();
    }

    private static void deleteQuietly(Uri uri) {
        if (uri != null && "file".equals(uri.getScheme()) && uri.getPath() != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(uri.getPath()).delete();
        }
    }

    private void done(String saved, int pages) {
        String text = saved == null ? "Sorry, I couldn't save the PDF."
                : "Saved your " + pages + "-page scan as " + saved + " in Downloads.";
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        VoiceAssistantService.announce(text);
        finish();
    }

    /** Copies the scanner's PDF into Downloads; returns its file name, or null. */
    private String save(Uri pdf) {
        String name = "Scan-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".pdf";
        try (InputStream in = getContentResolver().openInputStream(pdf)) {
            if (in == null) return null;
            OutputStream out;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                Uri target = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                out = target == null ? null : getContentResolver().openOutputStream(target);
            } else {
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                out = dir == null ? null : new FileOutputStream(new File(dir, name));
            }
            if (out == null) return null;
            try (OutputStream o = out) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            return name;
        } catch (Exception e) {
            Log.e(TAG, "Couldn't save the scan", e);
            return null;
        }
    }
}
