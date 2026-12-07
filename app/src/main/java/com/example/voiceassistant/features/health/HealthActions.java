package com.example.voiceassistant.features.health;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Carries out a parsed {@link HealthCommands.Cmd}; every path ends in exactly one spoken reply. */
final class HealthActions {
    private static final String TAG = "HealthActions";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HealthActions() {}

    static void handle(Conversation c, HealthCommands.Cmd cmd, String command) {
        if (CoachActions.handle(c, cmd)) return;
        switch (cmd.kind) {
            case STEPS: steps(c, cmd.yesterday); break;
            case WATER_LOG: waterLog(c, cmd); break;
            case WATER_STATUS: waterStatus(c); break;
            case WATER_REMIND_ON: waterOn(c, cmd.intervalMinutes); break;
            case WATER_REMIND_OFF: waterOff(c); break;
            case BMI: bmi(c, Bmi.parse(command), null); break;
            case BREATHING: BreathingCoach.start(c); break;
            case EYES_ON: eyesOn(c, cmd); break;
            case EYES_OFF: eyesOff(c); break;
            case SCREEN_TIME: screenTime(c, cmd); break;
            case BEDTIME_ON: bedtimeOn(c, cmd.clock); break;
            case BEDTIME_OFF: bedtimeOff(c); break;
            case BEDTIME_STATUS: bedtimeStatus(c); break;
            default: c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't get that.")); break;
        }
    }

    // ---- steps ----

    private static void steps(Conversation c, boolean yesterday) {
        Context ctx = c.context();
        if (!StepSensor.hasSensor(ctx)) {
            c.reply(c.t("மன்னிக்கவும், இந்த போனில் அடி எண்ணும் சென்சார் இல்லை.",
                    "Sorry, this phone doesn't have a step counter sensor."));
            return;
        }
        if (!StepSensor.hasPermission(ctx)) {
            c.reply(c.t("அடிகளை எண்ண, Settings > Apps > Jarvis > Permissions-ல் 'Physical activity' அனுமதியை இயக்குங்கள்.",
                    "To count your steps, please allow \"Physical activity\" for Jarvis in Settings, Apps, Jarvis, Permissions."));
            return;
        }
        StepSensor.read(ctx, ledger -> {
            HealthAlarms.scheduleSteps(ctx, LocalDateTime.now());
            if (ledger == null) {
                StepSensor.watch(ctx);
                c.reply(c.t("உங்கள் போனின் சென்சார் நடக்கும்போது மட்டுமே எண்ணிக்கை தருகிறது. இப்போது முதல் கணக்கிடுகிறேன்; சிறிது நடந்த பிறகு மீண்டும் கேளுங்கள்.",
                        "Your phone's step sensor only reports while you walk, so I've started keeping count now. Ask me again after a short walk."));
                return;
            }
            long today = LocalDate.now().toEpochDay();
            if (yesterday) {
                long y = ledger.yesterday(today);
                c.reply(y < 0
                        ? c.t("நேற்றைய அடி எண்ணிக்கை என்னிடம் இல்லை. நள்ளிரவு கணக்கு பதிவாகவில்லை.",
                        "I don't have a count for yesterday. I only keep it when I read the sensor around midnight.")
                        : c.t("நேற்று சுமார் " + y + " அடிகள் நடந்தீர்கள் (தோராயமாக).",
                        "Yesterday you walked about " + String.format("%,d", y) + " steps. It's approximate."));
                return;
            }
            if (ledger.startMinute > 0 && ledger.today() == 0) {
                c.reply(c.t("இப்போதிலிருந்து உங்கள் அடிகளை எண்ணத் தொடங்கினேன். சிறிது நேரம் கழித்து கேளுங்கள்.",
                        "I've just started counting your steps from now. Ask me again later."));
                return;
            }
            int m = ledger.startMinute;
            boolean tamil = c.tamil();
            c.reply(HealthText.steps(ledger.today(), ledger.partial(), HealthText.clock(m / 60, m % 60, tamil), tamil,
                    HealthStore.stepGoal(ctx)));
        });
    }

    // ---- water ----

    private static void waterLog(Conversation c, HealthCommands.Cmd cmd) {
        int total = HealthStore.addWater(c.context(), cmd.glasses);
        c.reply(HealthText.waterLogged(cmd.glasses, cmd.unit, total, c.tamil()));
    }

    private static void waterStatus(Conversation c) {
        Context ctx = c.context();
        c.reply(HealthText.waterStatus(HealthStore.waterToday(ctx), HealthStore.waterRemindersOn(ctx),
                HealthStore.waterInterval(ctx), c.tamil()));
    }

