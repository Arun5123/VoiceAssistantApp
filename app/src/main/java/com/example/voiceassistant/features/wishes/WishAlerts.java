package com.example.voiceassistant.features.wishes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.briefing.ContactDates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The morning birthday/anniversary check: at 9 AM, when someone in the contacts or the calendar
 * celebrates today, Jarvis says so (when it's idle) and offers a personal wish; tomorrow's dates
 * come as a heads-up. Busy at 9: tries again every half hour until noon, then leaves a notification.
 * "Turn off birthday alerts" stops it.
 */
public final class WishAlerts {
    private WishAlerts() {}

    private static final String TAG = "WishAlerts";
    static final String STORE = "wishes";
    private static final String KEY_ON = "morning_on";
    private static final String KEY_LAST_DAY = "last_day";
    static final int HOUR = 9;
    private static final int REQUEST = 0x5A11;
    private static final int REQUEST_RETRY = 0x5A12;
    private static final int NOTIFICATION_ID = 0x5A13;
    private static final long RETRY_MS = 30 * 60_000L;
    /** A late alarm (phone off, Doze) after this hour stays quiet: it's no longer the morning. */
    static final int LAST_HOUR = 13;
    static final int LAST_RETRY_HOUR = 12;

    /** Books the next 9 AM (app start, boot, each morning). Nothing while turned off. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!isOn(app)) return;
        Jarvis.scheduleDaily(app, MorningReceiver.class, REQUEST, HOUR, 0);
    }

    public static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, true);
    }

    public static void setOn(Context context, boolean on) {
        Context app = context.getApplicationContext();
        JsonStore.of(app, STORE).put(KEY_ON, on);
        if (on) {
            schedule(app);
        } else {
            Jarvis.cancel(app, MorningReceiver.class, REQUEST);
            Jarvis.cancel(app, MorningReceiver.class, REQUEST_RETRY);
        }
    }

    /** The 9 AM alarm (and its retries). Registered in the manifest. */
    public static class MorningReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            try {
                if (!intent.getBooleanExtra("retry", false)) schedule(app);
                if (!isOn(app)) return;
            } catch (RuntimeException e) {
                Log.e(TAG, "Scheduling failed", e);
                return;
            }
            PendingResult pending = goAsync();
            People.WORK.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Morning check failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }

    /** Background thread: reads today's and tomorrow's dates and offers the wishes on the main thread. */
    static void check(Context app) {
        Calendar now = Calendar.getInstance();
        if (!inMorning(now.get(Calendar.HOUR_OF_DAY))) return;
        JsonStore store = JsonStore.of(app, STORE);
        long today = LocalDate.now().toEpochDay();
        if (store.number(KEY_LAST_DAY, -1) == today) return;

        List<ContactDates.Upcoming> soon = CelebrationSource.within(app, 0, 1, -1);
        List<ContactDates.Upcoming> todays = new ArrayList<>();
        List<ContactDates.Upcoming> tomorrows = new ArrayList<>();
        for (ContactDates.Upcoming u : soon) (u.days == 0 ? todays : tomorrows).add(u);
        if (todays.isEmpty() && tomorrows.isEmpty()) {
            store.put(KEY_LAST_DAY, today);
            return;
        }
        List<WishFlow.Person> people = WishesFeature.persons(todays, todays.isEmpty() ? null : CelebrationSource.phonesById(app));
        String leadTa = morningLead(todays, tomorrows, true);
        String leadEn = morningLead(todays, tomorrows, false);
        boolean retryLeft = beforeLastRetry(now);
        MainThread.get().post(() -> {
            boolean started = Jarvis.converse(c -> WishFlow.offer(c, c.tamil() ? leadTa : leadEn, people));
            if (started) {
                store.put(KEY_LAST_DAY, today);
            } else if (retryLeft) {
                Intent retry = new Intent().putExtra("retry", true);
                Jarvis.scheduleAt(app, MorningReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS, retry);
            } else {
                store.put(KEY_LAST_DAY, today);
                if (!todays.isEmpty()) {
                    boolean tamil = Jarvis.tamil(app);
                    Jarvis.notify(app, NOTIFICATION_ID, tamil ? "இன்றைய வாழ்த்துகள்" : "Wishes today",
                            (tamil ? leadTa : leadEn) + (tamil ? " வாழ்த்து எழுத 'Jarvis, பிறந்தநாள் வாழ்த்து அனுப்பு' என்று சொல்லுங்கள்."
                                    : " Say \"send a birthday wish\" and I'll write one."));
                }
            }
        });
    }

    // ------------------------------------------------------------------ pure helpers

    /** "Good morning! It's Ravi's birthday today. Heads-up: Priya's anniversary is tomorrow." */
    static String morningLead(List<ContactDates.Upcoming> today, List<ContactDates.Upcoming> tomorrow, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        String line = Celebrations.todayLine(today, tamil);
        if (!line.isEmpty()) sb.append(line);
        String next = tomorrowLine(tomorrow, tamil);
        if (!next.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(next);
        }
        return sb.toString();
    }

    /** "Heads-up: Priya's birthday is tomorrow." */
    static String tomorrowLine(List<ContactDates.Upcoming> tomorrow, boolean tamil) {
        List<String> b = new ArrayList<>();
        List<String> a = new ArrayList<>();
        for (ContactDates.Upcoming u : tomorrow) (u.entry.kind == ContactDates.ANNIVERSARY ? a : b).add(ContactDates.firstName(u.entry.name));
        if (b.isEmpty() && a.isEmpty()) return "";
        if (tamil) {
            List<String> s = new ArrayList<>();
            if (!b.isEmpty()) s.add(Celebrations.join(b, true) + " பிறந்தநாள்");
            if (!a.isEmpty()) s.add(Celebrations.join(a, true) + " திருமண நாள்");
            return "நாளை " + String.join(", ", s) + ".";
        }
        List<String> s = new ArrayList<>();
        if (!b.isEmpty()) s.add(Celebrations.possessive(Celebrations.join(b, false)) + " birthday");
        if (!a.isEmpty()) s.add(Celebrations.possessive(Celebrations.join(a, false)) + " anniversary");
        return "Heads-up: " + String.join(" and ", s) + (s.size() > 1 ? " are" : " is") + " tomorrow.";
    }

    static boolean inMorning(int hour) {
        return hour >= HOUR - 1 && hour < LAST_HOUR;
    }

    static boolean beforeLastRetry(Calendar now) {
        return now.get(Calendar.HOUR_OF_DAY) < LAST_RETRY_HOUR;
    }
}
