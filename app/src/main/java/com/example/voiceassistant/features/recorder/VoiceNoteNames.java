package com.example.voiceassistant.features.recorder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * File naming and spoken descriptions for voice notes. The start time and length are kept in the
 * file name ("vn_1730370000000_25.m4a"), so listing needs no database or media scan.
 */
public final class VoiceNoteNames {
    private VoiceNoteNames() {}

    public static final String DIR = "voice_notes";
    private static final Pattern NAME = Pattern.compile("^vn_(\\d{10,15})(?:_(\\d{1,6}))?\\.m4a$");

    /** One saved note. seconds is -1 while still recording (no length in the name yet). */
    public static final class Note {
        public final String fileName;
        public final long startMillis;
        public final int seconds;

        Note(String fileName, long startMillis, int seconds) {
            this.fileName = fileName;
            this.startMillis = startMillis;
            this.seconds = seconds;
        }
    }

    public static String recordingName(long startMillis) {
        return "vn_" + startMillis + ".m4a";
    }

    public static String finalName(long startMillis, int seconds) {
        return "vn_" + startMillis + "_" + Math.max(0, seconds) + ".m4a";
    }

    public static Note parse(String fileName) {
        if (fileName == null) return null;
        Matcher m = NAME.matcher(fileName);
        if (!m.matches()) return null;
        try {
            long start = Long.parseLong(m.group(1));
            int secs = m.group(2) == null ? -1 : Integer.parseInt(m.group(2));
            return new Note(fileName, start, secs);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Finished notes (with a length), newest first. */
    public static List<Note> sortedNotes(String[] fileNames) {
        List<Note> notes = new ArrayList<>();
        if (fileNames == null) return notes;
        for (String f : fileNames) {
            Note n = parse(f);
            if (n != null && n.seconds >= 0) notes.add(n);
        }
        Collections.sort(notes, (a, b) -> Long.compare(b.startMillis, a.startMillis));
        return notes;
    }

    public static int secondsFromMillis(long ms) {
        return (int) Math.max(1, Math.round(ms / 1000.0));
    }

    /** "25 second", "1 minute", "2 minute 5 second" - adjective form for "a 25 second voice note". */
    public static String lengthAdjectiveEn(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m == 0) return s + " second";
        if (s == 0) return m + " minute";
        return m + " minute " + s + " second";
    }

    /** "25 seconds", "1 minute 5 seconds". */
    public static String lengthEn(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        String sec = s + (s == 1 ? " second" : " seconds");
        if (m == 0) return sec;
        String min = m + (m == 1 ? " minute" : " minutes");
        return s == 0 ? min : min + " " + sec;
    }

    public static String lengthTa(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        if (m == 0) return s + " விநாடி";
        if (s == 0) return m + " நிமிடம்";
        return m + " நிமிடம் " + s + " விநாடி";
    }

    /** "today at 4:05 PM", "yesterday at 9:30 AM", "on 12 October at 7:00 PM". */
    public static String whenEn(long millis, long nowMillis, ZoneId zone) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone);
        LocalDate today = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone).toLocalDate();
        String clock = t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).toUpperCase(Locale.ROOT);
        LocalDate d = t.toLocalDate();
        if (d.equals(today)) return "today at " + clock;
        if (d.equals(today.minusDays(1))) return "yesterday at " + clock;
        return "on " + d.getDayOfMonth() + " " + d.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))
                + " at " + clock;
    }

    public static String whenTa(long millis, long nowMillis, ZoneId zone) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone);
        LocalDate today = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone).toLocalDate();
        int h = t.getHour();
        String part = h < 12 ? "காலை" : h < 16 ? "மதியம்" : h < 19 ? "மாலை" : "இரவு";
        int h12 = h % 12 == 0 ? 12 : h % 12;
        String clock = part + " " + h12 + ":" + String.format(Locale.ROOT, "%02d", t.getMinute());
        LocalDate d = t.toLocalDate();
        if (d.equals(today)) return "இன்று " + clock;
        if (d.equals(today.minusDays(1))) return "நேற்று " + clock;
        return d.getDayOfMonth() + "/" + d.getMonthValue() + " அன்று " + clock;
    }

    /** Spoken summary of the saved notes (newest first). */
    public static String listEn(List<Note> notes, long now, ZoneId zone) {
        if (notes.isEmpty()) return "You don't have any voice notes yet. Say \"record a voice note\" to make one.";
        StringBuilder sb = new StringBuilder();
        sb.append(notes.size() == 1 ? "You have one voice note. " : "You have " + notes.size() + " voice notes. ");
        int shown = Math.min(3, notes.size());
        for (int i = 0; i < shown; i++) {
            Note n = notes.get(i);
            sb.append(i == 0 ? (notes.size() == 1 ? "It's " : "The latest is ") : (i == 1 ? "Before that, " : "and "))
                    .append(lengthEn(n.seconds)).append(", recorded ").append(whenEn(n.startMillis, now, zone))
                    .append(i == shown - 1 ? ". " : (i == 0 ? ". " : ", "));
        }
        return sb.toString().trim();
    }

    public static String listTa(List<Note> notes, long now, ZoneId zone) {
        if (notes.isEmpty()) return "இன்னும் குரல் குறிப்புகள் எதுவும் இல்லை. \"குரல் குறிப்பு பதிவு செய்\" என்று சொல்லுங்கள்.";
        StringBuilder sb = new StringBuilder();
        sb.append(notes.size()).append(" குரல் குறிப்புகள் உள்ளன. ");
        int shown = Math.min(3, notes.size());
        for (int i = 0; i < shown; i++) {
            Note n = notes.get(i);
            sb.append(whenTa(n.startMillis, now, zone)).append(" பதிவு செய்தது, ").append(lengthTa(n.seconds)).append(". ");
        }
        return sb.toString().trim();
    }
}
