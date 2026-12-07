package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.features.profile.ProfileValues;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What the friend starts on its own, all rate-limited ({@link Budget}) and quiet when the user is busy ({@link FriendGate}):
 * <ul>
 *   <li>8:40 AM: birthday, work anniversary, salary day, a check-in streak, and "good luck today" for what is happening today;</li>
 *   <li>7:10 PM: "How did your interview go?" for one thing whose time has come;</li>
 *   <li>12:40 AM: a gentle "it's past midnight" when the screen is on;</li>
 *   <li>every half hour in the day: counts a long unbroken stretch on the phone and suggests a break after three hours.</li>
 * </ul>
 * "Stop friend nudges" ends the last two, "stop asking about my life" the first two.
 */
public final class FriendNudges {
    private FriendNudges() {}

    private static final String TAG = "FriendNudges";
    private static final String EXTRA = "friend_kind";
    private static final int REQ_MORNING = 0xF1D0, REQ_EVENING = 0xF1D1, REQ_NIGHT = 0xF1D2, REQ_STRETCH = 0xF1D3;
    private static final int NOTIFY = 0xF1D5;
    private static final long STRETCH_EVERY_MS = 30L * 60_000L;

    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "friend");
        t.setDaemon(true);
        return t;
    });

    /** App-start hook (boot starts the app too): books the daily alarms and the next stretch check. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            // A failed booking (AlarmManager refused, or no Android at all in a JVM test) must not kill the "friend" thread
            // that the chat and the follow-ups share.
            try {
                book(app, "morning", REQ_MORNING, 8, 40, FriendStore.followUpsOn(app));
                book(app, "evening", REQ_EVENING, LifeBook.EVENING_HOUR, LifeBook.EVENING_MINUTE, FriendStore.followUpsOn(app));
                book(app, "night", REQ_NIGHT, 0, 40, FriendStore.nudgesOn(app));
                if (FriendStore.nudgesOn(app)) {
                    Jarvis.scheduleAt(app, Receiver.class, REQ_STRETCH, System.currentTimeMillis() + STRETCH_EVERY_MS, new Intent().putExtra(EXTRA, "stretch"));
                } else {
                    Jarvis.cancel(app, Receiver.class, REQ_STRETCH);
                }
            } catch (RuntimeException e) {
                quietWarn("Could not book the friend alarms", e);
            }
        });
    }

    /** Log.w that cannot throw itself (android.util.Log is a stub on the plain JVM). */
    static void quietWarn(String what, Throwable e) {
        try {
            Log.w(TAG, what + ": " + e);
        } catch (RuntimeException ignored) {
            // no Android log here
        }
    }

    private static void book(Context app, String kind, int request, int hour, int minute, boolean on) {
        if (!on) {
            Jarvis.cancel(app, Receiver.class, request);
            return;
        }
        // Real epoch millis: under a debug fake time, the moment the fake clock shows hour:minute (never a real day ahead).
        Jarvis.scheduleAt(app, Receiver.class, request, Jarvis.nextDailyReal(hour, minute), new Intent().putExtra(EXTRA, kind));
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            String kind = intent == null ? null : intent.getStringExtra(EXTRA);
            if (kind == null) return;
            schedule(app);
            PendingResult pending = goAsync();
            WORK.execute(() -> {
                try {
                    run(app, kind);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Friend " + kind + " failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }

    static void run(Context c, String kind) {
        switch (kind) {
            case "morning": morning(c); break;
            case "evening": evening(c); break;
            case "night": lateNight(c); break;
            case "stretch": stretch(c); break;
            default: break;
        }
    }

    // ------------------------------------------------------------------ morning

    static Cheers.Day today(Context c, LocalDate today) {
        Cheers.Day d = new Cheers.Day();
        try {
            int days = ProfileValues.daysToBirthday(OwnerProfile.get(c, OwnerProfile.BIRTHDAY), today);
            if (days == 0) {
                d.birthday = true;
                d.turning = ProfileValues.turning(OwnerProfile.get(c, OwnerProfile.BIRTHDAY), today);
            }
        } catch (RuntimeException ignored) {
            // no birthday saved
        }
        d.workYears = workYears(FriendStore.anniversary(c), today);
        long salaryDay = JsonStore.of(c, "billplan").number("salary_day", 0);
        d.salaryDay = salaryDay > 0 && salaryDay == today.getDayOfMonth();
        d.streak = FriendStore.streakToCelebrate(c, today);
        return d;
    }

    /** Years since "2021-06-15" if today is June 15 (0 for "06-15", which has no year), else -1. */
    static int workYears(String stored, LocalDate today) {
        if (stored == null || stored.isEmpty()) return -1;
        try {
            String md = stored.length() > 5 ? stored.substring(5) : stored;
            String now = String.format(java.util.Locale.ROOT, "%02d-%02d", today.getMonthValue(), today.getDayOfMonth());
            if (!md.equals(now)) return -1;
            return stored.length() > 5 ? Math.max(0, today.getYear() - Integer.parseInt(stored.substring(0, 4))) : 0;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static void morning(Context c) {
        Line text = morningLine(c, JarvisClock.today());
        if (text != null) deliver(c, text, FriendGate.blocker(c, false) == null);
    }

    /**
     * The 8:40 line for {@code today} (birthday, anniversary, "good luck today"), with its bookkeeping (luck given, budget
     * used); null when there is nothing to say or the budget is spent. The alarm delivers it; the JVM dialogue harness
     * ("tick friend-morning" in dialogues/journeys.dlg) reads it on the fake clock.
     */
    static Line morningLine(Context c, LocalDate today) {
        if (!FriendStore.followUpsOn(c)) return null;
        LifeBook b = FriendStore.book(c);
        List<LifeEvent> luck = b.luckToday(today);
        String name = FriendStore.name(c);
        Line occasion = Cheers.today(today(c, today), name, Pick.SHARED);
        if (occasion == null && luck.isEmpty()) return null;
        if (!FriendStore.allowed(c, Budget.Kind.OCCASION)) return null;
        Line text = occasion;
        if (!luck.isEmpty()) {
            Line l = LifeEvents.luckMorning(luck.get(0), occasion == null ? name : "", Pick.SHARED);
            text = occasion == null ? l : Line.of(occasion.ta + " " + l.ta, occasion.en + " " + l.en);
            for (LifeEvent e : luck) e.lucked = true;
            FriendStore.save(c, b);
        }
        FriendStore.record(c, Budget.Kind.OCCASION);
        return text;
    }

    /** JVM dialogue harness: the morning line on {@link JarvisClock}'s day, in English and Tamil ({en, ta}), or null. */
    public static String[] morningLineNow(Context c) {
        Line l = morningLine(c, JarvisClock.today());
        return l == null ? null : new String[]{l.en, l.ta};
    }

    // ------------------------------------------------------------------ evening

    private static void evening(Context c) {
        long now = JarvisClock.millis();
        LifeBook b = FriendStore.book(c);
        LifeEvent e = eveningDue(c, b, now);
        if (e == null || FriendGate.blocker(c, false) != null) return;
        String name = FriendStore.name(c);
        b.asked(e, now);
        FriendStore.save(c, b);
        boolean started = Jarvis.converse(conv -> FriendFeature.followUp(conv, e, name));
        if (started) FriendStore.record(c, Budget.Kind.FOLLOW_UP);
    }

    /** The one life event in {@code b} whose 7:10 PM follow-up is due at {@code now} (follow-ups on, budget left), or null. */
    private static LifeEvent eveningDue(Context c, LifeBook b, long now) {
        if (!FriendStore.followUpsOn(c)) return null;
        LifeEvent e = b.due(now);
        return e == null || !FriendStore.allowed(c, Budget.Kind.FOLLOW_UP) ? null : e;
    }

    /**
     * JVM dialogue harness ("tick friend-evening"): the evening follow-up as the alarm runs it, on {@link JarvisClock},
     * started in {@code conv} (the alarm uses Jarvis.converse; the phone-state gate is left to the phone). False when
     * nothing is due.
     */
    public static boolean eveningInto(Context c, Conversation conv) {
        long now = JarvisClock.millis();
        LifeBook b = FriendStore.book(c);
        LifeEvent e = eveningDue(c, b, now);
        if (e == null) return false;
        b.asked(e, now);
        FriendStore.save(c, b);
        FriendFeature.followUp(conv, e, FriendStore.name(c));
        FriendStore.record(c, Budget.Kind.FOLLOW_UP);
        return true;
    }

    // ------------------------------------------------------------------ night and stretch

    private static void lateNight(Context c) {
        if (!FriendStore.nudgesOn(c) || !FriendGate.screenOn(c)) return;
        int hour = JarvisClock.calendar().get(Calendar.HOUR_OF_DAY);
        if (hour > 3) return;
        if (!FriendStore.allowed(c, Budget.Kind.LATE_NIGHT) || FriendGate.blocker(c, true) != null) return;
        FriendStore.record(c, Budget.Kind.LATE_NIGHT);
        deliver(c, NudgeText.lateNight(FriendStore.name(c), Pick.SHARED), true);
    }

    private static void stretch(Context c) {
        if (!FriendStore.nudgesOn(c)) return;
        long now = JarvisClock.millis();
        int hour = JarvisClock.calendar().get(Calendar.HOUR_OF_DAY);
        boolean day = hour >= 9 && hour < 23;
        long since = day ? Stretch.onSince(FriendStore.stretchSince(c), FriendStore.stretchChecked(c), now, FriendGate.screenOn(c)) : 0;
        FriendStore.setStretch(c, since, now);
        if (!Stretch.due(since, now)) return;
        if (!FriendStore.allowed(c, Budget.Kind.STRETCH) || FriendGate.blocker(c, false) != null) return;
        FriendStore.record(c, Budget.Kind.STRETCH);
        FriendStore.setStretch(c, now, now);
        deliver(c, NudgeText.stretch(FriendStore.name(c), Stretch.hours(since, now), Pick.SHARED), true);
    }

    // ------------------------------------------------------------------ saying it

    /** Speaks when allowed and idle; otherwise leaves a notification so nothing is lost. */
    private static void deliver(Context c, Line line, boolean mayTalk) {
        boolean ta = Jarvis.tamil(c);
        String text = testLabel(ta) + FriendStore.text(c, line, ta);
        boolean spoke = mayTalk && Jarvis.converse(conv -> conv.say(testLabel(conv.tamil()) + FriendStore.text(c, line, conv.tamil()), false, null));
        if (!spoke) Jarvis.notify(c, NOTIFY, ta ? "ஜார்விஸ்" : "Jarvis", text);
    }

    /** Debug fake time only: what Jarvis says or posts then is marked as a test, so it is never taken as real. */
    static String testLabel(boolean ta) {
        return JarvisClock.isActive() ? (ta ? "சோதனை நேரம்: " : "Test time: ") : "";
    }
}
