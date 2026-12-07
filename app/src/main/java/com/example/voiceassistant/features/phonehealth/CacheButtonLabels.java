package com.example.voiceassistant.features.phonehealth;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Which labels on Settings' App info and Storage pages Jarvis may tap while clearing another app's
 * cache. Samsung One UI shows "Storage" (with "1.2 GB used in internal storage" under it) on App
 * info and "Clear cache" / "Clear data" buttons on the Storage page; stock Android says "Storage &
 * cache" / "Storage and cache" and "Clear cache" / "Clear storage". Only the exact "Clear cache"
 * button is ever tapped: anything that clears data or storage, uninstalls, or force-stops is refused,
 * whatever else its label says.
 */
final class CacheButtonLabels {
    private CacheButtonLabels() {}

    /** The App info row that opens the Storage page (title only; its summary is matched separately). */
    private static final Pattern STORAGE_ROW = Pattern.compile(
            "^(?:storage|storage (?:&|and) cache|storage usage|app storage|internal storage"
                    + "|சேமிப்பகம்|சேமிப்பிடம்|சேமிப்பகம் & தற்காலிகச் சேமிப்பு|சேமிப்பகம் மற்றும் தற்காலிகச் சேமிப்பு"
                    + "|स्टोरेज|स्टोरेज और कैश)$");

    /** One UI's summary under the Storage row ("1.2 GB used in internal storage"). */
    private static final Pattern STORAGE_SUMMARY = Pattern.compile(
            "^[\\d.,]+ ?(?:b|bytes|kb|mb|gb) used in internal storage$");

    private static final Pattern CLEAR_CACHE = Pattern.compile(
            "^(?:clear cache|clear the cache|delete cache|empty cache|wipe cache"
                    + "|தற்காலிகச் சேமிப்பை அழி|தற்காலிக சேமிப்பை அழி|கேச்சை அழி|தற்காலிக நினைவகத்தை அழி"
                    + "|कैश साफ़ करें|कैश साफ करें)$");

    /** Never tapped, even if it also mentions the cache. */
    private static final Pattern DANGEROUS = Pattern.compile(
            "\\b(?:data|storage|uninstall|disable|force|stop|reset|remove|delete all|clear all|manage space|manage storage)\\b"
                    + "|தரவை|தரவு|நிறுவல்|முடக்கு|கட்டாய|डेटा|अनइंस्टॉल");

    static String clean(CharSequence label) {
        if (label == null) return "";
        return label.toString().replace(' ', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /** True for the App info row (title) that leads to the app's Storage page. */
    static boolean isStorageRow(CharSequence label) {
        String s = clean(label);
        return STORAGE_ROW.matcher(s).matches() || STORAGE_SUMMARY.matcher(s).matches();
    }

    /** True only for the exact "Clear cache" button. */
    static boolean isClearCache(CharSequence label) {
        String s = clean(label);
        return !s.isEmpty() && CLEAR_CACHE.matcher(s).matches() && !isDangerous(s);
    }

    /** Buttons Jarvis must never tap: clear data/storage, uninstall, disable, force stop, reset. */
    static boolean isDangerous(CharSequence label) {
        String s = clean(label);
        return DANGEROUS.matcher(s).find();
    }

    /** Whether a Settings screen belongs to the system Settings app (Samsung or stock). */
    static boolean isSettingsPackage(CharSequence pkg) {
        String s = clean(pkg);
        return s.equals("com.android.settings") || s.equals("com.samsung.android.settings")
                || s.equals("com.google.android.settings") || s.equals("com.android.settings.intelligence");
    }
}
