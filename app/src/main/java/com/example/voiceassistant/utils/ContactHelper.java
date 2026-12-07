package com.example.voiceassistant.utils;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.models.Contact;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ContactHelper {
    private static final String TAG = "ContactHelper";

    /**
     * Tamil case suffixes the recognizer leaves on names, with what replaces them:
     * "ரவியை" -> "ரவி", "முருகனுக்கு" -> "முருகன்", "முருகனை" -> "முருகன்".
     */
    private static final String[][] TAMIL_SUFFIXES = {
            {"யிடம்", ""}, {"யுடன்", ""}, {"ுக்கு", "்"}, {"ுடன்", "்"}, {"ிடம்", "்"},
            {"க்கு", ""}, {"கிட்ட", ""}, {"யை", ""}, {"வை", ""}, {"ை", "்"}};

    public static String cleanContactName(String name) {
        if (name == null) return null;
        String cleaned = name.trim();
        for (String[] suffix : TAMIL_SUFFIXES) {
            if (cleaned.endsWith(suffix[0]) && cleaned.length() > suffix[0].length() + 1) {
                cleaned = cleaned.substring(0, cleaned.length() - suffix[0].length()) + suffix[1];
                break;
            }
        }
        return cleaned.trim();
    }

    public static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Best single match, or null. */
    public static Contact findContactByName(Context context, String name) {
        List<Contact> matches = findMatches(context, name, ConfigManager.getMinSimilarity(context));
        return matches.isEmpty() ? null : matches.get(0);
    }

    public static Contact findBestFuzzyMatch(Context context, String query, float minSimilarity) {
        List<Contact> matches = findMatches(context, query, minSimilarity);
        return matches.isEmpty() ? null : matches.get(0);
    }

    /**
     * Contacts whose name matches the spoken query, best first. When the first entries are a
     * near-tie the caller should ask the user which one they meant.
     */
    public static List<Contact> findMatches(Context context, String query, float minSimilarity) {
        List<Contact> result = new ArrayList<>();
        if (query == null || query.trim().isEmpty() || !hasPermission(context)) return result;

        String cleaned = cleanContactName(query.trim());
        String queryKey = TamilTransliterator.phoneticKey(cleaned);
        String queryLower = cleaned.toLowerCase(Locale.getDefault());
        if (queryKey.isEmpty()) return result;

        List<Contact> all = loadContactsWithPhones(context);
        List<float[]> scores = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            float score = score(queryLower, queryKey, all.get(i).getName());
            if (score >= minSimilarity) scores.add(new float[]{score, i});
        }
        scores.sort((a, b) -> Float.compare(b[0], a[0]));
        for (float[] s : scores) result.add(all.get((int) s[1]));
        return result;
    }

    /** True when the top two matches are too close to pick one without asking. */
    public static boolean isAmbiguous(Context context, String query, List<Contact> matches) {
        if (matches.size() < 2) return false;
        // Two contacts saved under the same name score 1.0 each; that is the clearest case of "which one?" (A11).
        String firstKey = TamilTransliterator.phoneticKey(matches.get(0).getName());
        String secondKey = TamilTransliterator.phoneticKey(matches.get(1).getName());
        if (firstKey != null && firstKey.equals(secondKey)) return true;
        String cleaned = cleanContactName(query.trim());
        String key = TamilTransliterator.phoneticKey(cleaned);
        String lower = cleaned.toLowerCase(Locale.getDefault());
        float first = score(lower, key, matches.get(0).getName());
        float second = score(lower, key, matches.get(1).getName());
        return first < 1.0f && first - second < 0.05f;
    }

    static float score(String queryLower, String queryKey, String contactName) {
        if (contactName == null) return 0f;
        String nameLower = contactName.toLowerCase(Locale.getDefault());
        if (nameLower.equals(queryLower)) return 1.0f;
        String nameKey = TamilTransliterator.phoneticKey(contactName);
        if (nameKey.equals(queryKey)) return 0.98f;

        float best = IntentClassifier.stringSimilarity(queryKey, nameKey);
        // Matching just the first/last name ("call Ravi" -> "Ravi Kumar") is slightly penalised so
        // an exact full-name match still wins.
        for (String token : nameKey.split(" ")) {
            if (token.length() < 2) continue;
            float s = IntentClassifier.stringSimilarity(queryKey, token);
            if (s == 1.0f) s = 0.95f;
            best = Math.max(best, s * 0.97f);
        }
        if (queryLower.length() >= 3 && nameLower.contains(queryLower)) best = Math.max(best, 0.9f);
        return best;
    }

    /** One entry per contact (primary number preferred), loaded with a single query. */
    public static List<Contact> loadContactsWithPhones(Context context) {
        Map<String, Contact> byId = new LinkedHashMap<>();
        ContentResolver resolver = context.getContentResolver();
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
        };
        try (Cursor cursor = resolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, null, null, null)) {
            if (cursor == null) return new ArrayList<>();
            int idIdx = cursor.getColumnIndexOrThrow(projection[0]);
            int nameIdx = cursor.getColumnIndexOrThrow(projection[1]);
            int numIdx = cursor.getColumnIndexOrThrow(projection[2]);
            int primaryIdx = cursor.getColumnIndexOrThrow(projection[3]);
            while (cursor.moveToNext()) {
                String id = cursor.getString(idIdx);
                String name = cursor.getString(nameIdx);
                String number = cursor.getString(numIdx);
                if (id == null || name == null || number == null) continue;
                boolean primary = cursor.getInt(primaryIdx) != 0;
                if (!byId.containsKey(id) || primary) {
                    byId.put(id, new Contact(id, name, number));
                }
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Contacts permission missing", e);
        } catch (Exception e) {
            Log.e(TAG, "Failed to read contacts", e);
        }
        return new ArrayList<>(byId.values());
    }

    public static List<Contact> searchContacts(Context context, String query) {
        return findMatches(context, query, ConfigManager.getMinSimilarity(context));
    }
}