    private static void waterOn(Conversation c, int requested) {
        Context ctx = c.context();
        int minutes = requested <= 0 ? HealthCommands.WATER_DEFAULT_MINUTES
                : Math.max(HealthCommands.WATER_MIN_MINUTES, Math.min(HealthCommands.WATER_MAX_MINUTES, requested));
        HealthStore.setWaterReminders(ctx, true, minutes);
        LocalDateTime next = HealthSchedule.nextWater(LocalDateTime.now(), minutes);
        HealthAlarms.scheduleWater(ctx, LocalDateTime.now());
        boolean tamil = c.tamil();
        String when = HealthText.clock(next.getHour(), next.getMinute(), tamil);
        StringBuilder sb = new StringBuilder(c.t(
                "சரி, காலை 8 முதல் இரவு 9 மணி வரை " + HealthText.every(minutes, true) + " தண்ணீர் குடிக்க நினைவூட்டுகிறேன். அடுத்தது " + when + ".",
                "Done. I'll remind you to drink water " + HealthText.every(minutes, false)
                        + " between 8 AM and 9 PM. The next one is at " + when + "."));
        if (requested > 0 && requested != minutes) {
            sb.append(' ').append(c.t("(30 நிமிடம் முதல் 4 மணி நேரம் வரை மட்டுமே அமைக்க முடியும்.)",
                    "I keep the gap between 30 minutes and 4 hours."));
        }
        appendNotificationHint(c, sb);
        c.reply(sb.toString());
    }

    private static void waterOff(Conversation c) {
        Context ctx = c.context();
        boolean was = HealthStore.waterRemindersOn(ctx);
        HealthStore.setWaterReminders(ctx, false, 0);
        HealthAlarms.cancelWater(ctx);
        c.reply(was ? c.t("சரி, தண்ணீர் நினைவூட்டல்களை நிறுத்திவிட்டேன்.", "Okay, water reminders are off.")
                : c.t("தண்ணீர் நினைவூட்டல்கள் ஏற்கனவே இயக்கத்தில் இல்லை.", "Water reminders weren't on."));
    }

    // ---- BMI ----

    private static void bmi(Conversation c, Bmi.Input spoken, Bmi.Input earlier) {
        Context ctx = c.context();
        double weight = spoken.hasWeight() ? spoken.weightKg : earlier != null ? earlier.weightKg : Double.NaN;
        double height = spoken.hasHeight() ? spoken.heightCm : earlier != null ? earlier.heightCm : Double.NaN;
        // Height rarely changes: reuse the last one so "my BMI, I'm 72 kg" is enough.
        if (Double.isNaN(height)) height = HealthStore.heightCm(ctx);
        if (!Double.isNaN(weight) && !Double.isNaN(height)) {
            HealthStore.setHeightCm(ctx, height);
            c.reply(Bmi.reply(weight, height, c.tamil()));
            return;
        }
        if (earlier != null) {
            c.reply(c.t("மன்னிக்கவும், எடையும் உயரமும் புரியவில்லை. உதாரணமாக, 'BMI, 70 கிலோ, 175 சென்டிமீட்டர்' என்று சொல்லுங்கள்.",
                    "Sorry, I didn't catch both. Try: calculate my BMI, 70 kg and 175 cm."));
            return;
        }
        Bmi.Input have = new Bmi.Input(weight, height);
        String question;
        if (Double.isNaN(weight) && Double.isNaN(height)) {
            question = c.t("சரி. உங்கள் எடை எத்தனை கிலோ, உயரம் எத்தனை சென்டிமீட்டர் அல்லது அடி?",
                    "Sure. What's your weight in kilos, and your height in centimetres or feet and inches?");
        } else if (Double.isNaN(weight)) {
            question = c.t("உங்கள் எடை எத்தனை கிலோ?", "And your weight in kilos?");
        } else {
            question = c.t("உங்கள் உயரம் எவ்வளவு? சென்டிமீட்டரில் அல்லது அடி, அங்குலத்தில் சொல்லுங்கள்.",
                    "And your height? In centimetres, or feet and inches.");
        }
        c.ask(question, reply -> {
            if (isCancel(c, reply)) {
                c.reply(c.t("சரி, விட்டுவிடுகிறேன்.", "Okay, never mind."));
                return true;
            }
            Bmi.Input r = Bmi.parse(reply);
            // A bare number answers whichever value is missing.
            if (!r.hasWeight() && !r.hasHeight()) r = bareNumber(reply, have);
            if (!r.hasWeight() && !r.hasHeight()) {
                if (TextMatcher.wordCount(reply) > 6) return false; // a new command
            }
            bmi(c, r, have);
            return true;
        });
    }

