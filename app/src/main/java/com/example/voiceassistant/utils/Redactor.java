package com.example.voiceassistant.utils;

import com.example.voiceassistant.BuildConfig;

import java.util.regex.Pattern;

/**
 * What a log line may say about the user's words. Debug builds keep the words but scrub them (secrets, emails, long
 * numbers, link queries); release builds say only how many words there were, never which. Pure.
 */
public final class Redactor {
    private Redactor() {}

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<![\\w])(?:\\+?\\d[\\d ()-]{6,}\\d)(?![\\w])");
    private static final Pattern LINK = Pattern.compile("(?i)\\bhttps?://([^/\\s?#]+)[^\\s]*");

    /** Tests flip this; null means "follow the build type". */
    private static volatile Boolean releaseOverride;

    static void setReleaseForTest(Boolean release) {
        releaseOverride = release;
    }

    public static boolean release() {
        Boolean o = releaseOverride;
        return o != null ? o : !BuildConfig.DEBUG;
    }

    /** The user's words as they may appear in a log line. */
    public static String text(String words) {
        if (words == null) return "null";
        if (release()) return "[" + wordCount(words) + " words]";
        return scrub(words);
    }

    /** Debug-safe text: a secret becomes {@link Secrets#HIDDEN}, emails and long numbers and link queries are cut out. */
    public static String scrub(String words) {
        if (words == null) return null;
        if (Secrets.isSecret(words) || Secrets.containsPrivate(words)) return Secrets.HIDDEN;
        String s = EMAIL.matcher(words).replaceAll("[email]");
        s = LONG_NUMBER.matcher(s).replaceAll("[number]");
        s = LINK.matcher(s).replaceAll("$1/...");
        return s;
    }

    /** A URL as the log may show it: host only, no path or query (the query holds the user's words). */
    public static String url(String url) {
        if (url == null) return "null";
        java.util.regex.Matcher m = Pattern.compile("(?i)^[a-z][a-z0-9+.-]*://([^/:?#]+)").matcher(url.trim());
        return m.find() ? m.group(1).toLowerCase(java.util.Locale.ROOT) + "/..." : "[link]";
    }

    /** A message from an exception, which may quote a URL or a sentence: kept short and scrubbed. */
    public static String error(Throwable t) {
        if (t == null) return "";
        String m = t.getMessage();
        if (m == null) return t.getClass().getSimpleName();
        if (release()) return t.getClass().getSimpleName();
        String s = scrub(m);
        return s != null && s.length() > 80 ? s.substring(0, 80) : s;
    }

    private static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
