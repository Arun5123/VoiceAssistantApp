package com.example.voiceassistant.features.morning;

import com.example.voiceassistant.utils.JarvisClock;
import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.GreetingFlow;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.SpeechProcessor;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * The talking morning: the first time the phone is unlocked between 5 and 11 AM, Jarvis says
 * "Good morning, Arun! Did you sleep well?", reacts, reads today's calendar and offers the
 * weather. Once a day; only while Jarvis is idle. "Good morning" in the morning runs the same
 * flow; "stop the morning check-in" / "start the morning check-in" turn it off and on.
 *
 * <p>When the app's own greeting (GreetingFlow, first app open) already asked how the user is
 * today, the sleep question and the Thirukkural are left out. After the check-in, opening the app
 * no longer starts a second greeting by itself (the mic button still greets as before).
 */
public final class MorningCheckIn {
    private MorningCheckIn() {}

    private static final String TAG = "MorningCheckIn";
    private static final String STORE = "morning";
    private static final String KEY_ON = "on";
    private static final String KEY_LAST_DAY = "last_day";

    private static volatile GreetingFlow.CommandRunner runner;

    /** How the check-in runs "what's the weather" (the service passes speechProcessor::processCommand). */
    public static void setRunner(GreetingFlow.CommandRunner commandRunner) {
        runner = commandRunner;
    }

    /**
     * The phone was unlocked (ACTION_USER_PRESENT, main thread). Starts the morning check-in when
     * it's 5-11 AM, it's on, it hasn't run today and Jarvis is idle. True when it started.
     */
    public static boolean onUnlock(Context context) {
        try {
            Context app = context.getApplicationContext();
            if (!dueOnUnlock(app)) return false;
            boolean greeted = greetedToday(app);
            boolean started = Jarvis.converse(c -> run(c, app, !greeted));
            if (started) markRan(app);
            return started;
        } catch (RuntimeException e) {
            Log.e(TAG, "Morning check-in failed", e);
            return false;
        }
    }

    /**
     * Whether an unlock now (on {@link JarvisClock}) starts the check-in: it is on, it has not run today and it is 5-11 AM.
     * Pure over the stores, so the JVM dialogue harness replays it ("due morning" in dialogues/journeys.dlg).
     */
    public static boolean dueOnUnlock(Context app) {
        return isOn(app) && !ranToday(app) && MorningText.inUnlockWindow(JarvisClock.calendar().get(Calendar.HOUR_OF_DAY));
    }

    /** Whether today's morning check-in has already happened (by unlock or "good morning"). */
    public static boolean ranToday(Context context) {
        return today().equals(JsonStore.of(context, STORE).string(KEY_LAST_DAY, ""));
    }

    static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, true);
    }

    static void setOn(Context context, boolean on) {
        JsonStore.of(context, STORE).put(KEY_ON, on);
    }

    /** "Good morning" said in the morning: the same flow (the sleep question only once a day). */
    static void fromVoice(Conversation c) {
        Context app = c.context().getApplicationContext();
        boolean askSleep = !ranToday(app) && !greetedToday(app);
        markRan(app);
        run(c, app, askSleep);
    }

    private static void run(Conversation c, Context app, boolean askSleep) {
        MorningFlow.Plan p = new MorningFlow.Plan();
        p.name = Jarvis.ownerName(app);
        p.askSleep = askSleep;
        p.offerKural = askSleep; // the greeting gives the Thirukkural together with "how are you"
        p.agenda = ready -> loadAgenda(app, ready);
        p.runner = runnerFor(c);
        p.tz = TimeZone.getDefault();
        MorningFlow.start(c, p);
    }

    /** The service's runner, else the conversation itself when it can run commands. */
    private static GreetingFlow.CommandRunner runnerFor(Conversation c) {
        GreetingFlow.CommandRunner r = runner;
        if (r != null) return r;
        if (c instanceof SpeechProcessor) return ((SpeechProcessor) c)::processCommand;
        return null;
    }

    /** Today's events from now on, read off the main thread; null without calendar permission. */
    private static void loadAgenda(Context app, java.util.function.Consumer<List<MorningText.Event>> ready) {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            ready.accept(null);
            return;
        }
        new Thread(() -> {
            List<MorningText.Event> events;
            try {
                long now = System.currentTimeMillis();
                Calendar end = Calendar.getInstance();
                end.add(Calendar.DAY_OF_MONTH, 1);
                end.set(Calendar.HOUR_OF_DAY, 0);
                end.set(Calendar.MINUTE, 0);
                end.set(Calendar.SECOND, 0);
                end.set(Calendar.MILLISECOND, 0);
                events = MorningText.todays(query(app, now, end.getTimeInMillis()), now, TimeZone.getDefault());
            } catch (SecurityException e) {
                events = null; // permission taken away meanwhile: say which button to tap
            } catch (RuntimeException e) {
                Log.w(TAG, "Calendar read failed", e);
                events = new ArrayList<>();
            }
            List<MorningText.Event> result = events;
            MainThread.get().post(() -> ready.accept(result));
        }, "morning-agenda").start();
    }

    /**
     * Instances overlapping [from, to) with their end, so a multi-day all-day event covering today
     * is kept. The same holiday in several calendars is listed once.
     */
    private static List<MorningText.Event> query(Context app, long from, long to) {
        List<MorningText.Event> out = new ArrayList<>();
        Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, from);
        ContentUris.appendId(uri, to);
        String[] projection = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY};
        Set<String> seen = new HashSet<>();
        try (Cursor c = app.getContentResolver().query(uri.build(), projection, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            while (c != null && c.moveToNext()) {
                String title = c.getString(0);
                long begin = c.getLong(1);
                if (seen.add(title + "|" + begin)) out.add(new MorningText.Event(title, begin, c.getLong(2), c.getInt(3) != 0));
            }
        }
        return out;
    }

    private static void markRan(Context app) {
        String today = today();
        JsonStore.of(app, STORE).put(KEY_LAST_DAY, today);
        // The app's own once-a-day greeting would ask "how are you" again on the next open.
        greetings(app).edit().putString("last_auto_day", today).apply();
    }

    /** The app's greeting (GreetingFlow) or "how are you" (SmallTalk) already happened today. */
    static boolean greetedToday(Context app) {
        String today = today();
        return today.equals(greetings(app).getString("last_day", ""))
                || today.equals(app.getSharedPreferences("SmallTalk", Context.MODE_PRIVATE).getString("asked_day", ""));
    }

    private static SharedPreferences greetings(Context app) {
        return app.getSharedPreferences("Greetings", Context.MODE_PRIVATE);
    }

    private static String today() {
        return MorningText.dayKey(JarvisClock.calendar());
    }
}