    /** "72" after "your weight?" is kilos; "175" or "5.9" after "your height?" is the height. */
    private static Bmi.Input bareNumber(String reply, Bmi.Input have) {
        String t = NumberWords.toDigits(reply == null ? "" : reply.toLowerCase());
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(\\d{1,3}(?:\\.\\d{1,2})?)\\b").matcher(t);
        if (!m.find()) return new Bmi.Input(Double.NaN, Double.NaN);
        if (!have.hasWeight()) return Bmi.parse(m.group(1) + " kg");
        return Bmi.parse("height " + m.group(1));
    }

    // ---- eye breaks ----

    private static void eyesOn(Conversation c, HealthCommands.Cmd cmd) {
        Context ctx = c.context();
        int interval = cmd.intervalMinutes <= 0 ? HealthCommands.EYES_DEFAULT_MINUTES : Math.max(5, Math.min(120, cmd.intervalMinutes));
        int span = cmd.spanMinutes <= 0 ? HealthCommands.EYES_DEFAULT_SPAN_MINUTES
                : Math.max(interval, Math.min(HealthCommands.EYES_MAX_SPAN_MINUTES, cmd.spanMinutes));
        HealthStore.setEyes(ctx, System.currentTimeMillis() + span * 60_000L, interval);
        HealthAlarms.scheduleEyes(ctx, LocalDateTime.now());
        boolean tamil = c.tamil();
        String spanText = ScreenTimeMath.duration(span * 60_000L, tamil);
        StringBuilder sb = new StringBuilder(c.t(
                "சரி, அடுத்த " + spanText + " " + HealthText.every(interval, true)
                        + " கண் ஓய்வு நினைவூட்டுகிறேன்: 20 அடி தொலைவில் உள்ள ஒன்றை 20 நொடிகள் பாருங்கள்.",
                "Okay. For the next " + spanText + ", " + HealthText.every(interval, false)
                        + " I'll remind you to look at something 20 feet away for 20 seconds. That's the 20-20-20 rule."));
        if (!HealthAlarms.canExact(ctx)) {
            sb.append(' ').append(c.t("சரியான நேரத்தில் நினைவூட்ட, Settings-ல் Jarvis-க்கு \"Alarms and reminders\" அனுமதியை இயக்குங்கள்.",
                    "To get them exactly on time, allow \"Alarms and reminders\" for Jarvis in Settings."));
        }
        appendNotificationHint(c, sb);
        c.ask(sb + c.t(" முதல் கண் ஓய்வை இப்போதே செய்வோமா?", " Shall we do the first one right now?"), reply -> {
            if (c.isYes(reply)) {
                HealthCoach.countdown(c, false);
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, " + interval + " நிமிடத்தில் நினைவூட்டுகிறேன்.", "Okay, see you in " + interval + " minutes."));
            } else {
                return false;
            }
            return true;
        });
    }

    private static void eyesOff(Conversation c) {
        Context ctx = c.context();
        boolean was = HealthStore.eyesUntil(ctx) > System.currentTimeMillis();
        HealthAlarms.cancelEyes(ctx);
        c.reply(was ? c.t("சரி, கண் ஓய்வு நினைவூட்டல்களை நிறுத்திவிட்டேன்.", "Okay, eye break reminders are off.")
                : c.t("கண் ஓய்வு நினைவூட்டல்கள் இயக்கத்தில் இல்லை.", "Eye break reminders weren't on."));
    }

    // ---- bedtime ----

