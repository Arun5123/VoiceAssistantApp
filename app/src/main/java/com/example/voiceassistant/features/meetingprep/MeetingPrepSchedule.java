package com.example.voiceassistant.features.meetingprep;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.assist.EmailFlow;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Meeting prep's alarms. One alarm for the next meeting (10 minutes before it) plus an hourly
 * re-plan, so meetings added, moved or cancelled during the day are picked up. Each prep alarm
 * books the following meeting. On by default once the calendar can be read; "turn off meeting
 * prep" stops it.
 */
public final class MeetingPrepSchedule {
    private MeetingPrepSchedule() {}

    private static final String TAG = "MeetingPrep";
    static final String STORE = "meetingprep";
    private static final String KEY_ON = "on";
    private static final String KEY_DONE = "done";
    static final int REQUEST_PREP = 0x3E70;
    static final int REQUEST_REPLAN = 0x3E71;
    static final int NOTIFY_ID = 0x3E70;
    static final String EXTRA_KIND = "meetingprep_kind";
    static final String EXTRA_EVENT = "meetingprep_event";
    static final String EXTRA_START = "meetingprep_start";
    static final String KIND_PREP = "prep";
    static final String KIND_REPLAN = "replan";
    static final long LEAD_MS = 10 * 60_000L;
    private static final long REPLAN_MS = 60 * 60_000L;
    private static final long LOOK_AHEAD_MS = 36L * 60 * 60_000L;
    /** A meeting starting sooner than this when found is left alone (too late to prepare). */
    private static final long TOO_LATE_MS = 2 * 60_000L;
    private static final int MAX_HITS = 3;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    static boolean isOn(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_ON, true);
    }

    static void setOn(Context c, boolean on) {
        JsonStore.of(c, STORE).put(KEY_ON, on);
        if (on) {
            planAsync(c);
        } else {
            Jarvis.cancel(c, MeetingPrepReceiver.class, REQUEST_PREP);
            Jarvis.cancel(c, MeetingPrepReceiver.class, REQUEST_REPLAN);
            EXECUTOR.execute(() -> RecentMessages.clear(c.getApplicationContext()));
        }
    }

    /** App start and boot: plan on a background thread. */
    public static void planAsync(Context context) {
        Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> plan(app));
    }

    /** Background thread: book the next meeting's prep and the next re-plan. */
    static void plan(Context app) {
        try {
            if (!isOn(app)) return;
            long now = System.currentTimeMillis();
            Jarvis.scheduleAt(app, MeetingPrepReceiver.class, REQUEST_REPLAN, now + REPLAN_MS,
                    new Intent().putExtra(EXTRA_KIND, KIND_REPLAN));
            JSONArray done = JsonStore.of(app, STORE).array(KEY_DONE);
            for (MeetingMatcher.Meeting m : MeetingSources.upcoming(app, now + TOO_LATE_MS, now + LOOK_AHEAD_MS)) {
                if (contains(done, key(m))) continue;
                long at = Math.max(m.start - LEAD_MS, now + 5_000);
                Jarvis.scheduleAt(app, MeetingPrepReceiver.class, REQUEST_PREP, at, new Intent()
                        .putExtra(EXTRA_KIND, KIND_PREP).putExtra(EXTRA_EVENT, m.id).putExtra(EXTRA_START, m.start));
                return;
            }
            Jarvis.cancel(app, MeetingPrepReceiver.class, REQUEST_PREP);
        } catch (RuntimeException e) {
            Log.e(TAG, "plan failed", e);
        }
    }

    /** Background thread: the alarm for one meeting. */
    static void prep(Context app, long eventId, long start) {
        try {
            if (!isOn(app)) return;
            long now = System.currentTimeMillis();
            MeetingMatcher.Meeting meeting = null;
            for (MeetingMatcher.Meeting m : MeetingSources.upcoming(app, start - 1, start + 1)) {
                if (m.id == eventId) meeting = m;
            }
            if (meeting != null && meeting.start > now - 60_000L) {
                markDone(app, meeting);
                List<MeetingMatcher.Hit> hits = MeetingMatcher.related(meeting, MeetingSources.items(app), Jarvis.ownerName(app), MAX_HITS);
                // A plain reminder ("Dentist") with nothing related: the calendar's own alert is enough.
                if (!meeting.attendees.isEmpty() || !hits.isEmpty()) {
                    MeetingMatcher.Meeting m = meeting;
                    MainThread.get().post(() -> speak(app, m, hits));
                }
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "prep failed", e);
        } finally {
            plan(app);
        }
    }

    /** Main thread: speak when idle, else a notification (there's no time to retry). */
    private static void speak(Context app, MeetingMatcher.Meeting m, List<MeetingMatcher.Hit> hits) {
        boolean tamil = Jarvis.tamil(app);
        long now = System.currentTimeMillis();
        String text = MeetingPrepText.compose(m, hits, now, tamil);
        boolean talking = Jarvis.converse(c -> tell(c, m, hits, text));
        if (!talking) Jarvis.notify(app, NOTIFY_ID, tamil ? "கூட்டத்துக்குத் தயாராக" : "Meeting prep", text);
    }

    /** Speaks the prep, then offers to look for that person's emails (after a yes). */
    static void tell(com.example.voiceassistant.utils.Conversation c, MeetingMatcher.Meeting m, List<MeetingMatcher.Hit> hits, String text) {
        String person = MeetingPrepText.mainPerson(m, hits);
        if (person.isEmpty()) {
            c.reply(text);
            return;
        }
        c.ask(text + " " + c.t(person + " அனுப்பிய மின்னஞ்சல்களைப் பார்க்கட்டுமா?", "Shall I check your email for anything from " + person + "?"),
                reply -> {
                    if (c.isYes(reply)) {
                        EmailFlow.start(c, "any emails from " + person);
                        return true;
                    }
                    if (c.isNo(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:no need|not now|later|skip|thanks|thank you)\\b.*")) {
                        c.reply(c.t("சரி, கூட்டம் நன்றாக நடக்கட்டும்!", "Okay, have a good meeting!"));
                        return true;
                    }
                    return false;
                });
    }

    static String key(MeetingMatcher.Meeting m) {
        return m.id + "@" + m.start;
    }

    private static boolean contains(JSONArray a, String key) {
        for (int i = 0; i < a.length(); i++) if (key.equals(a.optString(i))) return true;
        return false;
    }

    private static synchronized void markDone(Context app, MeetingMatcher.Meeting m) {
        JsonStore s = JsonStore.of(app, STORE);
        JSONArray old = s.array(KEY_DONE);
        JSONArray kept = new JSONArray();
        for (int i = Math.max(0, old.length() - 29); i < old.length(); i++) kept.put(old.optString(i));
        kept.put(key(m));
        s.put(KEY_DONE, kept);
    }

    /** "Prep me for my next meeting": the next timed meeting in the next 12 hours, whenever it is. */
    static void prepNow(com.example.voiceassistant.utils.Conversation c) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        EXECUTOR.execute(() -> {
            String reply = null;
            MeetingMatcher.Meeting next = null;
            List<MeetingMatcher.Hit> hits = null;
            try {
                if (!com.example.voiceassistant.assist.CalendarHelper.hasPermission(app)) {
                    reply = tamil ? "நாட்காட்டியைப் படிக்க அனுமதி தேவை. அமைப்புகளில் Calendar அனுமதியை இயக்குங்கள்."
                            : "I need calendar access for that. Please allow Calendar for Jarvis in Settings.";
                } else {
                    long now = System.currentTimeMillis();
                    List<MeetingMatcher.Meeting> list = MeetingSources.upcoming(app, now - 5 * 60_000L, now + 12L * 60 * 60_000L);
                    if (list.isEmpty()) {
                        reply = tamil ? "அடுத்த 12 மணி நேரத்தில் கூட்டங்கள் எதுவும் இல்லை." : "You have no meetings in the next 12 hours.";
                    } else {
                        next = list.get(0);
                        hits = MeetingMatcher.related(next, MeetingSources.items(app), Jarvis.ownerName(app), MAX_HITS);
                    }
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "prep now failed", e);
                reply = tamil ? "மன்னிக்கவும், நாட்காட்டியைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your calendar just now.";
            }
            String r = reply;
            MeetingMatcher.Meeting m = next;
            List<MeetingMatcher.Hit> h = hits;
            MainThread.get().post(() -> {
                if (r != null) c.reply(r);
                else tell(c, m, h, MeetingPrepText.compose(m, h, System.currentTimeMillis(), c.tamil()));
            });
        });
    }
}
