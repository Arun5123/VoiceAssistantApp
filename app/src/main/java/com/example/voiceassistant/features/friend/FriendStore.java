package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.profile.OwnerProfile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Everything the friend feature keeps: switches, tone, nickname, life events, the proactive history. */
final class FriendStore {
    private FriendStore() {}

    static final String STORE = "friend";
    private static final String NUDGES = "nudges_on", FOLLOWUPS = "followups_on", TONE = "tone", NICK = "nick", EVENTS = "events",
            HISTORY = "history", SINCE = "stretch_since", CHECKED = "stretch_checked", ANNIVERSARY = "work_anniversary",
            STREAK_DAY = "streak_day", STREAK = "streak", WINS = "wins", STREAK_SAID = "streak_said";

    private static JsonStore s(Context c) {
        return JsonStore.of(c, STORE);
    }

    static boolean nudgesOn(Context c) {
        return s(c).flag(NUDGES, true);
    }

    static void setNudges(Context c, boolean on) {
        s(c).put(NUDGES, on);
    }

    static boolean followUpsOn(Context c) {
        return s(c).flag(FOLLOWUPS, true);
    }

    static void setFollowUps(Context c, boolean on) {
        s(c).put(FOLLOWUPS, on);
    }

    static Tone.Level tone(Context c) {
        return Tone.parse(s(c).string(TONE, "normal"));
    }

    static void setTone(Context c, Tone.Level level) {
        s(c).put(TONE, level.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** The nickname the user chose, or "". */
    static String nick(Context c) {
        String n = s(c).string(NICK, "");
        return Tone.banned(n) ? "" : n;
    }

    static void setNick(Context c, String nick) {
        s(c).put(NICK, nick == null ? "" : nick);
    }

    /** What to call the user: the nickname, else the name in Settings, else "". */
    static String name(Context c) {
        String n = nick(c);
        if (!n.isEmpty()) return n;
        String o = OwnerProfile.name(c);
        return Tone.banned(o) ? "" : o;
    }

    /** The line in the language asked for, English passed through the user's tone setting. */
    static String text(Context c, Line l, boolean tamil) {
        return tamil ? l.ta : Tone.apply(l.en, tone(c));
    }

    // ------------------------------------------------------------------ life events

    static synchronized LifeBook book(Context c) {
        return LifeBook.decode(s(c).string(EVENTS, ""));
    }

    static synchronized void save(Context c, LifeBook b) {
        b.prune(JarvisClock.millis());
        s(c).put(EVENTS, b.encode());
    }

    // ------------------------------------------------------------------ rate limit

    static synchronized List<String> history(Context c) {
        String h = s(c).string(HISTORY, "");
        return h.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(h.split(",")));
    }

    static synchronized boolean allowed(Context c, Budget.Kind kind) {
        // Batch 17: "talk less" (quiet) means no nudges Jarvis starts by itself.
        if (!com.example.voiceassistant.features.talklevel.TalkLevels.get(c).nudges()) return false;
        return Budget.allowed(history(c), kind, JarvisClock.millis());
    }

    static synchronized void record(Context c, Budget.Kind kind) {
        s(c).put(HISTORY, String.join(",", Budget.record(history(c), kind, JarvisClock.millis())));
    }

    // ------------------------------------------------------------------ stretch, anniversary, streak, wins

    static long stretchSince(Context c) {
        return s(c).number(SINCE, 0);
    }

    static long stretchChecked(Context c) {
        return s(c).number(CHECKED, 0);
    }

    static void setStretch(Context c, long since, long checked) {
        s(c).put(SINCE, since);
        s(c).put(CHECKED, checked);
    }

    /** "06-15" or "2021-06-15", or "". */
    static String anniversary(Context c) {
        return s(c).string(ANNIVERSARY, "");
    }

    static void setAnniversary(Context c, String a) {
        s(c).put(ANNIVERSARY, a);
    }

    /** Counts today's check-in answer in the streak (once a day); returns the streak length. */
    static synchronized int checkedInToday(Context c, java.time.LocalDate today) {
        String last = s(c).string(STREAK_DAY, "");
        int n = (int) s(c).number(STREAK, 0);
        if (last.equals(today.toString())) return n;
        n = last.equals(today.minusDays(1).toString()) ? n + 1 : 1;
        s(c).put(STREAK_DAY, today.toString());
        s(c).put(STREAK, (long) n);
        return n;
    }

    /** The streak to celebrate this morning (the length was reached yesterday and not yet mentioned), or -1. */
    static synchronized int streakToCelebrate(Context c, java.time.LocalDate today) {
        int n = (int) s(c).number(STREAK, 0);
        String last = s(c).string(STREAK_DAY, "");
        if (!last.equals(today.minusDays(1).toString()) || !Cheers.streakWorthy(n)) return -1;
        if (s(c).number(STREAK_SAID, 0) == n) return -1;
        s(c).put(STREAK_SAID, (long) n);
        return n;
    }

    static int countWin(Context c) {
        long n = s(c).number(WINS, 0) + 1;
        s(c).put(WINS, n);
        return (int) n;
    }
}
