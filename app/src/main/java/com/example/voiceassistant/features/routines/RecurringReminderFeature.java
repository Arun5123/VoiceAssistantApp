package com.example.voiceassistant.features.routines;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;
import com.example.voiceassistant.utils.TimeParser;

import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * "Remind me to take my BP tablet every day at 8 am", "every Monday at 9 am remind me to submit the
 * report", "remind me every 3 hours to stand up". Runs before the built-in one-time reminder, so it
 * only claims commands that name a repetition.
 */
public class RecurringReminderFeature implements Feature {
    private static final String TAG = "RecurringReminder";

    /** "Drink water" reminders belong to another feature; watering plants is still ours. */
    private static final Pattern WATER = Pattern.compile(
            "\\b(?:water|hydrate|hydration|hydrated)\\b(?!\\s+(?:the|my|plants?|garden|lawn|flowers?|trees?|pots?))");

    @Override
    public String id() {
        return "routines.recurring";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return RecurrenceParser.isRecurringReminder(command)
                && ReminderCommands.classify(command) == ReminderCommands.Action.NONE
                && !WATER.matcher(command).find();
    }

    @Override
    public void handle(Conversation c, String command) {
        RecurrenceParser.Result r = RecurrenceParser.parse(command, c.original(),
                System.currentTimeMillis(), TimeZone.getDefault());
        if (r == null) {
            // Only "set a recurring reminder": ask how often.
            String task = RecurrenceParser.task(command.toLowerCase());
            c.ask(c.t("எவ்வளவு அடிக்கடி நினைவூட்ட வேண்டும்? உதாரணமாக, தினமும் காலை 8 மணிக்கு.",
                    "How often? For example, every day at 8 AM."), reply -> {
                RecurrenceParser.Result again = RecurrenceParser.parse(reply, c.original(),
                        System.currentTimeMillis(), TimeZone.getDefault());
                if (again == null) {
                    if (TextMatcher.wordCount(reply) > 6) return false;
                    c.reply(c.t("மன்னிக்கவும், எவ்வளவு அடிக்கடி என்று புரியவில்லை.",
                            "Sorry, I didn't catch how often. Try saying, remind me every day at 8 AM to take my tablet."));
                    return true;
                }
                proceed(c, again.recurrence, again.task.isEmpty() ? task : again.task);
                return true;
            });
            return;
        }
        proceed(c, r.recurrence, r.task);
    }

    private void proceed(Conversation c, Recurrence rec, String task) {
        if (rec.kind == Recurrence.Kind.INTERVAL && (rec.intervalMinutes < Recurrence.MIN_INTERVAL_MINUTES
                || rec.intervalMinutes > Recurrence.MAX_INTERVAL_MINUTES)) {
            c.reply(c.t("15 நிமிடம் முதல் 12 மணி நேரம் வரையிலான இடைவெளியில் மட்டுமே நினைவூட்ட முடியும்.",
                    "I can repeat a reminder from every 15 minutes up to every 12 hours."));
            return;
        }
        if (task == null || task.isEmpty()) {
            c.ask(c.t("எதைப் பற்றி நினைவூட்ட வேண்டும்?", "What should I remind you about?"), reply -> {
                String t = RecurrenceParser.task(reply.toLowerCase());
                if (t.isEmpty()) t = reply.trim();
                if (t.isEmpty()) return false;
                proceed(c, rec, t);
                return true;
            });
            return;
        }
        if (!rec.hasTime() && rec.kind != Recurrence.Kind.INTERVAL) {
            c.ask(c.t("எந்த நேரத்தில் நினைவூட்ட வேண்டும்?", "At what time should I remind you?"), reply -> {
                int[] time = timeIn(reply, c);
                if (time == null) {
                    if (TextMatcher.wordCount(reply) > 5) return false;
                    c.reply(c.t("மன்னிக்கவும், நேரம் புரியவில்லை. மீண்டும் சொல்லுங்கள்.",
                            "Sorry, I didn't catch the time. Please say the reminder again with a time."));
                    return true;
                }
                proceed(c, rec.withTime(time[0], time[1]), task);
                return true;
            });
            return;
        }
        if (isDuplicate(c.context(), task, rec)) {
            c.reply(c.t("இந்த நினைவூட்டல் ஏற்கனவே அமைக்கப்பட்டுள்ளது.",
                    "You already have that reminder."));
            return;
        }
        String spoken = RecurrenceParser.forSpeech(task);
        if (c.tamil()) {
            SafeTranslate.toTamil(spoken, (ta, ok) -> confirm(c, rec, task, ok ? ta : spoken));
        } else {
            confirm(c, rec, task, "");
        }
    }

