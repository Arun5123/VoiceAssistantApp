package com.example.voiceassistant.features.photos;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.diary.Diary;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "On this day": photos taken on today's date in past years (MediaStore DATE_TAKEN), diary entries
 * and saved notes/memories from the same date. The date maths and the spoken summary are pure and
 * tested; {@link #gather} reads the phone (call off the main thread).
 */
final class OnThisDay {
    private OnThisDay() {}

    /** How far back "on this day" looks; the morning mention only uses {@link #MORNING_YEARS}. */
    static final int MAX_YEARS = 10;
    static final int[] MORNING_YEARS = {1, 2, 5};

    /** What one past year left on this date. */
    static final class Year {
        final int yearsAgo;
        final List<Long> photos = new ArrayList<>();
        final List<String> writings = new ArrayList<>();

        Year(int yearsAgo) {
            this.yearsAgo = yearsAgo;
        }

        boolean isEmpty() {
            return photos.isEmpty() && writings.isEmpty();
        }
    }

    /** Today's date {@code yearsAgo} years back, midnight to midnight. */
    static long[] dayRange(long now, int yearsAgo) {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(now);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        day.add(Calendar.YEAR, -yearsAgo);
        long from = day.getTimeInMillis();
        day.add(Calendar.DAY_OF_MONTH, 1);
        return new long[]{from, day.getTimeInMillis()};
    }

    /** Whole years between {@code at} and {@code now} when both fall on the same date, else 0. */
    static int sameDateYearsAgo(long at, long now) {
        Calendar a = Calendar.getInstance();
        a.setTimeInMillis(at);
        Calendar n = Calendar.getInstance();
        n.setTimeInMillis(now);
        if (a.get(Calendar.MONTH) != n.get(Calendar.MONTH) || a.get(Calendar.DAY_OF_MONTH) != n.get(Calendar.DAY_OF_MONTH)) return 0;
        return Math.max(0, n.get(Calendar.YEAR) - a.get(Calendar.YEAR));
    }

    /** Reads photos, diary entries and notes for each past year in {@code years}; years with nothing are left out. */
    static List<Year> gather(Context context, long now, int[] years, boolean includeWritings) {
        Map<Integer, Year> out = new LinkedHashMap<>();
        boolean photosOk = PhotoLibrary.hasPermission(context);
        for (int y : years) {
            Year year = new Year(y);
            long[] r = dayRange(now, y);
            if (photosOk) year.photos.addAll(PhotoLibrary.photos(context, r, 200));
            if (includeWritings) year.writings.addAll(Diary.textsBetween(context, r[0], r[1]));
            out.put(y, year);
        }
        if (includeWritings) {
            for (String[] note : savedNotes(context)) {
                int y = sameDateYearsAgo(Long.parseLong(note[0]), now);
                Year year = out.get(y);
                if (year != null) year.writings.add(note[1]);
            }
        }
        List<Year> list = new ArrayList<>();
        for (Year y : out.values()) if (!y.isEmpty()) list.add(y);
        return list;
    }

    static int[] allYears() {
        int[] y = new int[MAX_YEARS];
        for (int i = 0; i < y.length; i++) y[i] = i + 1;
        return y;
    }

    /**
     * {time, text} of saved notes ("note down ...") and memories ("remember that ..."). Read-only
     * from their stores' documented formats: "VoiceNotes"/notes [{text,time}] and
     * "feature_lists"/memory [{t,at}].
     */
    private static List<String[]> savedNotes(Context context) {
        List<String[]> out = new ArrayList<>();
        read(context.getSharedPreferences("VoiceNotes", Context.MODE_PRIVATE), "notes", "text", "time", out);
        read(context.getSharedPreferences("feature_lists", Context.MODE_PRIVATE), "memory", "t", "at", out);
        return out;
    }

    private static void read(SharedPreferences prefs, String key, String textKey, String timeKey, List<String[]> out) {
        try {
            JSONArray a = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && o.optLong(timeKey) > 0 && !o.optString(textKey).isEmpty()) {
                    out.add(new String[]{String.valueOf(o.optLong(timeKey)), o.optString(textKey)});
                }
            }
        } catch (Exception ignored) {
            // unreadable: nothing from that store
        }
    }

    // ------------------------------------------------------------------ what Jarvis says

    /** "a year ago" / "2 years ago"; Tamil "ஒரு வருடம் முன்பு" / "2 வருடங்களுக்கு முன்பு". */
    static String ago(int years, boolean tamil) {
        if (tamil) return years == 1 ? "ஒரு வருடம் முன்பு" : years + " வருடங்களுக்கு முன்பு";
        return years == 1 ? "a year ago" : years + " years ago";
    }

    /**
     * The spoken summary: "On this day: 12 photos from a year ago and 3 from 5 years ago. A year ago
     * you wrote: had a lovely day at the beach." Writings are said only when {@code privateOk}.
     */
    static String summary(List<Year> years, boolean tamil, boolean privateOk) {
        if (years.isEmpty()) {
            return tamil ? "முந்தைய வருடங்களில் இதே நாளில் புகைப்படங்களோ குறிப்புகளோ எதுவும் இல்லை."
                    : "Nothing from this day in past years: no photos, diary entries or notes.";
        }
        StringBuilder photos = new StringBuilder();
        int withPhotos = 0;
        for (Year y : years) {
            if (y.photos.isEmpty()) continue;
            int n = y.photos.size();
            if (withPhotos > 0) photos.append(tamil ? ", " : " and ");
            if (tamil) photos.append(ago(y.yearsAgo, tamil)).append(' ').append(n).append(" புகைப்படங்கள்");
            else photos.append(withPhotos == 0 ? n + " photo" + (n == 1 ? "" : "s") + " from " : n + " from ").append(ago(y.yearsAgo, false));
            withPhotos++;
        }
        StringBuilder sb = new StringBuilder(tamil ? "இதே நாளில்: " : "On this day: ");
        if (withPhotos > 0) sb.append(photos).append(". ");
        if (privateOk) {
            int said = 0;
            for (Year y : years) {
                for (String w : y.writings) {
                    if (said == 2) break;
                    String text = w.length() > 160 ? w.substring(0, 157).replaceAll("\\s+\\S*$", "") + "..." : w;
                    sb.append(tamil ? ago(y.yearsAgo, true) + " நீங்கள் எழுதியது: " : capital(ago(y.yearsAgo, false)) + " you wrote: ")
                            .append(text.replaceAll("[.!?\\s]*$", "")).append(". ");
                    said++;
                }
            }
        } else if (withPhotos == 0) {
            sb.append(tamil ? "அன்று எழுதிய குறிப்புகள் உள்ளன; போனை அன்லாக் செய்தால் படித்துக் காட்டுகிறேன். "
                    : "You wrote something on this day; unlock your phone and I'll read it. ");
        }
        return sb.toString().trim();
    }

    /** The morning mention: "Good morning! 2 years ago today you took 8 photos. Want to see them?" */
    static String morningLine(List<Year> years, boolean tamil) {
        Year first = null;
        int total = 0;
        for (Year y : years) {
            if (y.photos.isEmpty()) continue;
            if (first == null) first = y;
            total += y.photos.size();
        }
        if (first == null) return null;
        int n = first.photos.size();
        if (tamil) {
            return "காலை வணக்கம்! " + ago(first.yearsAgo, true) + " இதே நாளில் " + n + " புகைப்படங்கள் எடுத்தீர்கள்"
                    + (total > n ? ", மற்ற வருடங்களிலும் சில உள்ளன" : "") + ". பார்க்கிறீர்களா?";
        }
        return "Good morning! " + capital(ago(first.yearsAgo, false)) + " today you took " + n + " photo" + (n == 1 ? "" : "s")
                + (total > n ? ", and there are more from other years" : "") + ". Want to see them?";
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** All photo ids, newest year first. */
    static long[] photoIds(List<Year> years) {
        List<Long> ids = new ArrayList<>();
        for (Year y : years) ids.addAll(y.photos);
        long[] arr = new long[ids.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = ids.get(i);
        return arr;
    }
}
