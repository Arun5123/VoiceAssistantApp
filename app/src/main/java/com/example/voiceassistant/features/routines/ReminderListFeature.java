package com.example.voiceassistant.features.routines;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

/**
 * "What are my reminders", "cancel the BP tablet reminder", "stop reminding me to stand up",
 * "delete all reminders". Covers both the recurring reminders and the built-in one-time ones, and
 * always confirms before deleting.
 */
public class ReminderListFeature implements Feature {
    private static final int MAX_OPTIONS = 6;

    @Override
    public String id() {
        return "routines.list";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;   // the built-in reminder command grabs anything containing "reminder"
    }

    @Override
    public boolean matches(String command) {
        ReminderCommands.Action a = ReminderCommands.classify(command);
        return a == ReminderCommands.Action.LIST || a == ReminderCommands.Action.CANCEL
                || a == ReminderCommands.Action.CANCEL_ALL;
    }

    @Override
    public void handle(Conversation c, String command) {
        List<ReminderCommands.Item> items = ReminderCommands.sorted(load(c.context()));
        switch (ReminderCommands.classify(command)) {
            case LIST:
                list(c, items);
                break;
            case CANCEL_ALL:
                cancelAll(c, items);
                break;
            default:
                cancel(c, items, ReminderCommands.cancelQuery(command));
                break;
        }
    }

    // ------------------------------------------------------------------ list

    private void list(Conversation c, List<ReminderCommands.Item> items) {
        Context ctx = c.context();
        boolean hourly = RoutineStore.isHourlyOn(ctx);
        if (!c.tamil() || items.isEmpty()) {
            c.reply(ReminderCommands.listSpeech(items, hourly, c.tamil(), null));
            return;
        }
        // Tamil: use the Tamil wording saved with recurring reminders; translate the rest on the phone in one go.
        List<String> tamil = new ArrayList<>();
        List<Integer> missing = new ArrayList<>();
        StringBuilder toTranslate = new StringBuilder();
        for (int i = 0; i < items.size() && i < MAX_OPTIONS; i++) {
            String ta = tamilText(ctx, items.get(i));
            tamil.add(ta);
            if (ta == null) {
                missing.add(i);
                if (toTranslate.length() > 0) toTranslate.append('\n');
                toTranslate.append(RecurrenceParser.forSpeech(items.get(i).text));
            }
        }
        if (missing.isEmpty()) {
            c.reply(ReminderCommands.listSpeech(items, hourly, true, tamil));
            return;
        }
        SafeTranslate.toTamil(toTranslate.toString(), (text, ok) -> {
            List<String> parts = Arrays.asList(text.split("\n"));
            if (ok && parts.size() == missing.size()) {
                for (int j = 0; j < missing.size(); j++) tamil.set(missing.get(j), parts.get(j).trim());
            }
            c.reply(ReminderCommands.listSpeech(items, hourly, true, tamil));
        });
    }

    // ------------------------------------------------------------------ cancel

    private void cancel(Conversation c, List<ReminderCommands.Item> items, String query) {
        if (items.isEmpty()) {
            c.reply(c.t("ரத்து செய்ய எந்த நினைவூட்டலும் இல்லை.", "You have no reminders to cancel."));
            return;
        }
        List<ReminderCommands.Item> found = ReminderCommands.match(items, query);
        if (found.isEmpty()) {
            c.reply(c.t("\"" + query + "\" பற்றிய நினைவூட்டல் எதுவும் இல்லை. உங்கள் நினைவூட்டல்களைக் கேட்க, என் நினைவூட்டல்கள் என்ன என்று கேளுங்கள்.",
                    "I couldn't find a reminder about " + query + ". Ask me, what are my reminders, to hear them all."));
            return;
        }
        if (found.size() == 1) {
            confirmCancel(c, found);
            return;
        }
        pick(c, found);
    }