    private void confirm(Conversation c, Recurrence rec, String task, String taskTamil) {
        String spoken = RecurrenceParser.forSpeech(task);
        String question = c.t(
                rec.describeTamil() + " \"" + taskTamil + "\" என்று நினைவூட்டுகிறேன். அமைக்கட்டுமா?",
                ReminderCommands.capitalize(rec.describe()) + " I'll remind you to " + spoken + ". Shall I set it?");
        c.ask(question, reply -> {
            if (c.isYes(reply)) {
                save(c, rec, task, taskTamil);
                return true;
            }
            if (c.isNo(reply)) {
                // "No, at 9 am" corrects the time instead of dropping the reminder.
                int[] time = timeIn(reply, c);
                if (time != null && rec.kind != Recurrence.Kind.INTERVAL) {
                    confirm(c, rec.withTime(time[0], time[1]), task, taskTamil);
                    return true;
                }
                c.reply(c.t("சரி, அமைக்கவில்லை.", "Okay, I won't set it."));
                return true;
            }
            int[] time = timeIn(reply, c);
            if (time != null && rec.kind != Recurrence.Kind.INTERVAL && TextMatcher.wordCount(reply) <= 6) {
                confirm(c, rec.withTime(time[0], time[1]), task, taskTamil);
                return true;
            }
            return false;
        });
    }

    private void save(Conversation c, Recurrence rec, String task, String taskTamil) {
        Context ctx = c.context();
        try {
            RoutineScheduler.add(ctx, task, taskTamil, rec);
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not schedule routine", e);
            c.reply(c.t("மன்னிக்கவும், நினைவூட்டலை அமைக்க முடியவில்லை.",
                    "Sorry, I couldn't set that reminder."));
            return;
        }
        String spoken = RecurrenceParser.forSpeech(task);
        String done = c.t("சரி, " + rec.describeTamil() + " நினைவூட்டுகிறேன்.",
                "Done. I'll remind you to " + spoken + " " + rec.describe() + ".");
        if (!RoutineScheduler.canNotify(ctx)) {
            // Without notifications the reminder is only spoken while I'm listening; open that screen.
            c.say(done + " " + c.t("நினைவூட்டல் அறிவிப்பாகவும் வர, ஜார்விஸுக்கு அறிவிப்புகளை அனுமதியுங்கள். அந்த அமைப்பைத் திறக்கிறேன்.",
                            "So it also shows up as a notification, please allow notifications for Jarvis. I'm opening that setting."),
                    false, () -> {
                        try {
                            ctx.startActivity(RoutineScheduler.notificationSettings(ctx));
                        } catch (RuntimeException e) {
                            Log.w(TAG, "No notification settings screen", e);
                        }
                    });
            return;
        }
        if (RoutineScheduler.canScheduleExact(ctx)) {
            c.reply(done);
            return;
        }
        // Without "Alarms & reminders" access Android may delay the reminder; open that screen.
        c.say(done + " " + c.t("சரியான நேரத்தில் ஒலிக்க, ஜார்விஸுக்கு 'அலாரங்கள் மற்றும் நினைவூட்டல்கள்' அனுமதியை இயக்குங்கள். அந்த அமைப்பைத் திறக்கிறேன்.",
                        "To make sure it rings on time, please allow Alarms and reminders for Jarvis. I'm opening that setting."),
                false, () -> {
                    try {
                        ctx.startActivity(RoutineScheduler.exactAlarmSettings(ctx));
                    } catch (RuntimeException e) {
                        Log.w(TAG, "No exact-alarm settings screen", e);
                    }
                });
    }

    private static boolean isDuplicate(Context ctx, String task, Recurrence rec) {
        for (RoutineStore.Entry e : RoutineStore.all(ctx)) {
            if (e.recurrence.equals(rec) && e.text.equalsIgnoreCase(task)) return true;
        }
        return false;
    }

    /** A clock time in the reply, also read from the untranslated Tamil words. */
    private static int[] timeIn(String reply, Conversation c) {
        int[] t = RecurrenceParser.clock(reply.toLowerCase());
        if (t == null && c.original() != null) t = TimeParser.parseClockTime(c.original());
        return t;
    }
}
