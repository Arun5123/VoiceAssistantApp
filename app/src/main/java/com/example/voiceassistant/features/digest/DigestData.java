package com.example.voiceassistant.features.digest;

import java.util.ArrayList;
import java.util.List;

/** What goes into one digest, gathered on the phone and turned into speech by {@link DigestText}. Pure Java. */
public final class DigestData {
    /** One unread chat or mail notification. */
    public static final class Note {
        public final String app;      // "WhatsApp"
        public final String sender;   // "Ravi" (a group's member for group chats)
        public final String group;    // "Family" or ""
        public final int count;       // messages in it, at least 1

        public Note(String app, String sender, String group, int count) {
            this.app = app == null ? "" : app.trim();
            this.sender = sender == null ? "" : sender.trim();
            this.group = group == null ? "" : group.trim();
            this.count = Math.max(1, count);
        }
    }

    /** One missed call. */
    public static final class Call {
        public final String name;    // contact name or "" when unknown
        public final String number;
        public final long time;

        public Call(String name, String number, long time) {
            this.name = name == null ? "" : name.trim();
            this.number = number == null ? "" : number.trim();
            this.time = time;
        }
    }

    /** A meeting today; hour < 0 for all day. */
    public static final class Meeting {
        public final String title;
        public final int hour;
        public final int minute;

        public Meeting(String title, int hour, int minute) {
            this.title = title == null ? "" : title.trim();
            this.hour = hour;
            this.minute = minute;
        }
    }

    /** A bill due soon; daysLeft 0 = today, -1 = no date known. */
    public static final class Bill {
        public final String name;
        public final double amount;
        public final int daysLeft;

        public Bill(String name, double amount, int daysLeft) {
            this.name = name == null ? "" : name.trim();
            this.amount = amount;
            this.daysLeft = daysLeft;
        }
    }

    public final List<Note> notes = new ArrayList<>();
    public final List<Call> missedCalls = new ArrayList<>();
    public final List<Meeting> meetings = new ArrayList<>();
    public final List<Bill> bills = new ArrayList<>();
    /** Spoken weather line in the reply language, or null. */
    public String weather;
    /** Today's Thirukkural: number, the two Tamil lines, and the English meaning; number 0 when unavailable. */
    public int kuralNumber;
    public String kuralLines = "";
    public String kuralMeaning = "";
    /** Whether each source could be read at all (permission / access). */
    public boolean canSeeNotes = true;
    public boolean canSeeCalls = true;
    public boolean canSeeCalendar = true;
    /** The hour of the day the digest is spoken (greeting). */
    public int hour = 8;
    public String ownerName = "";
}