    private static void bedtimeOn(Conversation c, int[] clock) {
        if (clock == null) {
            c.ask(c.t("தினமும் எத்தனை மணிக்கு தூங்க நினைவூட்ட வேண்டும்?", "What time should I remind you to sleep each night?"),
                    reply -> {
                        if (isCancel(c, reply)) {
                            c.reply(c.t("சரி, தூக்க நினைவூட்டல் அமைக்கவில்லை.", "Okay, I won't set a bedtime reminder."));
                            return true;
                        }
                        int[] t = HealthCommands.bedtimeClock(" at " + NumberWords.toDigits(reply.toLowerCase())
                                .replaceAll("^\\s*at\\s+", ""));
                        if (t == null) {
                            if (TextMatcher.wordCount(reply) > 6) return false;
                            c.reply(c.t("மன்னிக்கவும், நேரம் புரியவில்லை. 'இரவு 11 மணிக்கு தூங்க நினைவூட்டு' என்று சொல்லுங்கள்.",
                                    "Sorry, I didn't catch the time. Try: remind me to sleep at 11 PM."));
                            return true;
                        }
                        bedtimeOn(c, t);
                        return true;
                    });
            return;
        }
        Context ctx = c.context();
        HealthStore.setBedtime(ctx, true, clock[0], clock[1]);
        HealthAlarms.scheduleBedtime(ctx, LocalDateTime.now());
        StringBuilder sb = new StringBuilder(c.t(
                "சரி, தினமும் " + HealthText.clock(clock[0], clock[1], true) + "க்கு தூங்க நினைவூட்டுகிறேன்.",
                "Done. I'll remind you every night at " + HealthText.clock(clock[0], clock[1], false) + " to get some sleep."));
        if (clock[0] >= 4 && clock[0] < 18) {
            sb.append(' ').append(c.t("இது பகல் நேரம்; இரவு என்றால் 'PM' சேர்த்துச் சொல்லுங்கள்.",
                    "That's in the daytime; if you meant the evening, say it again with PM."));
        }
        if (!HealthAlarms.canExact(ctx)) {
            sb.append(' ').append(c.t("சரியான நேரத்தில் நினைவூட்ட, Settings-ல் Jarvis-க்கு \"Alarms and reminders\" அனுமதியை இயக்குங்கள்.",
                    "To get it exactly on time, allow \"Alarms and reminders\" for Jarvis in Settings."));
        }
        appendNotificationHint(c, sb);
        c.reply(sb.toString());
    }

    private static void bedtimeOff(Conversation c) {
        Context ctx = c.context();
        boolean was = HealthStore.bedtimeOn(ctx);
        int[] t = HealthStore.bedtime(ctx);
        HealthStore.setBedtime(ctx, false, t[0], t[1]);
        HealthAlarms.cancelBedtime(ctx);
        c.reply(was ? c.t("சரி, தூக்க நினைவூட்டலை நிறுத்திவிட்டேன்.", "Okay, the bedtime reminder is off.")
                : c.t("தூக்க நினைவூட்டல் அமைக்கப்படவில்லை.", "There's no bedtime reminder set."));
    }

    private static void bedtimeStatus(Conversation c) {
        Context ctx = c.context();
        if (!HealthStore.bedtimeOn(ctx)) {
            c.reply(c.t("தூக்க நினைவூட்டல் அமைக்கப்படவில்லை. 'இரவு 11 மணிக்கு தூங்க நினைவூட்டு' என்று சொல்லலாம்.",
                    "You don't have a bedtime reminder. Say \"remind me to sleep at 11 PM\" to set one."));
            return;
        }
        int[] t = HealthStore.bedtime(ctx);
        c.reply(c.t("உங்கள் தூக்க நேரம் " + HealthText.clock(t[0], t[1], true) + ". அப்போது நினைவூட்டுகிறேன்.",
                "Your bedtime is " + HealthText.clock(t[0], t[1], false) + ". I'll remind you then."));
    }

    // ---- screen time ----

    private static void screenTime(Conversation c, HealthCommands.Cmd cmd) {
        Context ctx = c.context();
        if (!ScreenTime.hasAccess(ctx)) {
            boolean opened;
            try {
                ctx.startActivity(ScreenTime.settingsIntent(ctx));
                opened = true;
            } catch (Exception e) {
                opened = false;
            }
            if (opened) {
                c.launchAndEnd(true, c.t("திரை நேரத்தைப் பார்க்க, திறக்கும் பட்டியலில் Jarvis-ஐத் தேர்ந்து 'Usage access' அனுமதியை இயக்குங்கள், பிறகு மீண்டும் கேளுங்கள்.",
                        "To check screen time, please turn on \"Usage access\" for Jarvis on the screen I'm opening, then ask me again."));
            } else {
                c.reply(c.t("திரை நேரத்தைப் பார்க்க, Settings > Apps > Special access > Usage access-ல் Jarvis-ஐ இயக்குங்கள்.",
                        "To check screen time, please turn on Usage access for Jarvis in Settings, Apps, Special access."));
            }
            return;
        }
        boolean tamil = c.tamil();
        new Thread(() -> {
            String text;
            try {
                text = screenTimeText(ctx, cmd, tamil);
            } catch (Exception e) {
                Log.e(TAG, "Screen time failed", e);
                text = tamil ? "மன்னிக்கவும், திரை நேரத்தைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your screen time.";
            }
            final String reply = text;
            MAIN.post(() -> c.reply(reply));
        }, "screen-time").start();
    }

