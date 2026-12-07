package com.example.voiceassistant.features.timetools;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Focus sessions (pomodoro): "start a focus session", "start pomodoro", "how long is left in my
 * focus session", "stop focus mode". 25 minutes focus + 5 minutes break, 4 rounds by default;
 * each change is spoken and shown as a notification. Avoids the word "timer", which the built-in
 * timer owns, and runs early because "stop focus mode" would otherwise end the conversation.
 */
public class FocusFeature implements Feature {
    @Override
    public String id() {
        return "focus";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return FocusPlan.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context();
        FocusPlan.Action action = FocusPlan.parse(command);
        FocusPlan running = FocusScheduler.load(ctx);
        long now = System.currentTimeMillis();
        if (action == FocusPlan.Action.STOP) {
            if (running == null) {
                c.reply(c.t("கவன அமர்வு எதுவும் நடக்கவில்லை.", "There's no focus session running."));
                return;
            }
            FocusPlan.Phase p = running.phaseAt(now);
            int done = p.kind == FocusPlan.PhaseKind.FOCUS ? p.round - 1 : p.round;
            FocusScheduler.stop(ctx);
            c.reply(c.t("கவன அமர்வு நிறுத்தப்பட்டது. நீங்கள் " + done + " சுற்றுகள் முடித்தீர்கள்.",
                    "Focus session stopped. You completed " + done + (done == 1 ? " round." : " rounds.")));
            return;
        }
        if (action == FocusPlan.Action.STATUS) {
            if (running == null) {
                c.reply(c.t("கவன அமர்வு எதுவும் நடக்கவில்லை. \"ஃபோகஸ் செஷன் தொடங்கு\" என்று சொல்லுங்கள்.",
                        "There's no focus session running. Say \"start a focus session\" to begin one."));
                return;
            }
            Phrase s = running.status(now);
            c.reply(c.t(s.tamil, s.english));
            return;
        }
        if (running != null) {
            Phrase s = running.status(now);
            c.reply(c.t("கவன அமர்வு ஏற்கனவே நடக்கிறது. " + s.tamil + " நிறுத்த \"ஃபோகஸ் மோடை நிறுத்து\" என்று சொல்லுங்கள்.",
                    "A focus session is already running. " + s.english + " Say \"stop focus mode\" to end it."));
            return;
        }
        int[] len = FocusPlan.customLengths(command);
        FocusPlan plan = new FocusPlan(now, len[0], len[1], len[2]);
        boolean exact = FocusScheduler.start(ctx, plan);
        String en = "Focus session started: " + len[0] + " minutes of focus, then a " + len[1]
                + " minute break, for " + SpokenDates.plural(len[2], "round") + ". I'll tell you when each break starts.";
        String ta = "கவன அமர்வு தொடங்கியது: " + len[0] + " நிமிடம் கவனம், பிறகு " + len[1] + " நிமிடம் ஓய்வு, மொத்தம் "
                + len[2] + " சுற்றுகள். ஒவ்வொரு ஓய்வு நேரத்தையும் நான் சொல்கிறேன்.";
        if (!exact) {
            en += " To get the alerts exactly on time, allow \"Alarms and reminders\" for Jarvis in Settings.";
            ta += " சரியான நேரத்தில் அறிவிக்க, Settings-இல் Jarvis-க்கு \"Alarms and reminders\" அனுமதியை இயக்குங்கள்.";
        }
        if (!FocusScheduler.canNotify(ctx)) {
            en += " Allow notifications for Jarvis in Settings to also see it in your notification bar.";
            ta += " அறிவிப்புப் பட்டியிலும் பார்க்க, Settings-இல் Jarvis-க்கு அறிவிப்பு அனுமதி கொடுங்கள்.";
        }
        // End the conversation so the assistant stops listening for follow-ups while you work.
        c.say(c.t(ta, en + " Good luck!"), false, null);
    }
}
