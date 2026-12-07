package com.example.voiceassistant.features.timetools;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * A voice stopwatch: "start a stopwatch", "how long has it been", "pause / resume / reset the
 * stopwatch", "stop the stopwatch". The start time is saved, so it keeps counting if the assistant
 * restarts or the phone reboots. Runs before the built-ins because "stop the stopwatch" would
 * otherwise end the conversation and "start ..." would try to open an app.
 */
public class StopwatchFeature implements Feature {
    private static final String PREFS = "TimeToolsStopwatch";

    @Override
    public String id() {
        return "stopwatch";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        Context ctx = ApplicationClass.getAppContext();
        boolean active = ctx != null && load(ctx).active;
        return StopwatchState.parse(command, active) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context();
        StopwatchState s = load(ctx);
        StopwatchState.Action action = StopwatchState.parse(command, s.active);
        long now = System.currentTimeMillis();
        if (action == null) action = StopwatchState.Action.STATUS;
        switch (action) {
            case START:
                if (s.running()) {
                    long secs = s.elapsed(now) / 1000;
                    c.reply(c.t("ஸ்டாப்வாட்ச் ஏற்கனவே ஓடுகிறது: " + SpokenDates.durationTa(secs)
                                    + ". புதிதாகத் தொடங்க \"ஸ்டாப்வாட்சை ரீசெட் செய்\" என்று சொல்லுங்கள்.",
                            "The stopwatch is already running at " + SpokenDates.durationEn(secs)
                                    + ". Say \"reset the stopwatch\" to start over."));
                    return;
                }
                if (s.paused()) {
                    save(ctx, s.resume(now));
                    c.reply(c.t("ஸ்டாப்வாட்ச் மீண்டும் தொடர்கிறது.", "Stopwatch resumed."));
                    return;
                }
                save(ctx, s.start(now));
                c.reply(c.t("ஸ்டாப்வாட்ச் தொடங்கியது. எவ்வளவு நேரம் ஆனது என்று எப்போது வேண்டுமானாலும் கேளுங்கள்.",
                        "Stopwatch started. Ask me \"how long has it been\" any time."));
                return;
            case RESET:
                save(ctx, StopwatchState.idle().start(now));
                c.reply(c.t("ஸ்டாப்வாட்ச் பூஜ்ஜியத்திலிருந்து மீண்டும் தொடங்கியது.",
                        "Stopwatch reset and started again from zero."));
                return;
            case PAUSE:
                if (!s.running()) {
                    noStopwatch(c, s);
                    return;
                }
                StopwatchState paused = s.pause(now);
                save(ctx, paused);
                c.reply(c.t("ஸ்டாப்வாட்ச் " + SpokenDates.durationTa(paused.elapsed(now) / 1000)
                                + " இல் இடைநிறுத்தப்பட்டது.",
                        "Stopwatch paused at " + SpokenDates.durationEn(paused.elapsed(now) / 1000) + "."));
                return;
            case RESUME:
                if (!s.paused()) {
                    noStopwatch(c, s);
                    return;
                }
                save(ctx, s.resume(now));
                c.reply(c.t("ஸ்டாப்வாட்ச் மீண்டும் தொடர்கிறது.", "Stopwatch resumed."));
                return;
            case STOP:
                if (!s.active) {
                    noStopwatch(c, s);
                    return;
                }
                long total = s.elapsed(now) / 1000;
                save(ctx, s.stop());
                c.reply(c.t("ஸ்டாப்வாட்ச் நிறுத்தப்பட்டது: மொத்தம் " + SpokenDates.durationTa(total) + ".",
                        "Stopwatch stopped at " + SpokenDates.durationEn(total) + "."));
                return;
            case STATUS:
            default:
                if (!s.active) {
                    noStopwatch(c, s);
                    return;
                }
                long secs = s.elapsed(now) / 1000;
                c.reply(s.paused()
                        ? c.t("ஸ்டாப்வாட்ச் " + SpokenDates.durationTa(secs) + " இல் இடைநிறுத்தத்தில் உள்ளது.",
                                "The stopwatch is paused at " + SpokenDates.durationEn(secs) + ".")
                        : c.t(SpokenDates.durationTa(secs) + " ஆகிவிட்டது.",
                                "It's been " + SpokenDates.durationEn(secs) + "."));
        }
    }

    private static void noStopwatch(Conversation c, StopwatchState s) {
        if (s.running()) {
            c.reply(c.t("ஸ்டாப்வாட்ச் ஏற்கனவே ஓடுகிறது.", "The stopwatch is already running."));
            return;
        }
        if (s.paused()) {
            long secs = s.elapsed(System.currentTimeMillis()) / 1000;
            c.reply(c.t("ஸ்டாப்வாட்ச் ஏற்கனவே " + SpokenDates.durationTa(secs) + " இல் இடைநிறுத்தத்தில் உள்ளது.",
                    "The stopwatch is already paused at " + SpokenDates.durationEn(secs) + "."));
            return;
        }
        c.reply(c.t("ஸ்டாப்வாட்ச் எதுவும் ஓடவில்லை. \"ஸ்டாப்வாட்ச் தொடங்கு\" என்று சொல்லுங்கள்.",
                "There's no stopwatch running. Say \"start a stopwatch\" to begin."));
    }

    static StopwatchState load(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new StopwatchState(p.getLong("since", 0), p.getLong("banked", 0), p.getBoolean("active", false));
    }

    private static void save(Context ctx, StopwatchState s) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("since", s.runningSince)
                .putLong("banked", s.bankedMillis)
                .putBoolean("active", s.active)
                .apply();
    }
}