    private static String screenTimeText(Context ctx, HealthCommands.Cmd cmd, boolean tamil) {
        ScreenTime.Result r = cmd.week ? ScreenTime.loadWeek(ctx) : ScreenTime.load(ctx, cmd.yesterday);
        String dayEn = cmd.week ? "in the last 7 days" : cmd.yesterday ? "yesterday" : "today";
        String dayTa = cmd.week ? "கடந்த 7 நாட்களில்" : cmd.yesterday ? "நேற்று" : "இன்று";
        if (cmd.app != null) {
            String pkg = ScreenTimeMath.bestMatch(cmd.app, r.labels);
            if (pkg != null) {
                String label = r.labels.get(pkg);
                String d = ScreenTimeMath.duration(r.usage.get(pkg), tamil);
                return tamil ? dayTa + " " + label + "-ல் " + d + " செலவிட்டீர்கள்."
                        : "You spent " + d + " on " + label + " " + dayEn + ".";
            }
            String installed = ScreenTimeMath.bestMatch(cmd.app, ScreenTime.launchableApps(ctx));
            if (installed != null) {
                String label = ScreenTime.label(ctx.getPackageManager(), installed);
                return tamil ? dayTa + " " + label + " பயன்படுத்தவில்லை." : "You haven't used " + label + " " + dayEn + ".";
            }
            return tamil ? "'" + cmd.app + "' என்ற செயலியைக் கண்டுபிடிக்க முடியவில்லை."
                    : "I couldn't find an app called " + cmd.app + " on your phone.";
        }
        long total = ScreenTimeMath.total(r.usage);
        if (total < 60_000) {
            return tamil ? dayTa + " இதுவரை போனை அதிகம் பயன்படுத்தவில்லை." : "You've hardly used your phone " + dayEn + ".";
        }
        List<String> top = new ArrayList<>();
        for (Map.Entry<String, Long> e : ScreenTimeMath.ranked(r.usage)) {
            String label = r.labels.get(e.getKey());
            if (label == null || label.contains(".") && !label.contains(" ")) continue; // unnamed system package
            if (e.getValue() < 60_000) break;
            top.add(tamil ? label + " " + ScreenTimeMath.duration(e.getValue(), true)
                    : label + ", " + ScreenTimeMath.duration(e.getValue(), false));
            if (top.size() == 3) break;
        }
        String d = ScreenTimeMath.duration(total, tamil);
        StringBuilder sb = new StringBuilder(tamil
                ? dayTa + " மொத்தம் " + d + " போனைப் பயன்படுத்தினீர்கள்."
                : cmd.week ? "You've used your phone for " + d + " in the last 7 days."
                : cmd.yesterday ? "You used your phone for " + d + " yesterday."
                : "You've used your phone for " + d + " today.");
        if (cmd.week) {
            String avg = ScreenTimeMath.duration(total / 7, tamil);
            sb.append(tamil ? " தினமும் சராசரி " + avg + "." : " That's about " + avg + " a day.");
        }
        if (!top.isEmpty()) {
            sb.append(' ').append(tamil ? "அதிகம்: " + String.join("; ", top) + "."
                    : "Most of it on " + joinAnd(top) + ".");
        }
        return sb.toString();
    }

    private static String joinAnd(List<String> items) {
        if (items.size() == 1) return items.get(0);
        return String.join("; ", items.subList(0, items.size() - 1)) + "; and " + items.get(items.size() - 1);
    }

    /** "cancel" / "no" / "never mind" in answer to one of our questions. */
    private static boolean isCancel(Conversation c, String reply) {
        String r = reply == null ? "" : reply.toLowerCase().trim();
        // Short answers only: "no, 70 kg" still carries a value.
        return r.isEmpty() || (TextMatcher.wordCount(r) <= 3 && c.isNo(r)) || r.matches("^(?:cancel|stop|forget it|never mind|nevermind|leave it|skip)(?: it)?$");
    }

    private static void appendNotificationHint(Conversation c, StringBuilder sb) {
        if (ContextCompat.checkSelfPermission(c.context(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            sb.append(' ').append(c.t("அறிவிப்புகளுக்கு அனுமதி கொடுத்தால் நினைவூட்டலை அறிவிப்பாகவும் காட்டுவேன்.",
                    "If you allow notifications in the app's Settings, I'll show these as notifications too."));
        }
    }
}
