package com.example.voiceassistant.features.missed;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything "what did I miss" looks at, read from the phone by {@link MissedSources} and then
 * summarised by {@link Summary}. Plain data, so the summary can be unit-tested without Android.
 */
final class Report {
    /** A call-log row. Types follow {@code CallLog.Calls}: 1 incoming, 2 outgoing, 3 missed. */
    static final class Call {
        static final int INCOMING = 1;
        static final int OUTGOING = 2;
        static final int MISSED = 3;

        final String name;   // "" when not a contact
        final String number; // "" when hidden
        final int type;
        final long at;

        Call(String name, String number, int type, long at) {
            this.name = name == null ? "" : name.trim();
            this.number = number == null ? "" : number.trim();
            this.type = type;
            this.at = at;
        }
    }

    /** An unread notification. */
    static final class Note {
        final String pkg;
        final String app;
        final String title;

        Note(String pkg, String app, String title) {
            this.pkg = pkg == null ? "" : pkg;
            this.app = app == null || app.trim().isEmpty() ? this.pkg : app.trim();
            this.title = title == null ? "" : title.trim();
        }
    }

    /** A one-off reminder still waiting to ring. */
    static final class Reminder {
        final String text;
        final long at;

        Reminder(String text, long at) {
            this.text = text == null ? "" : text.trim();
            this.at = at;
        }
    }

    /** An SMS from the inbox (for bills). */
    static final class Sms {
        final String sender;
        final String body;
        final long at;

        Sms(String sender, String body, long at) {
            this.sender = sender == null ? "" : sender;
            this.body = body == null ? "" : body;
            this.at = at;
        }
    }

    final long now;
    final ZoneId zone;
    final String ownerName;
    final List<Call> calls = new ArrayList<>();
    final List<Note> notes = new ArrayList<>();
    final List<Reminder> reminders = new ArrayList<>();
    /** Newest first. */
    final List<Sms> sms = new ArrayList<>();
    /**
     * Start of the stretch the user was away (last focus / driving / meeting / DND period, or the
     * screen off for over half an hour); 0 means "today" (the classic catch-up).
     */
    long since;
    /** What that stretch was: AwayWindow.DRIVING, MEETING, FOCUS, DND, SCREEN_OFF, or "". */
    String sinceKind = "";
    /** Messages, emails, bank/OTP, calendar and calls that came in since then, sorted (oldest first). */
    final List<com.example.voiceassistant.features.focusfilter.Entry> events = new ArrayList<>();
    boolean canSeeNotifications;
    boolean canSeeCalls;
    boolean canSeeSms;

    Report(long now, ZoneId zone, String ownerName) {
        this.now = now;
        this.zone = zone;
        this.ownerName = ownerName == null ? "" : ownerName.trim();
    }

    /** Where missed calls are counted from: the away stretch, else midnight. */
    long callsFrom() {
        return since > 0 ? since : startOfDay();
    }

    /** Midnight at the start of today. */
    long startOfDay() {
        return java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();
    }

    long endOfDay() {
        return java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
    }
}