    /** Several candidates: read them out and ask which one. */
    private void pick(Conversation c, List<ReminderCommands.Item> found) {
        List<ReminderCommands.Item> options = found.subList(0, Math.min(found.size(), MAX_OPTIONS));
        String[] ordEn = {"First", "Second", "Third", "Fourth", "Fifth", "Sixth"};
        String[] ordTa = {"ஒன்று", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து", "ஆறு"};
        StringBuilder en = new StringBuilder("You have " + found.size() + " reminders that match. ");
        StringBuilder ta = new StringBuilder("" + found.size() + " நினைவூட்டல்கள் உள்ளன. ");
        for (int i = 0; i < options.size(); i++) {
            en.append(ordEn[i]).append(", ").append(ReminderCommands.line(options.get(i), false, null)).append(". ");
            ta.append(ordTa[i]).append(", ").append(ReminderCommands.line(options.get(i), true,
                    tamilText(c.context(), options.get(i)))).append(". ");
        }
        en.append("Which one should I cancel?");
        ta.append("எதை ரத்து செய்ய வேண்டும்?");
        c.ask(c.t(ta.toString(), en.toString()), reply -> {
            int idx = ReminderCommands.choice(reply, options.size());
            if (idx == -2) {
                confirmCancel(c, new ArrayList<>(options));
                return true;
            }
            if (idx >= 0) {
                confirmCancel(c, options.subList(idx, idx + 1));
                return true;
            }
            List<ReminderCommands.Item> named = ReminderCommands.match(options, ReminderCommands.cancelQuery(reply));
            if (named.size() == 1 && !ReminderCommands.cancelQuery(reply).isEmpty()) {
                confirmCancel(c, named);
                return true;
            }
            if (ReminderCommands.isDeleteNo(reply) || c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் ரத்து செய்யவில்லை.", "Okay, I haven't cancelled anything."));
                return true;
            }
            return false;
        });
    }

    private void confirmCancel(Conversation c, List<ReminderCommands.Item> chosen) {
        String question;
        if (chosen.size() == 1) {
            ReminderCommands.Item it = chosen.get(0);
            question = c.t("\"" + ReminderCommands.line(it, true, tamilText(c.context(), it)) + "\" நினைவூட்டலை ரத்து செய்யட்டுமா?",
                    "Shall I cancel the reminder to " + RecurrenceParser.forSpeech(it.text) + ", " + it.when + "?");
        } else {
            question = c.t(chosen.size() + " நினைவூட்டல்களையும் ரத்து செய்யட்டுமா?",
                    "Shall I cancel those " + chosen.size() + " reminders?");
        }
        c.ask(question, reply -> {
            if (ReminderCommands.isDeleteYes(reply)) {
                for (ReminderCommands.Item it : chosen) remove(c.context(), it);
                c.reply(chosen.size() == 1
                        ? c.t("சரி, அந்த நினைவூட்டலை ரத்து செய்துவிட்டேன்.", "Done, I've cancelled that reminder.")
                        : c.t("சரி, " + chosen.size() + " நினைவூட்டல்களை ரத்து செய்துவிட்டேன்.",
                        "Done, I've cancelled " + chosen.size() + " reminders."));
                return true;
            }
            if (ReminderCommands.isDeleteNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    private void cancelAll(Conversation c, List<ReminderCommands.Item> items) {
        if (items.isEmpty()) {
            c.reply(c.t("உங்களுக்கு எந்த நினைவூட்டலும் இல்லை.", "You have no reminders."));
            return;
        }
        int n = items.size();
        c.ask(c.t("உங்கள் " + n + " நினைவூட்டல்களையும் அழிக்கட்டுமா?",
                n == 1 ? "You have one reminder. Shall I delete it?" : "Shall I delete all " + n + " reminders?"), reply -> {
            if (ReminderCommands.isDeleteYes(reply)) {
                for (ReminderCommands.Item it : items) remove(c.context(), it);
                c.reply(c.t("சரி, எல்லா நினைவூட்டல்களையும் அழித்துவிட்டேன்.",
                        n == 1 ? "Done, your reminder is deleted." : "Done, all " + n + " reminders are deleted."));
                return true;
            }
            if (ReminderCommands.isDeleteNo(reply)) {
                c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, I haven't deleted anything."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ data

    private static void remove(Context ctx, ReminderCommands.Item it) {
        if (it.recurring) RoutineScheduler.cancelRoutine(ctx, it.id);
        else RoutineScheduler.cancelOneTime(ctx, it.id);
    }

    private static String tamilText(Context ctx, ReminderCommands.Item it) {
        if (!it.recurring) return TextMatcher.isMostlyTamil(it.text) ? it.text : null;
        RoutineStore.Entry e = RoutineStore.get(ctx, it.id);
        return e != null && !e.textTamil.isEmpty() ? e.textTamil : null;
    }

    /** Recurring reminders plus the built-in one-time ones. */
    public static List<ReminderCommands.Item> load(Context ctx) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        List<ReminderCommands.Item> items = new ArrayList<>();
        for (RoutineStore.Entry e : RoutineStore.all(ctx)) {
            Recurrence r = e.recurrence;
            int h = r.hour, m = r.minute;
            items.add(new ReminderCommands.Item(true, e.id, e.text, h, m, e.next, r.describe(), r.describeTamil()));
        }
        List<String> texts = new ArrayList<>();
        List<long[]> ids = RoutineScheduler.oneTimeIds(ctx, texts);
        for (int i = 0; i < ids.size(); i++) {
            long at = ids.get(i)[1];
            java.util.Calendar cal = java.util.Calendar.getInstance(tz);
            cal.setTimeInMillis(at);
            items.add(new ReminderCommands.Item(false, (int) ids.get(i)[0], texts.get(i),
                    cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), at,
                    ReminderCommands.oneTimeWhen(at, now, tz, false), ReminderCommands.oneTimeWhen(at, now, tz, true)));
        }
        return items;
    }
}
