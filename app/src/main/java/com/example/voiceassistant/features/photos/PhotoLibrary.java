package com.example.voiceassistant.features.photos;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The phone's photos by date, and by what's in them: ML Kit labels each photo on the phone
 * ("Dog", "Beach", "Food") the first time it's searched, and the labels are cached in
 * files/photo_labels.json. Photos never leave the phone. Call off the main thread.
 */
final class PhotoLibrary {
    private PhotoLibrary() {}

    private static final String TAG = "PhotoLibrary";
    private static final float MIN_CONFIDENCE = 0.6f;
    /** How many of the newest photos a content search looks through (labelling takes ~0.1 s each). */
    static final int SEARCH_DEPTH = 400;
    private static final Map<Long, String> LABELS = new ConcurrentHashMap<>();
    private static boolean loaded;

    static boolean hasPermission(Context context) {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
        return ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
                || (Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(context,
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED") == PackageManager.PERMISSION_GRANTED);
    }

    static Uri uri(long id) {
        return ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
    }

    /** Photo ids taken in [from, to), newest first (null range: the newest {@code limit}). */
    static List<Long> photos(Context context, long[] range, int limit) {
        List<Long> out = new ArrayList<>();
        String sel = null;
        String[] args = null;
        if (range != null) {
            sel = MediaStore.Images.Media.DATE_TAKEN + " >= ? AND " + MediaStore.Images.Media.DATE_TAKEN + " < ?";
            args = new String[]{String.valueOf(range[0]), String.valueOf(range[1])};
        }
        try (Cursor c = context.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Images.Media._ID}, sel, args, MediaStore.Images.Media.DATE_TAKEN + " DESC")) {
            while (c != null && c.moveToNext() && out.size() < limit) out.add(c.getLong(0));
        } catch (SecurityException e) {
            Log.w(TAG, "No photo access: " + e.getMessage());
        }
        return out;
    }

    /** Of {@code ids}, those whose labels mention {@code subject} ("dog", "beach"), labelling new ones. */
    static List<Long> matching(Context context, List<Long> ids, String subject) {
        load(context);
        ImageLabeler labeler = ImageLabeling.getClient(new ImageLabelerOptions.Builder()
                .setConfidenceThreshold(MIN_CONFIDENCE).build());
        com.example.voiceassistant.features.perf.MemoryGuard.inUse("image-labels");
        List<Long> out = new ArrayList<>();
        int labelled = 0;
        try {
            for (long id : ids) {
                String labels = LABELS.get(id);
                if (labels == null) {
                    labels = label(context, labeler, id);
                    LABELS.put(id, labels);
                    labelled++;
                }
                if (Synonyms.matches(subject, labels)) out.add(id);
            }
        } finally {
            labeler.close();
            com.example.voiceassistant.features.perf.MemoryGuard.doneWith("image-labels");
            if (labelled > 0) save(context);
        }
        return out;
    }

    private static String label(Context context, ImageLabeler labeler, long id) {
        try {
            InputImage image = InputImage.fromFilePath(context, uri(id));
            StringBuilder sb = new StringBuilder();
            for (ImageLabel l : Tasks.await(labeler.process(image))) sb.append(l.getText().toLowerCase(Locale.ROOT)).append(',');
            return sb.toString();
        } catch (Exception e) {
            return ""; // unreadable or deleted: don't try again this run
        }
    }

    private static synchronized void load(Context context) {
        if (loaded) return;
        loaded = true;
        File f = file(context);
        if (!f.isFile()) return;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                LABELS.put(Long.parseLong(k), o.getString(k));
            }
        } catch (IOException | JSONException | NumberFormatException e) {
            Log.w(TAG, "Label cache unreadable; starting over");
        }
    }

    private static synchronized void save(Context context) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<Long, String> e : LABELS.entrySet()) o.put(String.valueOf(e.getKey()), e.getValue());
            try (FileOutputStream out = new FileOutputStream(file(context))) {
                out.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException | JSONException e) {
            Log.w(TAG, "Couldn't save the label cache: " + e.getMessage());
        }
    }

    private static File file(Context context) {
        return new File(context.getFilesDir(), "photo_labels.json");
    }

    /** Spoken words to the labeller's words: "my dog" -> dog, "the sea" -> beach/sea/ocean, "food" -> food/cuisine/dish. */
    static final class Synonyms {
        private static final String[][] GROUPS = {
                {"beach", "sea", "ocean", "sand", "coast", "seaside"}, {"food", "cuisine", "dish", "meal", "lunch", "dinner", "breakfast"},
                {"dog", "puppy", "pet"}, {"cat", "kitten"}, {"flower", "flowers", "plant", "garden"},
                {"car", "vehicle", "bike", "motorcycle"}, {"temple", "church", "mosque", "building"},
                {"mountain", "hill", "hills"}, {"sky", "cloud", "sunset", "sunrise"}, {"cake", "birthday", "party"},
                {"baby", "child", "kid", "kids"}, {"selfie", "smile", "person", "people", "face"},
                {"tree", "forest", "jungle"}, {"river", "lake", "water", "waterfall"}, {"document", "paper", "text", "receipt"},
        };

        static boolean matches(String subject, String labels) {
            if (labels.isEmpty()) return false;
            for (String word : subject.toLowerCase(Locale.ROOT).split("\\s+")) {
                if (word.length() < 3) continue;
                String singular = word.endsWith("s") && word.length() > 3 ? word.substring(0, word.length() - 1) : word;
                if (labels.contains(singular)) return true;
                for (String[] group : GROUPS) {
                    if (contains(group, singular) || contains(group, word)) {
                        for (String g : group) if (labels.contains(g)) return true;
                    }
                }
            }
            return false;
        }

        private static boolean contains(String[] arr, String v) {
            for (String a : arr) if (a.equals(v)) return true;
            return false;
        }
    }
}
