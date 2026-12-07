package com.example.voiceassistant.features.devkit;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.friend.FriendApi;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * The developer features' one alarm: heads-ups before a deploy or release, break reminders in work hours,
 * the 9:15 task note, on-call start and handover. It books the earliest of them and rebooks after each.
 * Speech only happens when Jarvis is free and the user is not busy (same gate as the friend features);
 * the notification always goes out.
 */
public final class DevClock {
    private DevClock() {}

    private static final String TAG = "DevClock";
    private static final int REQUEST = 0x7DE1;
    private static final int N_EVENT = 0x7DE2, N_BREAK = 0x7DE3, N_MORNING = 0x7DE4, N_ONCALL = 0x7DE5;

    /** App-start hook (boot starts the app too) and after any change. */
    public static void schedule(Context context) {
        try {
            book(context.getApplicationContext(), JarvisClock.millis());
        } catch (RuntimeException e) {
            warn("Could not book the developer alarm", e);
        }
    }

    /**
     * A failed alarm booking must never cost the spoken reply: the voice commands call {@link #schedule} before they
     * answer, and where logging itself is unavailable (the JVM dialogue harness's android.jar stubs) the log is skipped.
     */
    private static void warn(String what, RuntimeException e) {
        try {
            Log.w(TAG, what, e);
        } catch (RuntimeException ignored) {
            // no logger here
        }
    }

    static void book(Context c, long now) {
        ZoneId zone = ZoneId.systemDefault();
        long events = DevEvents.nextAlert(DevStore.events(c));
        long breaks = DevStore.breaksOn(c) ? DevStore.breaksNext(c) : -1;
        long morning = DevStore.morningOn(c) ? DevStore.morningNext(c) : -1;
        if (DevStore.morningOn(c) && morning <= 0) {
            morning = Rhythm.nextMorning(now, zone);
            DevStore.setMorningNext(c, morning);
        }
        long from = DevStore.onCallFrom(c);
        long to = DevStore.onCallTo(c);
        long start = -1;
        long handover = -1;
        if (from >= 0 && to >= 0) {
            if (DevStore.onCallStartDone(c) != from && Rhythm.onCallStart(LocalDate.ofEpochDay(from), zone) > now) start = Rhythm.onCallStart(LocalDate.ofEpochDay(from), zone);
            if (DevStore.onCallEndDone(c) != to) handover = Rhythm.onCallHandover(LocalDate.ofEpochDay(to), zone);
            if (handover >= 0 && handover < now - 6 * 3_600_000L) handover = -1; // missed by hours: not worth waking for
        }
        long next = Rhythm.earliest(events, breaks, morning, start, handover);
        if (next < 0) {
            Jarvis.cancel(c, Receiver.class, REQUEST);
            return;
        }
        // AlarmManager runs on the real clock: under a debug fake time, the real moment the fake clock reaches it.
        Jarvis.scheduleAt(c, Receiver.class, REQUEST, JarvisClock.toReal(Math.max(next, now + 3000)), null);
    }

    static void run(Context c) {
        boolean ta = Jarvis.tamil(c);
        for (Alert a : due(c, JarvisClock.millis(), ta)) {
            Jarvis.notify(c, a.id, a.title, a.text);
            if (a.speak) speak(c, a.text);
        }
    }

    /** One thing a wake-up gives: a notification, and spoken too when {@link #speak} is true. */
    public static final class Alert {
        public final int id;
        public final String title, text;
        public final boolean speak;

        Alert(int id, String title, String text, boolean speak) {
            this.id = id;
            this.title = title;
            this.text = text;
            this.speak = speak;
        }
    }

