package com.example.voiceassistant.features.health;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sleep and screen-time coach. From Usage access it finds phone use after the user's bedtime
 * (11:30 PM unless they said "my bedtime is 11"): "how did I sleep?" / the 8:35 morning check →
 * "You were on your phone till 1:40 AM, mostly Instagram... Want a wind-down reminder at 11 PM?";
 * "how late was I on my phone this week" for the weekly pattern. The wind-down reminder asks
 * before turning on Do Not Disturb, and turns it off again at 6:30 AM if Jarvis turned it on.
 * {@link #morningLine} is the morning brief's hook.
 */
public final class SleepCoach {
    private static final String TAG = "SleepCoach";
    static final int WEEK_NIGHTS = 7;
    static final LocalTime MORNING_CHECK = LocalTime.of(8, 35);
    static final LocalTime DND_OFF = LocalTime.of(6, 30);

    private SleepCoach() {}

    /** A night (or a week of nights) and the app names to speak. */
    static final class Report {
        final List<SleepMath.Night> nights;
        final Map<String, String> labels;
        final int[] bed;

        Report(List<SleepMath.Night> nights, Map<String, String> labels, int[] bed) {
            this.nights = nights;
            this.labels = labels;
            this.bed = bed;
        }
    }

    /** The last {@code count} nights, most recent first. Blocking: call off the main thread. */
    static Report load(Context ctx, int count) {
        int[] bed = HealthStore.coachBedtime(ctx);
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime now = LocalDateTime.now();
        long start = SleepMath.queryStart(now, count, bed[0], bed[1], zone);
        long end = System.currentTimeMillis();
        List<ScreenTimeMath.Event> events = ScreenTime.events(ctx, start, end);
        Set<String> ignored = ScreenTime.ignored(ctx);
        List<ScreenTimeMath.Session> sessions = new ArrayList<>();
        for (ScreenTimeMath.Session s : ScreenTimeMath.sessions(events, start, end, true)) {
            if (!ignored.contains(s.pkg)) sessions.add(s);
        }
        List<SleepMath.Night> nights = SleepMath.nights(sessions, now, count, bed[0], bed[1], zone);
        Map<String, String> labels = new HashMap<>();
        for (SleepMath.Night n : nights) {
            if (n.topApp != null && !labels.containsKey(n.topApp)) labels.put(n.topApp, ScreenTime.label(ctx.getPackageManager(), n.topApp));
        }
        return new Report(nights, labels, bed);
    }

    /** What to say about last night or the week, plus whether to offer the wind-down reminder. Blocking. */
    static final class Answer {
        final String text;
        final boolean offer;

        Answer(String text, boolean offer) {
            this.text = text;
            this.offer = offer;
        }
    }

    static Answer answer(Context ctx, boolean week, boolean aboutSleep, boolean tamil) {
        Report r = load(ctx, week ? WEEK_NIGHTS : 1);
        ZoneId zone = ZoneId.systemDefault();
        String intro = aboutSleep ? SleepText.honest(tamil) : "";
        if (week) {
            SleepMath.Week w = SleepMath.week(r.nights);
            return new Answer(intro + SleepText.week(w, r.labels, r.bed[0], r.bed[1], zone, tamil), w.lateNights >= 2);
        }
        SleepMath.Night n = r.nights.get(0);
        if (n.late()) HealthStore.setSleepReportedDay(ctx, LocalDate.now().toEpochDay());
        return new Answer(intro + SleepText.lastNight(n, r.labels, r.bed[0], r.bed[1], zone, tamil),
                n.late() && n.lastUse - n.bedAt >= SleepMath.MORNING_MS);
    }

    /**
     * The morning brief's hook (blocking, off the main thread): "You were on your phone till 1:40 AM,
     * mostly Instagram, about 2 hours past your 11:30 PM bedtime." when last night ran at least half
     * an hour late, said once a day; null otherwise, without Usage access, or with the coach off.
     */
    public static String morningLine(Context context) {
        Context ctx = context.getApplicationContext();
        try {
            if (!HealthStore.sleepCoachOn(ctx) || !ScreenTime.hasAccess(ctx)) return null;
            long today = LocalDate.now().toEpochDay();
            if (HealthStore.sleepReportedDay(ctx) == today) return null;
            Report r = load(ctx, 1);
            SleepMath.Night n = r.nights.get(0);
            if (!n.late() || n.lastUse - n.bedAt < SleepMath.MORNING_MS) return null;
            HealthStore.setSleepReportedDay(ctx, today);
            return SleepText.lastNight(n, r.labels, r.bed[0], r.bed[1], ZoneId.systemDefault(), Jarvis.tamil(ctx));
        } catch (RuntimeException e) {
            Log.w(TAG, "Morning line failed", e);
            return null;
        }
    }

    /** The 8:35 check (background thread): speaks only after a late night, once, and only if Jarvis can talk now. */
    static void morningCheck(Context ctx) {
        String line = morningLine(ctx);
        if (line == null) return;
        boolean windOn = HealthStore.windDownOn(ctx);
        int[] wind = HealthStore.windDown(ctx);
        Jarvis.converse(c -> {
            if (windOn) c.reply(line);
            else offerWindDown(c, line, wind);
        });
    }

    // ------------------------------------------------------------------ wind-down

    private static final Pattern NOT_NOW = Pattern.compile("\\b(?:not now|maybe later|later|no thanks|no need)\\b");

    /** "{text} Want a wind-down reminder at 11 PM?" and sets it on yes (or at the time said). */
    static void offerWindDown(Conversation c, String text, int[] wind) {
        c.ask(text + SleepText.windOffer(wind[0], wind[1], c.tamil()), reply -> {
            String r = reply == null ? "" : reply.toLowerCase(java.util.Locale.ROOT);
            int[] said = HealthCommands.bedtimeClock(" at " + NumberWords.toDigits(r).replaceAll("^.*?\\b(?:at|by|for)\\s+", ""));
            boolean hasTime = r.matches(".*\\d.*") && said != null;
            if (c.isNo(r) || NOT_NOW.matcher(r).find()) {
                c.reply(c.t("சரி. வேண்டுமென்றால் \"remind me to wind down at 11\" என்று சொல்லுங்கள்.",
                        "Okay. If you change your mind, say \"remind me to wind down at 11\"."));
            } else if (c.isYes(r) || hasTime) {
                enableWindDown(c, hasTime ? said : wind);
            } else {
                return false;
            }
            return true;
        });
    }

    static void enableWindDown(Conversation c, int[] at) {
        Context ctx = c.context();
        HealthStore.setWindDown(ctx, true, at[0], at[1]);
        HealthAlarms.scheduleWindDown(ctx, LocalDateTime.now());
        c.reply(windSetText(at, c.tamil()));
    }

    static String windSetText(int[] at, boolean tamil) {
        String when = HealthText.clock(at[0], at[1], tamil);
        return tamil ? "சரி. தினமும் இரவு " + when + "க்கு ஓய்வெடுக்க நினைவூட்டுகிறேன்; வேண்டுமென்றால் Do Not Disturb-ஐயும் இயக்குவேன்."
                : "Done. Every night at " + when + " I'll remind you to wind down, and offer to turn on Do Not Disturb.";
    }

    /** Wind-down time (alarm): asks about Do Not Disturb. False when Jarvis can't talk now. */
    static boolean windDownNow(Context ctx) {
        int[] at = HealthStore.windDown(ctx);
        return Jarvis.converse(c -> {
            String when = HealthText.clock(at[0], at[1], c.tamil());
            String name = Jarvis.ownerName(ctx);
            String n = name.isEmpty() ? "" : ", " + name;
            if (isDndOn(ctx)) {
                c.reply(c.t(when + " ஆகிவிட்டது" + n + ". போனை வைத்துவிட்டு ஓய்வெடுக்கும் நேரம். இனிய இரவு!",
                        "It's " + when + n + ". Time to put the phone down and start winding down. Good night!"));
                return;
            }
            c.ask(c.t(when + " ஆகிவிட்டது" + n + ". ஓய்வெடுக்கும் நேரம். இரவுக்கு Do Not Disturb இயக்கவா?",
                    "It's " + when + n + ", time to start winding down. Shall I turn on Do Not Disturb for the night?"), reply -> {
                if (c.isYes(reply)) {
                    if (!hasDndAccess(ctx)) {
                        boolean opened;
                        try {
                            ctx.startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                            opened = true;
                        } catch (RuntimeException e) {
                            opened = false;
                        }
                        c.launchAndEnd(opened, c.t("Do Not Disturb இயக்க அனுமதி தேவை. திறக்கும் பட்டியலில் Jarvis-ஐ அனுமதியுங்கள்.",
                                "I need permission to change Do Not Disturb. Please allow Jarvis on the screen I'm opening, and I'll do it next time."));
                        return true;
                    }
                    if (setDnd(ctx, true)) {
                        HealthStore.setDndByJarvis(ctx, true);
                        HealthAlarms.scheduleDndOff(ctx, LocalDateTime.now());
                        c.reply(c.t("Do Not Disturb இயக்கினேன்; அலாரங்கள் ஒலிக்கும். காலை 6:30க்கு அணைக்கிறேன். இனிய இரவு!",
                                "Done, Do Not Disturb is on. Alarms still ring, and I'll turn it off at 6:30 in the morning. Sleep well!"));
                    } else {
                        c.reply(c.t("மன்னிக்கவும், Do Not Disturb இயக்க முடியவில்லை.", "Sorry, I couldn't turn on Do Not Disturb."));
                    }
                } else if (c.isNo(reply) || NOT_NOW.matcher(reply.toLowerCase(java.util.Locale.ROOT)).find()) {
                    c.reply(c.t("சரி. இனிய இரவு!", "Okay. Good night!"));
                } else {
                    return false;
                }
                return true;
            });
        });
    }

    /** 6:30 AM: turns Do Not Disturb off again, only if the wind-down turned it on. */
    static void morningDndOff(Context ctx) {
        if (!HealthStore.dndByJarvis(ctx)) return;
        HealthStore.setDndByJarvis(ctx, false);
        if (isDndOn(ctx) && hasDndAccess(ctx)) setDnd(ctx, false);
    }

    static boolean hasDndAccess(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    static boolean isDndOn(Context ctx) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        int f = nm.getCurrentInterruptionFilter();
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    /** Priority-only, like the device controls: alarms and starred contacts still come through. */
    static boolean setDnd(Context ctx, boolean on) {
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        try {
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "DND change refused", e);
            return false;
        }
    }
}