    /**
     * What a wake-up at {@code now} gives (deploy/release alerts, a break, the morning task note, on-call start and
     * handover), with the store updates it makes. No Android call: run() delivers the list, and the JVM dialogue harness
     * ("tick dev" in dialogues/journeys.dlg) replays it on the fake clock.
     */
    public static List<Alert> due(Context c, long now, boolean ta) {
        List<Alert> out = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();

        // deploys, releases, freezes
        List<DevEvents.Event> events = DevStore.events(c);
        List<DevEvents.Due> due = DevEvents.due(events, now);
        if (!due.isEmpty()) {
            // one message for the soonest due alert of each event
            List<DevEvents.Event> seen = new ArrayList<>();
            for (DevEvents.Due d : due) {
                if (seen.contains(d.event)) continue;
                seen.add(d.event);
                Say say = DevEvents.alertSay(d.event, d.index, now, zone);
                out.add(new Alert(N_EVENT + (int) (d.event.id % 7) * 16, "Deploy / release", say.pick(ta), true));
            }
            List<DevEvents.Event> after = DevEvents.markGiven(events, now);
            List<DevEvents.Event> keep = new ArrayList<>();
            for (DevEvents.Event e : after) if (e.at > now - 24 * 3_600_000L) keep.add(e);
            DevStore.setEvents(c, keep);
        }

        // break reminders
        if (DevStore.breaksOn(c) && DevStore.breaksNext(c) > 0 && DevStore.breaksNext(c) <= now + 60_000L) {
            int idx = DevStore.breaksIndex(c);
            Say say = Rhythm.breakSay(idx);
            out.add(new Alert(N_BREAK, ta ? "ஓய்வு நேரம்" : "Break time", say.pick(ta), true));
            int minutes = DevStore.breaksMinutes(c);
            DevStore.setBreaks(c, true, minutes, Rhythm.nextBreak(now, minutes, zone), idx + 1);
        }

        // the morning task note: notification only
        if (DevStore.morningOn(c) && DevStore.morningNext(c) > 0 && DevStore.morningNext(c) <= now + 60_000L) {
            List<Tasks.Task> all = DevStore.tasks(c);
            if (!Tasks.open(all).isEmpty()) {
                Say plate = Tasks.plate(all, today, 4);
                out.add(new Alert(N_MORNING, ta ? "இன்றைய வேலைகள்" : "Today's tasks", plate.pick(ta), false));
            }
            DevStore.setMorningNext(c, Rhythm.nextMorning(now, zone));
        }

        // on call: the shift start (that morning) and the handover note (morning of the last day)
        long from = DevStore.onCallFrom(c);
        long to = DevStore.onCallTo(c);
        if (from >= 0 && to >= 0) {
            long startDone = DevStore.onCallStartDone(c);
            long endDone = DevStore.onCallEndDone(c);
            long startAt = Rhythm.onCallStart(LocalDate.ofEpochDay(from), zone);
            long handoverAt = Rhythm.onCallHandover(LocalDate.ofEpochDay(to), zone);
            if (startDone != from && startAt <= now + 60_000L && startAt >= now - 2 * 3_600_000L) {
                Say say = new Say("Your on-call shift starts today and runs until " + DevDates.say(LocalDate.ofEpochDay(to), today).en + ". Keep your phone and laptop close.",
                        "உங்கள் on-call இன்று தொடங்கி " + DevDates.say(LocalDate.ofEpochDay(to), today).ta + " வரை நீடிக்கும். phone, laptop அருகில் வைத்திருங்கள்.");
                out.add(new Alert(N_ONCALL, "On call", say.pick(ta), true));
                startDone = from;
            }
            if (endDone != to && handoverAt <= now + 60_000L && handoverAt >= now - 6 * 3_600_000L) {
                Say say = new Say("Your on-call ends today. Write the handover notes: open incidents, what you changed, and what the next person should watch.",
                        "உங்கள் on-call இன்று முடிகிறது. handover குறிப்புகளை எழுதுங்கள்: திறந்த சம்பவங்கள், என்ன மாற்றினீர்கள், அடுத்தவர் எதைக் கவனிக்க வேண்டும்.");
                out.add(new Alert(N_ONCALL + 16, "On call", say.pick(ta), true));
                endDone = to;
            }
            DevStore.setOnCallDone(c, startDone, endDone);
        }
        return out;
    }

    /** Speaks only when Jarvis is resting and the user is not driving, in a call or in focus. */
    private static void speak(Context c, String text) {
        try {
            if (!FriendApi.mayStartConversation(c)) return;
            Jarvis.converse(conv -> conv.say(text, false, null));
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not speak", e);
        }
    }

    /** Fires at the next wake-up; books the one after. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            try {
                run(app);
            } catch (RuntimeException e) {
                Log.e(TAG, "Developer alarm failed", e);
            }
            schedule(app);
        }
    }
}
